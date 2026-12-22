package com.lumen.ai.server

import android.app.ActivityManager
import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.lumen.ai.BuildConfig
import com.lumen.ai.core.AppGraph
import com.lumen.ai.core.AttachmentProcessor
import com.lumen.ai.core.ChatMessage
import com.lumen.ai.core.Conversation
import com.lumen.ai.core.DeviceProfile
import com.lumen.ai.core.DeviceProfiler
import com.lumen.ai.core.LumenPrefs
import com.lumen.ai.core.ModelCatalog
import com.lumen.ai.core.PromptBuilder
import java.io.File
import java.net.URLDecoder
import com.lumen.ai.engine.EngineState
import com.lumen.ai.engine.GenParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

data class WebServerState(
    val running: Boolean = false,
    val port: Int = 8080,
    val lanUrls: List<String> = emptyList(),
    val localUrl: String = "http://127.0.0.1:8080",
    val activeRequests: Int = 0,
    val error: String? = null
) {
    val primaryUrl: String get() = lanUrls.firstOrNull() ?: localUrl
}

/**
 * Doğrudan telefon üzerinde çalışan hafif HTTP/1.1 + SSE (Server-Sent Events)
 * web sunucusu. Hem cihaz içinden (localhost:8080) hem de aynı Wi-Fi ağındaki
 * bilgisayar/tablet/telefonlardan (http://<LAN-IP>:8080) Lumen arayüzüne ve
 * canlı yerel yapay zekâ akışına erişim sağlar.
 */
