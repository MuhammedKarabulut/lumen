package com.lumen.ai

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lumen.ai.core.AppGraph
import com.lumen.ai.core.ChatMessage
import com.lumen.ai.core.ChatStore
import com.lumen.ai.core.Conversation
import com.lumen.ai.core.ConversationMeta
import com.lumen.ai.core.DeviceProfile
import com.lumen.ai.core.DeviceProfiler
import com.lumen.ai.core.DownloadState
import com.lumen.ai.core.DownloadStatus
import com.lumen.ai.core.LumenPrefs
import com.lumen.ai.core.ModelCatalog
import com.lumen.ai.core.ModelRepository
import com.lumen.ai.core.ModelSpec
import com.lumen.ai.core.Prefs
import com.lumen.ai.core.PromptBuilder
import com.lumen.ai.engine.EngineState
import com.lumen.ai.engine.GenParams
import com.lumen.ai.engine.LlmEngine
import com.lumen.ai.server.WebServerService
import com.lumen.ai.server.WebServerState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class AppUiState(
    val ready: Boolean = false,
    val prefs: LumenPrefs = LumenPrefs(),
    val device: DeviceProfile? = null,
    val installed: Map<String, File> = emptyMap(),
    val recommended: ModelSpec? = null,
    val download: DownloadState? = null,
    val engine: EngineState = EngineState.Idle,
    val messages: List<ChatMessage> = emptyList(),
    val conversations: List<ConversationMeta> = emptyList(),
    val activeConversationId: String = "",
    val generating: Boolean = false,
    val error: String? = null,
    /** RAM temizleme sonrası kullanıcıya gösterilecek tek satırlık bilgi. */
    val ramStatus: String? = null,
    /** Son yanıt token tavanına ulaştıysa tek dokunuşla devam etme seçeneği. */
    val canContinue: Boolean = false,
    /** Yerel web sunucusu (localhost + LAN) canlı durumu. */
    val webServer: WebServerState = WebServerState()
) {
    val activeSpec: ModelSpec? get() = ModelCatalog.byId(prefs.modelId)
    val activeInstalled: Boolean get() = activeSpec?.let { installed.containsKey(it.id) } == true
    val downloading: Boolean get() = download?.status == DownloadStatus.RUNNING

    fun contextFor(spec: ModelSpec): Int =
        prefs.ctxOverride.takeIf { it > 0 } ?: spec.defaultCtx

    /** Decode iş parçacığı: bant genişliği sınırlar; büyük çekirdek sayısı kadar (en çok 6). */
    fun threadsFor(device: DeviceProfile?): Int =
        prefs.threadsOverride.takeIf { it > 0 }
            ?: device?.recommendedDecodeThreads
            ?: 4

    /** Prefill iş parçacığı: hesaplama sınırlar; tüm çekirdekler kullanılabilir. */
    fun batchThreadsFor(device: DeviceProfile?): Int =
        prefs.threadsOverride.takeIf { it > 0 }
            ?: device?.recommendedBatchThreads
            ?: 4

    /**
     * Fiziksel mikro-batch. Büyük ubatch prefill'i hızlandırır ama compute
     * tamponları için yüzlerce MB ayırır ve sayfa önbelleğini daraltır;
     * boş RAM azsa 256'ya düşülür.
     */
    fun ubatchFor(device: DeviceProfile?): Int {
        val avail = device?.availRamGb ?: 0.0
        return if (avail >= 5.0) 512 else 256
    }
}

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs: Prefs = AppGraph.prefs
    private val models: ModelRepository = AppGraph.models
    private val chatStore: ChatStore = AppGraph.chatStore
    private val engine: LlmEngine = AppGraph.engine

    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    private val conversations = mutableListOf<Conversation>()
    private var generationJob: Job? = null
    private var latestPrefs = LumenPrefs()

    init {
        val device = DeviceProfiler.scan(app)
        _state.update {
            it.copy(device = device, recommended = ModelCatalog.recommendedFor(device))
        }

        viewModelScope.launch {
            prefs.flow.collect { p ->
                latestPrefs = p
                val spec = _state.value.recommended ?: ModelCatalog.recommendedFor(device)
                _state.update { it.copy(prefs = p, ready = true) }
                if (p.onboarded && p.modelId.isBlank() && models.installed.value.containsKey(spec.id)) {
                    prefs.setModelId(spec.id)
                }
                if (p.webServerEnabled && !AppGraph.webServer.state.value.running) {
                    WebServerService.start(app)
                } else if (!p.webServerEnabled && AppGraph.webServer.state.value.running) {
                    WebServerService.stop(app)
                }
            }
        }

        viewModelScope.launch {
            AppGraph.webServer.state.collect { ws -> _state.update { it.copy(webServer = ws) } }
        }

        viewModelScope.launch {
            models.installed.collect { map -> _state.update { it.copy(installed = map) } }
        }
        viewModelScope.launch {
            models.download.collect { d -> _state.update { it.copy(download = d) } }
        }
        viewModelScope.launch {
            engine.state.collect { e -> _state.update { it.copy(engine = e) } }
        }
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = chatStore.loadAll()
            conversations.clear()
            conversations.addAll(loaded)
            val first = loaded.firstOrNull()
            _state.update {
                it.copy(
                    conversations = loaded.map(::metaOf),
                    activeConversationId = first?.id ?: "",
                    messages = first?.messages ?: emptyList()
                )
            }
        }
    }

    // ---- Kişiselleştirme ----

    fun setUserName(value: String) = viewModelScope.launch { prefs.setUserName(value) }

    fun setAssistantName(value: String) = viewModelScope.launch { prefs.setAssistantName(value) }

    fun setTone(value: String) = viewModelScope.launch { prefs.setTone(value) }

    fun setAccent(value: String) = viewModelScope.launch { prefs.setAccent(value) }

    fun finishOnboarding() = viewModelScope.launch { prefs.setOnboarded(true) }

    fun setCtx(value: Int) {
        viewModelScope.launch {
            prefs.setCtx(value)
            engine.unload()
        }
    }

    fun setThreads(value: Int) {
        viewModelScope.launch {
            prefs.setThreads(value)
            engine.unload()
        }
    }

    fun setKvQuant(value: Boolean) {
        viewModelScope.launch {
            prefs.setKvQuant(value)
            engine.unload()
        }
    }

    fun setFlashAttn(value: Boolean) {
        viewModelScope.launch {
            prefs.setFlashAttn(value)
            engine.unload()
        }
    }

    fun setWebServerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setWebServerEnabled(enabled)
            val app = getApplication() as Context
            if (enabled) WebServerService.start(app) else WebServerService.stop(app)
        }
    }

    fun refreshWebServer() {
        AppGraph.webServer.refreshAddresses()
    }

    // ---- Model yönetimi ----

    fun selectModel(spec: ModelSpec) {
        viewModelScope.launch {
            prefs.setModelId(spec.id)
            engine.unload()
        }
    }

    fun downloadModel(spec: ModelSpec) {
        if (!models.installed.value.containsKey(spec.id)) {
            models.startDownload(spec)
        }
    }

    fun cancelDownload() = models.cancelDownload()

    fun deleteModel(spec: ModelSpec) {
        val wasActive = _state.value.prefs.modelId == spec.id
        models.delete(spec)
        if (wasActive) {
            viewModelScope.launch {
                engine.unload()
                prefs.setModelId("")
            }
        }
    }

    fun clearDownloadState() = models.clearFinishedDownload()

    fun dismissError() = _state.update { it.copy(error = null) }

    fun dismissRamStatus() = _state.update { it.copy(ramStatus = null) }

    fun refreshDeviceInfo() {
        viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication() as Context
            val profile = DeviceProfiler.scan(app)
            _state.update { it.copy(device = profile) }
        }
    }

    /**
     * RAM'i boşaltır: yüklü modeli bellekten kaldırır (mmap + KV + compute
     * tamponları, çoğu zaman 1-4 GB), geçici önbelleği siler, kendi paketimizin
     * arka plan süreçlerini kapatır, GC tetikler ve cihaz profilini yeniler.
     */
    fun cleanRam() {
        if (_state.value.generating) {
            engine.stop()
            generationJob?.cancel()
            _state.update { it.copy(generating = false) }
        }
        viewModelScope.launch {
            val app = getApplication() as Context
            val before = DeviceProfiler.scan(app)
            engine.unload()
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching {
                    app.cacheDir?.listFiles()?.forEach { it.deleteRecursively() }
                }
                runCatching {
                    val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                    am.killBackgroundProcesses(app.packageName)
                }
                runCatching {
                    Runtime.getRuntime().gc()
                    System.runFinalization()
                }
            }
            kotlinx.coroutines.delay(450)
            val after = DeviceProfiler.scan(app)
            val freedMb = ((after.availRamGb - before.availRamGb) * 1024).toInt()
            val msg = if (freedMb > 40) {
                "RAM temizlendi · yaklaşık ${freedMb} MB boşaltıldı (boş: ${DeviceProfile.formatGb(after.availRamGb)})"
            } else {
                "Bellek temizlendi · boş RAM ${DeviceProfile.formatGb(after.availRamGb)} / ${after.ramLabel}"
            }
            _state.update { it.copy(device = after, ramStatus = msg) }
        }
    }

    // ---- Sohbet geçmişi ----

    fun newChat() {
        if (_state.value.generating) engine.stop()
        generationJob?.cancel()
        persistActive()
        _state.update {
            it.copy(messages = emptyList(), generating = false, activeConversationId = "", canContinue = false)
        }
    }

    fun openConversation(id: String) {
        if (id == _state.value.activeConversationId) return
        if (_state.value.generating) engine.stop()
        generationJob?.cancel()
        persistActive()
        val conversation = conversations.firstOrNull { it.id == id } ?: return
        _state.update {
            it.copy(
                messages = conversation.messages,
                activeConversationId = id,
                generating = false,
                canContinue = false
            )
        }
    }

    fun deleteConversation(id: String) {
        if (_state.value.activeConversationId == id && _state.value.generating) engine.stop()
        conversations.removeAll { it.id == id }
        val wasActive = _state.value.activeConversationId == id
        _state.update {
            it.copy(
                conversations = conversations.map(::metaOf).sortedByDescending { c -> c.updatedAt },
                messages = if (wasActive) emptyList() else it.messages,
                activeConversationId = if (wasActive) "" else it.activeConversationId,
                generating = if (wasActive) false else it.generating
            )
        }
        saveConversations()
    }

    // ---- Sohbet ----

    fun send(
        raw: String,
        attachmentName: String? = null,
        attachmentText: String? = null,
        imagePath: String? = null
    ) {
        val text = raw.trim()
        if (text.isEmpty() && attachmentName == null && imagePath == null) return
        val snapshot = _state.value
        if (snapshot.generating) return

        val spec = snapshot.activeSpec
        if (spec == null) {
            _state.update { it.copy(error = "Önce bir model seçmelisin.") }
            return
        }
        val file = snapshot.installed[spec.id]
        if (file == null) {
            _state.update { it.copy(error = "Model henüz indirilmedi.") }
            return
        }

        // Aktif sohbet yoksa ilk mesajla birlikte oluştur.
        var activeId = snapshot.activeConversationId
        if (activeId.isBlank()) {
            activeId = UUID.randomUUID().toString()
            conversations.add(
                0,
                Conversation(id = activeId, title = titleFor(text), messages = emptyList())
            )
            _state.update { it.copy(activeConversationId = activeId) }
        }

        val effectiveText = when {
            text.isNotEmpty() -> text
            imagePath != null -> "Bu görseli ayrıntılı analiz et ve açıkla."
            attachmentName?.lowercase()?.endsWith(".pdf") == true -> "Bu PDF belgesini özetle ve önemli noktaları çıkar."
            else -> "Bu dosyayı incele ve özetle."
        }

        val userMessage = ChatMessage(
            role = "user",
            content = effectiveText,
            attachmentName = attachmentName,
            attachmentText = attachmentText,
            imagePath = imagePath
        )
        val assistantId = UUID.randomUUID().toString()
        val placeholder = ChatMessage(id = assistantId, role = "assistant", content = "", streaming = true)
        _state.update {
            it.copy(messages = it.messages + userMessage + placeholder, generating = true, canContinue = false)
        }

        val ctx = snapshot.contextFor(spec)
        val threads = snapshot.threadsFor(snapshot.device)
        val batchThreads = snapshot.batchThreadsFor(snapshot.device)
        val ubatch = snapshot.ubatchFor(snapshot.device)
        val params = paramsFor(snapshot.prefs.tone, ctx)
        val systemPrompt = PromptBuilder.systemPrompt(
            snapshot.prefs,
            noThink = (spec.id.startsWith("qwen3") || spec.id.startsWith("qwen35")) && !spec.isReasoning
        )

        generationJob = viewModelScope.launch {
            val loaded = engine.ensureLoaded(
                spec = spec,
                file = file,
                ctx = ctx,
                threads = threads,
                batchThreads = batchThreads,
                ubatch = ubatch,
                kvQuant = snapshot.prefs.kvQuant,
                flashAttn = snapshot.prefs.flashAttn,
                mmprojFile = models.mmprojFileFor(spec)
            )
            if (!loaded) {
                val message = (engine.state.value as? EngineState.Error)?.message
                    ?: "Model yüklenemedi."
                finishAssistant(assistantId, "Bir sorun oluştu: $message")
                return@launch
            }

            val history = trimHistory(
                _state.value.messages.filter {
                    it.id != assistantId && (it.content.isNotBlank() || it.attachmentText != null || it.imagePath != null)
                },
                maxChars = if (attachmentText != null) 4800 else 1600
            )

            val builder = StringBuilder()
            var lastFlush = 0L
            val outcome = engine.chat(history, systemPrompt, params) { piece ->
                builder.append(piece)
                val now = SystemClock.uptimeMillis()
                if (now - lastFlush >= 60) {
                    lastFlush = now
                    val textSoFar = stripThinking(builder.toString())
                    updateMessage(assistantId) { it.copy(content = textSoFar) }
                }
            }

            val rawText = builder.toString()
            val stripped = stripThinking(rawText).trim()
            val generated = if (stripped.isNotEmpty()) {
                stripped
            } else {
                // Akıl yürütme modeli token sınırına düşünürken takıldıysa içeriği boş bırakma.
                rawText.replace("<think>", "").replace("</think>", "").trim()
            }
            val hitLimit = outcome.tokens >= params.maxTokens && generated.isNotEmpty()
            val content = when {
                generated.isNotEmpty() && hitLimit ->
                    generated + "\n\n— Yanıt uzunluk sınırına ulaştı. “Devam et” yazman yeterli; kaldığım yerden sürdüreyim."
                generated.isNotEmpty() -> generated
                !outcome.error.isNullOrBlank() -> "Bir sorun oluştu: ${outcome.error}"
                else -> "Yanıt üretilemedi. Tekrar dener misin?"
            }
            finishAssistant(assistantId, content, outcome.tokensPerSecond, hitLimit)
        }
    }

    fun stopGenerating() {
        engine.stop()
    }

    private fun updateMessage(id: String, transform: (ChatMessage) -> ChatMessage) {
        _state.update { st ->
            st.copy(messages = st.messages.map { if (it.id == id) transform(it) else it })
        }
    }

    /**
     * Qwen3, Qwen3.5, DeepSeek-R1, GLM-4.7-Flash ve gpt-oss gibi "düşünen" modellerin
     * iç düşünme bloklarını arayüzden gizler. Şablonun <think> etiketini önceden açtığı
     * DeepSeek-R1 gibi modellerde yalnızca </think> gelirse önündeki düşünme kısmını temizler.
     */
    private fun stripThinking(raw: String): String {
        var text = raw

        // OpenAI gpt-oss Harmony kanalları: <|channel|>analysis...<|channel|>final<|message|>
        val finalMarker = "<|channel|>final<|message|>"
        val finalIdx = text.lastIndexOf(finalMarker)
        if (finalIdx >= 0) {
            text = text.substring(finalIdx + finalMarker.length)
                .replace("<|return|>", "")
                .replace("<|end|>", "")
        } else if (text.contains("<|channel|>analysis")) {
            return ""
        }

        // DeepSeek-R1 şablonu <think>'i istem sonunda önceden açtığı için sadece </think> gelebilir.
        val firstOpen = text.indexOf("<think>")
        val firstClose = text.indexOf("</think>")
        if (firstClose >= 0 && (firstOpen < 0 || firstClose < firstOpen)) {
            text = text.substring(firstClose + 8)
        }

        while (true) {
            val start = text.indexOf("<think>")
            if (start < 0) break
            val end = text.indexOf("</think>", start)
            text = if (end < 0) text.substring(0, start) else text.removeRange(start, end + 8)
        }
        return text.trimStart()
    }

    private fun finishAssistant(id: String, content: String, tps: Float = 0f, hitLimit: Boolean = false) {
        updateMessage(id) { it.copy(content = content, streaming = false, tokensPerSecond = tps) }
        _state.update { it.copy(generating = false, canContinue = hitLimit) }
        persistActive()
        refreshDeviceInfo()
    }

    private fun titleFor(text: String): String {
        val clean = text.replace('\n', ' ').trim()
        return if (clean.isBlank()) "Yeni sohbet" else clean.take(42)
    }

    private fun metaOf(conversation: Conversation): ConversationMeta = ConversationMeta(
        id = conversation.id,
        title = conversation.title,
        updatedAt = conversation.updatedAt,
        messageCount = conversation.messages.size
    )

    private fun persistActive() {
        val snapshot = _state.value
        val id = snapshot.activeConversationId
        if (id.isBlank()) return
        val index = conversations.indexOfFirst { it.id == id }
        if (index < 0) return
        val messages = snapshot.messages.filterNot { it.streaming && it.content.isBlank() }
        if (messages.isEmpty()) return
        conversations[index] = conversations[index].copy(
            messages = messages,
            updatedAt = System.currentTimeMillis()
        )
        _state.update {
            it.copy(conversations = conversations.map(::metaOf).sortedByDescending { c -> c.updatedAt })
        }
        saveConversations()
    }

    private fun saveConversations() {
        val snapshot = conversations.toList()
        viewModelScope.launch(Dispatchers.IO) { chatStore.saveAll(snapshot) }
    }

    /**
     * Telefonda ilk token gecikmesini düşük tutmak için geçmişi karakter bütçesiyle sınırlar.
     * En yeni mesajlar korunur; eski bağlam modelin penceresinden düşer.
     */
    private fun trimHistory(messages: List<ChatMessage>, maxChars: Int = 1200): List<ChatMessage> {
        if (messages.sumOf { it.promptContent().length } <= maxChars) return messages
        val kept = ArrayDeque<ChatMessage>()
        var total = 0
        for (message in messages.asReversed()) {
            val length = message.promptContent().length
            if (kept.isNotEmpty() && total + length > maxChars) break
            kept.addFirst(message)
            total += length
        }
        return kept.toList()
    }

    /**
     * Uzun yanıtların yarıda kesilmemesi için token tavanı yüksek tutulur;
     * bağlamın %60'ına kadar çıktıya ayrılır (2048 ctx'de 1228, 4096'da 1536 token).
     */
    private fun paramsFor(tone: String, ctx: Int): GenParams {
        val cap = (ctx * 3 / 5).coerceAtLeast(512)
        fun GenParams.capped() = copy(maxTokens = maxTokens.coerceAtMost(cap))
        return when (tone) {
            "profesyonel" -> GenParams(maxTokens = 1280, temperature = 0.45f, topP = 0.85f, topK = 30).capped()
            "yaratici" -> GenParams(maxTokens = 1536, temperature = 0.9f, topP = 0.95f, topK = 50).capped()
            "dengeli" -> GenParams(maxTokens = 1536, temperature = 0.68f, topP = 0.9f, topK = 40).capped()
            else -> GenParams(maxTokens = 1536, temperature = 0.78f, topP = 0.93f, topK = 45).capped()
        }
    }
}