class LocalWebServer(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private val inFlight = AtomicInteger(0)

    private val _state = MutableStateFlow(WebServerState())
    val state: StateFlow<WebServerState> = _state.asStateFlow()

    @Synchronized
    fun start(preferredPort: Int = 8080) {
        if (serverSocket != null && serverSocket?.isClosed == false) {
            refreshAddresses()
            return
        }
        var bound: ServerSocket? = null
        var lastErr: String? = null
        for (port in preferredPort..(preferredPort + 5)) {
            try {
                val ss = ServerSocket(port, 32, InetAddress.getByName("0.0.0.0"))
                ss.reuseAddress = true
                bound = ss
                break
            } catch (t: Throwable) {
                lastErr = t.message
            }
        }
        if (bound == null) {
            _state.value = WebServerState(running = false, error = "Port açılamadı: ${lastErr ?: "bilinmiyor"}")
            return
        }
        serverSocket = bound
        val port = bound.localPort
        val lans = discoverLanIps().map { "http://$it:$port" }
        _state.value = WebServerState(
            running = true,
            port = port,
            lanUrls = lans,
            localUrl = "http://127.0.0.1:$port",
            activeRequests = 0,
            error = null
        )
        Log.i(TAG, "Lumen Web Server started on port $port -> $lans")

        acceptJob?.cancel()
        acceptJob = scope.launch {
            while (isActive && !bound.isClosed) {
                val client = try {
                    bound.accept()
                } catch (_: Throwable) {
                    if (bound.isClosed) break else continue
                }
                launch { handleClient(client) }
            }
        }
    }

    @Synchronized
    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        _state.value = WebServerState(running = false, port = _state.value.port)
        Log.i(TAG, "Lumen Web Server stopped")
    }

    fun refreshAddresses() {
        val current = _state.value
        if (!current.running) return
        val port = current.port
        val lans = discoverLanIps().map { "http://$it:$port" }
        _state.value = current.copy(lanUrls = lans, localUrl = "http://127.0.0.1:$port")
    }

    private suspend fun handleClient(socket: Socket) {
        inFlight.incrementAndGet()
        _state.value = _state.value.copy(activeRequests = inFlight.get())
        try {
            socket.soTimeout = 60_000
            socket.tcpNoDelay = true
            val input = BufferedInputStream(socket.getInputStream())
            val output = BufferedOutputStream(socket.getOutputStream())

            val request = readHttpRequest(input) ?: return
            val path = request.path.substringBefore('?')

            if (request.method == "OPTIONS") {
                sendBytes(output, 204, "No Content", "text/plain", ByteArray(0))
                return
            }

            when {
                request.method == "GET" && (path == "/" || path == "/index.html") -> {
                    val html = loadAsset("web/index.html")
                    sendBytes(output, 200, "OK", "text/html; charset=utf-8", html)
                }
                request.method == "GET" && (path == "/logo.svg" || path == "/favicon.svg" || path == "/favicon.ico") -> {
                    val svg = loadAsset("web/logo.svg")
                    sendBytes(output, 200, "OK", "image/svg+xml; charset=utf-8", svg)
                }
                request.method == "GET" && path == "/api/status" -> {
                    val json = buildStatusJson().toString().toByteArray(Charsets.UTF_8)
                    sendBytes(output, 200, "OK", "application/json; charset=utf-8", json)
                }
                request.method == "GET" && path == "/api/conversations" -> {
                    val json = buildConversationsJson().toString().toByteArray(Charsets.UTF_8)
                    sendBytes(output, 200, "OK", "application/json; charset=utf-8", json)
                }
                request.method == "POST" && path == "/api/stop" -> {
                    AppGraph.engine.stop()
                    sendJson(output, 200, JSONObject().put("ok", true))
                }
                request.method == "POST" && path == "/api/ram/clean" -> {
                    val result = performRamClean()
                    sendJson(output, 200, result)
                }
                request.method == "POST" && path == "/api/model/select" -> {
                    val body = JSONObject(request.body.ifBlank { "{}" })
                    val modelId = body.optString("modelId", "")
                    val spec = ModelCatalog.byId(modelId)
                    if (spec == null || !AppGraph.models.isInstalled(spec)) {
                        sendJson(output, 400, JSONObject().put("error", "Model kurulu değil."))
                    } else {
                        AppGraph.prefs.setModelId(spec.id)
                        AppGraph.engine.unload()
                        sendJson(output, 200, buildStatusJson())
                    }
                }
                request.method == "POST" && path == "/api/accent" -> {
                    val body = JSONObject(request.body.ifBlank { "{}" })
                    val accentId = body.optString("accentId", "aurora")
                    AppGraph.prefs.setAccent(accentId)
                    sendJson(output, 200, JSONObject().put("ok", true).put("accentId", accentId))
                }
                request.method == "GET" && path.startsWith("/api/media/") -> {
                    val safeName = path.removePrefix("/api/media/").substringAfterLast('/')
                    val mediaFile = File(AttachmentProcessor.attachmentsDir(appContext), safeName)
                    if (safeName.isNotBlank() && !safeName.contains("..") && mediaFile.exists() && mediaFile.isFile) {
                        sendBytes(output, 200, "OK", "image/jpeg", mediaFile.readBytes())
                    } else {
                        sendJson(output, 404, JSONObject().put("error", "Medya bulunamadı"))
                    }
                }
                request.method == "POST" && path == "/api/upload" -> {
                    val rawHeaderName = request.headers["x-file-name"] ?: "ek_dosya"
                    val fileName = runCatching { URLDecoder.decode(rawHeaderName, "UTF-8") }.getOrDefault(rawHeaderName)
                    val mime = request.headers["x-mime-type"] ?: request.headers["content-type"] ?: "application/octet-stream"
                    val processed = AttachmentProcessor.processBytes(appContext, fileName, mime, request.bodyBytes)
                    if (processed == null) {
                        sendJson(output, 400, JSONObject().put("error", "Dosya veya görsel işlenemedi (PDF, görsel, Word/Excel veya metin yükle)."))
                    } else {
                        val imgUrl = processed.imagePath?.let { "/api/media/${File(it).name}" } ?: ""
                        sendJson(
                            output,
                            200,
                            JSONObject().apply {
                                put("ok", true)
                                put("name", processed.name)
                                put("kind", processed.kind.name.lowercase())
                                put("summary", processed.summary)
                                put("extractedText", processed.extractedText)
                                put("imagePath", processed.imagePath ?: "")
                                put("imageUrl", imgUrl)
                            }
                        )
                    }
                }
                request.method == "POST" && path == "/api/chat" -> {
                    socket.soTimeout = 0 // Uzun SSE akışı için zaman aşımı kapalı
                    handleChatSse(output, request.body)
                }
                else -> {
                    sendJson(output, 404, JSONObject().put("error", "Bulunamadı: $path"))
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Client error: ${t.message}")
        } finally {
            runCatching { socket.close() }
            val rem = inFlight.decrementAndGet().coerceAtLeast(0)
            _state.value = _state.value.copy(activeRequests = rem)
        }
    }

    private suspend fun buildStatusJson(): JSONObject {
        val prefs = AppGraph.prefs.flow.first()
        val device = DeviceProfiler.scan(appContext)
        val installed = AppGraph.models.installed.value
        val activeSpec = ModelCatalog.byId(prefs.modelId)
        val engineState = AppGraph.engine.state.value
        val server = _state.value

        val installedArr = JSONArray()
        ModelCatalog.all.filter { installed.containsKey(it.id) }.forEach { spec ->
            installedArr.put(
                JSONObject().apply {
                    put("id", spec.id)
                    put("displayName", spec.displayName)
                    put("family", spec.family)
                    put("paramLabel", spec.paramLabel)
                    put("quant", spec.quant)
                    put("sizeLabel", spec.sizeLabel)
                    put("tier", spec.tier)
                    put("isMoE", spec.isMoE)
                    put("activeParamLabel", spec.activeParamLabel ?: "")
                    put("active", spec.id == activeSpec?.id)
                }
            )
        }

        val urlsArr = JSONArray()
        server.lanUrls.forEach { urlsArr.put(it) }
        urlsArr.put(server.localUrl)

        return JSONObject().apply {
            put("version", BuildConfig.VERSION_NAME)
            put("assistantName", prefs.safeAssistantName)
            put("userName", prefs.greetingName)
            put("accentId", prefs.accentId)
            put("tone", prefs.tone)
            put("catalogCount", ModelCatalog.all.size)
            put("urls", urlsArr)
            put("device", JSONObject().apply {
                put("manufacturer", device.manufacturer)
                put("model", device.model)
                put("totalRamGb", device.totalRamGb)
                put("availRamGb", device.availRamGb)
                put("ramLabel", device.ramLabel)
                put("availRamLabel", DeviceProfile.formatGb(device.availRamGb))
                put("cpuLabel", device.cpuLabel)
                put("freeStorageLabel", device.freeStorageLabel)
                put("score", device.score)
            })
            put("engine", JSONObject().apply {
                when (engineState) {
                    is EngineState.Idle -> {
                        put("status", "idle")
                        put("label", "Beklemede")
                    }
                    is EngineState.Loading -> {
                        put("status", "loading")
                        put("label", "Yükleniyor: ${engineState.modelName}")
                        put("modelName", engineState.modelName)
                    }
                    is EngineState.Ready -> {
                        put("status", "ready")
                        put("label", "Bellekte hazır: ${engineState.modelName}")
                        put("modelName", engineState.modelName)
                        put("ctx", engineState.ctx)
                    }
                    is EngineState.Error -> {
                        put("status", "error")
                        put("label", engineState.message)
                    }
                }
            })
            if (activeSpec != null) {
                put("activeModel", JSONObject().apply {
                    put("id", activeSpec.id)
                    put("displayName", activeSpec.displayName)
                    put("family", activeSpec.family)
                    put("paramLabel", activeSpec.paramLabel)
                    put("quant", activeSpec.quant)
                    put("sizeLabel", activeSpec.sizeLabel)
                    put("tier", activeSpec.tier)
                    put("installed", installed.containsKey(activeSpec.id))
                })
            }
            put("installedModels", installedArr)
            put("suggestions", JSONArray(PromptBuilder.suggestions(prefs)))
        }
    }

    private fun buildConversationsJson(): JSONObject {
        val list = AppGraph.chatStore.loadAll()
        val arr = JSONArray()
        list.take(30).forEach { conv ->
            val msgs = JSONArray()
            conv.messages.forEach { m ->
                msgs.put(
                    JSONObject().apply {
                        put("id", m.id)
                        put("role", m.role)
                        put("content", m.content)
                        put("tps", m.tokensPerSecond.toDouble())
                        if (m.attachmentName != null) put("attachmentName", m.attachmentName)
                        if (m.imagePath != null && File(m.imagePath).exists()) {
                            put("imageUrl", "/api/media/${File(m.imagePath).name}")
                        }
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("id", conv.id)
                    put("title", conv.title)
                    put("updatedAt", conv.updatedAt)
                    put("messages", msgs)
                }
            )
        }
        return JSONObject().put("conversations", arr)
    }

    private suspend fun performRamClean(): JSONObject {
        val before = DeviceProfiler.scan(appContext)
        AppGraph.engine.stop()
        AppGraph.engine.unload()
        runCatching { appContext.cacheDir?.listFiles()?.forEach { it.deleteRecursively() } }
        runCatching {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            am.killBackgroundProcesses(appContext.packageName)
        }
        runCatching {
            Runtime.getRuntime().gc()
            System.runFinalization()
        }
        delay(450)
        val after = DeviceProfiler.scan(appContext)
        val freedMb = ((after.availRamGb - before.availRamGb) * 1024).toInt()
        val msg = if (freedMb > 40) {
            "RAM temizlendi · yaklaşık ${freedMb} MB boşaltıldı (boş: ${DeviceProfile.formatGb(after.availRamGb)})"
        } else {
            "Bellek temizlendi · boş RAM ${DeviceProfile.formatGb(after.availRamGb)} / ${after.ramLabel}"
        }
        return JSONObject().apply {
            put("ok", true)
            put("freedMb", freedMb)
            put("availRamGb", after.availRamGb)
            put("totalRamGb", after.totalRamGb)
            put("availRamLabel", DeviceProfile.formatGb(after.availRamGb))
            put("ramLabel", after.ramLabel)
            put("message", msg)
        }
    }

    private suspend fun handleChatSse(output: OutputStream, rawBody: String) {
        val body = runCatching { JSONObject(rawBody) }.getOrNull()
        if (body == null) {
            sendJson(output, 400, JSONObject().put("error", "Geçersiz JSON."))
            return
        }

        val prefs = AppGraph.prefs.flow.first()
        val device = DeviceProfiler.scan(appContext)
        val installed = AppGraph.models.installed.value
        val requestedModelId = body.optString("modelId", "").ifBlank { prefs.modelId }
        val spec = ModelCatalog.byId(requestedModelId)
        val file = spec?.let { installed[it.id] }
        if (spec == null || file == null) {
            sendJson(output, 400, JSONObject().put("error", "Telefon üzerinde kurulu ve seçili bir model yok."))
            return
        }

        // SSE başlıklarını hemen gönder
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/event-stream; charset=utf-8\r\n")
            append("Cache-Control: no-cache, no-transform\r\n")
            append("Connection: keep-alive\r\n")
            append("X-Accel-Buffering: no\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("\r\n")
        }
        output.write(headers.toByteArray(Charsets.UTF_8))
        output.flush()

        fun sendEvent(event: String, payload: JSONObject) {
            val frame = "event: $event\ndata: $payload\n\n"
            output.write(frame.toByteArray(Charsets.UTF_8))
            output.flush()
        }

        val messages = mutableListOf<ChatMessage>()
        val arr = body.optJSONArray("messages")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val role = o.optString("role", "user")
                val content = o.optString("content", "")
                val attName = o.optString("attachmentName", "").ifBlank { null }
                val attText = o.optString("attachmentText", "").ifBlank { null }
                val imgPath = o.optString("imagePath", "").ifBlank { null }
                if (content.isNotBlank() || attText != null || imgPath != null) {
                    val effectiveContent = when {
                        content.isNotBlank() -> content
                        imgPath != null -> "Bu görseli ayrıntılı analiz et ve açıkla."
                        attName?.lowercase()?.endsWith(".pdf") == true -> "Bu PDF belgesini özetle ve önemli noktaları çıkar."
                        else -> "Bu dosyayı incele ve özetle."
                    }
                    messages += ChatMessage(
                        role = if (role == "assistant") "assistant" else "user",
                        content = effectiveContent,
                        attachmentName = attName,
                        attachmentText = attText,
                        imagePath = imgPath
                    )
                }
            }
        } else {
            val prompt = body.optString("prompt", "").trim()
            if (prompt.isNotEmpty()) {
                messages += ChatMessage(role = "user", content = prompt)
            }
        }

        if (messages.isEmpty()) {
            sendEvent("error", JSONObject().put("message", "Boş mesaj gönderilemez."))
            return
        }

        val ctx = prefs.ctxOverride.takeIf { it > 0 } ?: spec.defaultCtx
        val threads = prefs.threadsOverride.takeIf { it > 0 } ?: device.recommendedDecodeThreads
        val batchThreads = prefs.threadsOverride.takeIf { it > 0 } ?: device.recommendedBatchThreads
        val ubatch = if (device.availRamGb >= 5.0) 512 else 256
        val params = paramsFor(prefs, ctx)
        val systemPrompt = PromptBuilder.systemPrompt(
            prefs,
            noThink = (spec.id.startsWith("qwen3") || spec.id.startsWith("qwen35")) && !spec.isReasoning
        )

        sendEvent("status", JSONObject().put("phase", "loading").put("model", spec.displayName))

        val loaded = AppGraph.engine.ensureLoaded(
            spec = spec,
            file = file,
            ctx = ctx,
            threads = threads,
            batchThreads = batchThreads,
            ubatch = ubatch,
            kvQuant = prefs.kvQuant,
            flashAttn = prefs.flashAttn,
            mmprojFile = AppGraph.models.mmprojFileFor(spec)
        )
        if (!loaded) {
            val err = (AppGraph.engine.state.value as? EngineState.Error)?.message ?: "Model yüklenemedi."
            sendEvent("error", JSONObject().put("message", err))
            return
        }

        sendEvent("status", JSONObject().put("phase", "generating").put("model", spec.displayName))

        val hasAttachment = messages.any { it.attachmentText != null }
        val history = trimHistory(messages, maxChars = if (hasAttachment) 4800 else 1800)
        val builder = StringBuilder()
        var lastFlush = 0L
        var streamBroken = false

        val outcome = AppGraph.engine.chat(history, systemPrompt, params) { piece ->
            builder.append(piece)
            val now = SystemClock.uptimeMillis()
            if (!streamBroken && now - lastFlush >= 55) {
                lastFlush = now
                val raw = builder.toString()
                val visible = stripThinking(raw)
                val thinking = visible.isEmpty() && raw.isNotBlank()
                try {
                    sendEvent("token", JSONObject().put("text", visible).put("thinking", thinking))
                } catch (_: Throwable) {
                    streamBroken = true
                    AppGraph.engine.stop()
                }
            }
        }

        if (streamBroken) return

        val rawText = builder.toString()
        val stripped = stripThinking(rawText).trim()
        val generated = if (stripped.isNotEmpty()) {
            stripped
        } else {
            rawText.replace("<think>", "").replace("</think>", "").trim()
        }
        val hitLimit = outcome.tokens >= params.maxTokens && generated.isNotEmpty()
        val finalContent = when {
            generated.isNotEmpty() && hitLimit ->
                generated + "\n\n— Yanıt uzunluk sınırına ulaştı. “Devam et” yazarak kaldığı yerden sürdürebilirsin."
            generated.isNotEmpty() -> generated
            !outcome.error.isNullOrBlank() -> "Bir sorun oluştu: ${outcome.error}"
            else -> "Yanıt üretilemedi."
        }

        // Web sohbetini cihazdaki ChatStore geçmişine de kaydet
        val convId = body.optString("conversationId", "").ifBlank { UUID.randomUUID().toString() }
        persistWebTurn(convId, messages, finalContent, outcome.tokensPerSecond)

        sendEvent(
            "done",
            JSONObject().apply {
                put("conversationId", convId)
                put("text", finalContent)
                put("tokens", outcome.tokens)
                put("tps", outcome.tokensPerSecond.toDouble())
                put("hitLimit", hitLimit)
            }
        )
    }

    private fun persistWebTurn(
        convId: String,
        messages: List<ChatMessage>,
        assistantText: String,
        tps: Float
    ) {
        runCatching {
            val all = AppGraph.chatStore.loadAll().toMutableList()
            val fullMsgs = messages + ChatMessage(
                role = "assistant",
                content = assistantText,
                tokensPerSecond = tps
            )
            val title = messages.firstOrNull { it.role == "user" }?.content
                ?.replace('\n', ' ')?.trim()?.take(42)?.ifBlank { "Web sohbeti" }
                ?: "Web sohbeti"
            val idx = all.indexOfFirst { it.id == convId }
            val updated = Conversation(
                id = convId,
                title = if (idx >= 0) all[idx].title else title,
                createdAt = if (idx >= 0) all[idx].createdAt else System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
                messages = fullMsgs
            )
            if (idx >= 0) all[idx] = updated else all.add(0, updated)
            AppGraph.chatStore.saveAll(all)
        }
    }

    private fun paramsFor(prefs: LumenPrefs, ctx: Int): GenParams {
        val cap = (ctx * 3 / 5).coerceAtLeast(512)
        fun GenParams.capped() = copy(maxTokens = maxTokens.coerceAtMost(cap))
        return when (prefs.tone) {
            "profesyonel" -> GenParams(maxTokens = 1280, temperature = 0.45f, topP = 0.85f, topK = 30).capped()
            "yaratici" -> GenParams(maxTokens = 1536, temperature = 0.9f, topP = 0.95f, topK = 50).capped()
            "dengeli" -> GenParams(maxTokens = 1536, temperature = 0.68f, topP = 0.9f, topK = 40).capped()
            else -> GenParams(maxTokens = 1536, temperature = 0.78f, topP = 0.93f, topK = 45).capped()
        }
    }

    private fun trimHistory(messages: List<ChatMessage>, maxChars: Int = 1800): List<ChatMessage> {
        if (messages.sumOf { it.promptContent().length } <= maxChars) return messages
        val kept = ArrayDeque<ChatMessage>()
        var total = 0
        for (m in messages.asReversed()) {
            val len = m.promptContent().length
            if (kept.isNotEmpty() && total + len > maxChars) break
            kept.addFirst(m)
            total += len
        }
        return kept.toList()
    }

    private fun stripThinking(raw: String): String {
        var text = raw
        val finalMarker = "<|channel|>final<|message|>"
        val finalIdx = text.lastIndexOf(finalMarker)
        if (finalIdx >= 0) {
            text = text.substring(finalIdx + finalMarker.length)
                .replace("<|return|>", "")
                .replace("<|end|>", "")
        } else if (text.contains("<|channel|>analysis")) {
            return ""
        }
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

    private fun loadAsset(path: String): ByteArray =
        appContext.assets.open(path).use { it.readBytes() }

    private fun sendJson(output: OutputStream, status: Int, obj: JSONObject) {
        val statusText = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            404 -> "Not Found"
            else -> "Error"
        }
        sendBytes(output, status, statusText, "application/json; charset=utf-8", obj.toString().toByteArray(Charsets.UTF_8))
    }

    private fun sendBytes(
        output: OutputStream,
        status: Int,
        statusText: String,
        contentType: String,
        body: ByteArray
    ) {
        val header = buildString {
            append("HTTP/1.1 $status $statusText\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Cache-Control: no-cache\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type, X-File-Name, X-Mime-Type\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        output.write(header.toByteArray(Charsets.UTF_8))
        if (body.isNotEmpty()) output.write(body)
        output.flush()
    }

    private data class HttpRequest(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val bodyBytes: ByteArray
    ) {
        val body: String get() = String(bodyBytes, Charsets.UTF_8)
    }

    private fun readHttpRequest(input: InputStream): HttpRequest? {
        val headerBytes = ByteArrayOutputStream()
        var prev1 = -1
        var prev2 = -1
        var prev3 = -1
        while (true) {
            val b = input.read()
            if (b < 0) return null
            headerBytes.write(b)
            if (headerBytes.size() > 65_536) return null
            if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) break
            prev3 = prev2
            prev2 = prev1
            prev1 = b
        }
        val headerText = headerBytes.toString(Charsets.UTF_8.name())
        val lines = headerText.split("\r\n")
        val requestLine = lines.firstOrNull()?.split(" ") ?: return null
        if (requestLine.size < 2) return null
        val method = requestLine[0].uppercase()
        val path = requestLine[1]

        val headers = HashMap<String, String>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            val colon = line.indexOf(':')
            if (colon > 0) {
                headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
            }
        }
        val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 25_000_000) ?: 0
        val bodyBytes = if (contentLength > 0) {
            val buf = ByteArray(contentLength)
            var offset = 0
            while (offset < contentLength) {
                val read = input.read(buf, offset, contentLength - offset)
                if (read < 0) break
                offset += read
            }
            if (offset == contentLength) buf else buf.copyOf(offset)
        } else {
            ByteArray(0)
        }
        return HttpRequest(method, path, headers, bodyBytes)
    }

    companion object {
        private const val TAG = "LumenWeb"

        fun discoverLanIps(): List<String> {
            val preferred = mutableListOf<String>()
            val others = mutableListOf<String>()
            runCatching {
                val ifaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
                while (ifaces.hasMoreElements()) {
                    val nif = ifaces.nextElement()
                    if (!nif.isUp || nif.isLoopback || nif.isVirtual) continue
                    val name = nif.name.lowercase()
                    val addrs = nif.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addr = addrs.nextElement()
                        if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                            val ip = addr.hostAddress ?: continue
                            if (name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan") || name.startsWith("eth")) {
                                preferred += ip
                            } else {
                                others += ip
                            }
                        }
                    }
                }
            }
            return (preferred + others).distinct()
        }
    }
}
