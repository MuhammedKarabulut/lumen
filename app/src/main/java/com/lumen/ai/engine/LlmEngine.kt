package com.lumen.ai.engine

import com.lumen.ai.core.ChatMessage
import com.lumen.ai.core.ModelSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

sealed interface EngineState {
    data object Idle : EngineState
    data class Loading(val modelName: String) : EngineState
    data class Ready(val modelId: String, val modelName: String, val ctx: Int) : EngineState
    data class Error(val message: String) : EngineState
}

data class GenParams(
    val maxTokens: Int = 512,
    val temperature: Float = 0.72f,
    val topP: Float = 0.92f,
    val topK: Int = 40,
    val repeatPenalty: Float = 1.08f
)

data class ChatOutcome(
    val tokens: Int,
    val tokensPerSecond: Float,
    val error: String? = null
)

/**
 * llama.cpp oturumunun Kotlin tarafı. Aynı anda tek üretim yapılır;
 * motor yükleme/boşaltma ve üretim aynı kilit üzerinden sıralanır.
 */
class LlmEngine {

    private var handle: Long = 0L
    private var loadedId: String? = null
    private var loadedCtx: Int = 0
    private var loadedKey: String = ""
    private var loadedVision: Boolean = false
    private val mutex = Mutex()

    val state = MutableStateFlow<EngineState>(EngineState.Idle)
    val hasNativeVision: Boolean get() = loadedVision

    /**
     * @param threads decode (tek token) iş parçacığı — bellek bant genişliği sınırlar.
     * @param batchThreads prefill (çok token) iş parçacığı — hesaplama sınırlar, hepsi kullanılabilir.
     * @param ubatch fiziksel mikro-batch; compute buffer RAM'ini belirler.
     * @param mmprojFile varsa multimodal vision projektör GGUF dosyası (mtmd).
     */
    suspend fun ensureLoaded(
        spec: ModelSpec,
        file: File,
        ctx: Int,
        threads: Int,
        batchThreads: Int = threads,
        ubatch: Int = 256,
        kvQuant: Boolean = true,
        flashAttn: Boolean = true,
        mmprojFile: File? = null
    ): Boolean {
        val mmprojPath = mmprojFile?.takeIf { it.exists() && it.length() > 4L * 1024 * 1024 }?.absolutePath ?: ""
        val key = "$ctx|$threads|$batchThreads|$ubatch|$kvQuant|$flashAttn|$mmprojPath"
        mutex.withLock {
            if (handle != 0L && loadedId == spec.id && loadedKey == key) {
                return true
            }
            unloadLocked()
            state.value = EngineState.Loading(spec.displayName)
            // Yoğun (dense) model sayfa önbelleğine sığıyorsa arka planda ısıt;
            // MoE dosyalarının tamamını okumak önbelleği kirletir, atla.
            val prefetch = !spec.isMoE && file.length() <= 6_500_000_000L
            val newHandle = withContext(Dispatchers.IO) {
                // KV quant / Flash Attention bir kombinasyonda tutmazsa
                // adım adım daha uyumlu ayarlara düş.
                val attempts = listOf(
                    kvQuant to flashAttn,
                    false to flashAttn,
                    false to false
                ).distinct()
                var h = 0L
                for ((kv, fa) in attempts) {
                    h = runCatching {
                        LlamaBridge.nativeLoad(
                            path = file.absolutePath,
                            mmprojPath = mmprojPath,
                            nCtx = ctx,
                            nThreads = threads,
                            nThreadsBatch = batchThreads,
                            nBatch = 512,
                            nUbatch = ubatch,
                            kvQuant = kv,
                            flashAttn = fa,
                            prefetch = prefetch
                        )
                    }.getOrDefault(0L)
                    if (h != 0L) break
                }
                h
            }
            return if (newHandle != 0L) {
                handle = newHandle
                loadedId = spec.id
                loadedCtx = ctx
                loadedKey = key
                loadedVision = runCatching { LlamaBridge.nativeHasVision(newHandle) }.getOrDefault(false)
                state.value = EngineState.Ready(spec.id, spec.displayName, ctx)
                true
            } else {
                state.value = EngineState.Error("Model belleğe alınamadı. Dosya eksik veya bozuk olabilir.")
                false
            }
        }
    }

    suspend fun chat(
        messages: List<ChatMessage>,
        systemPrompt: String,
        params: GenParams,
        onToken: (String) -> Unit
    ): ChatOutcome {
        mutex.withLock {
            if (handle == 0L) return ChatOutcome(0, 0f, "Model yüklü değil")
            val currentHandle = handle
            val ctxSize = loadedCtx

            return withContext(Dispatchers.Default) {
                // Son kullanıcı mesajında görsel varsa ve native mtmd vision aktifse
                // görüntüyü doğrudan pikselleriyle multimodal kodlayıcıya gönder.
                val lastUser = messages.lastOrNull { it.role == "user" }
                val activeImagePath = if (loadedVision && !lastUser?.imagePath.isNullOrBlank() && File(lastUser!!.imagePath!!).exists()) {
                    lastUser.imagePath!!
                } else {
                    ""
                }
                val marker = if (activeImagePath.isNotEmpty()) {
                    runCatching { LlamaBridge.nativeMediaMarker() }.getOrDefault("<__media__>")
                } else {
                    ""
                }

                val roles = ArrayList<String>()
                val contents = ArrayList<String>()
                roles.add("system")
                contents.add(systemPrompt)
                messages.forEachIndexed { idx, message ->
                    val isVisionTarget = activeImagePath.isNotEmpty() && message === lastUser
                    val content = if (isVisionTarget) {
                        val userText = message.content.ifBlank { "Bu görseli ayrıntılı olarak açıkla." }
                        "$marker\n$userText"
                    } else {
                        message.promptContent()
                    }
                    if (content.isNotBlank()) {
                        roles.add(if (message.role == "assistant") "assistant" else "user")
                        contents.add(content)
                    }
                }

                var startIndex = 1
                var prompt = applyTemplate(currentHandle, roles, contents, startIndex)

                // Bağlam taşarsa en eski mesaj çiftlerini düşür.
                while (true) {
                    val count = runCatching { LlamaBridge.nativeTokenCount(currentHandle, prompt) }.getOrDefault(0)
                    val reserve = if (activeImagePath.isNotEmpty()) 540 else 24
                    val limit = ctxSize - params.maxTokens - reserve
                    if (count <= limit || startIndex >= roles.size - 1) break
                    startIndex += 2
                    prompt = applyTemplate(currentHandle, roles, contents, startIndex)
                }

                val builder = StringBuilder()
                var produced = 0
                var tps = 0f
                var error: String? = null

                val callback = object : LlamaBridge.TokenCallback {
                    override fun onToken(bytes: ByteArray) {
                        val piece = String(bytes, Charsets.UTF_8)
                        builder.append(piece)
                        onToken(piece)
                    }

                    override fun onDone(tokens: Int, tokensPerSecond: Float) {
                        produced = tokens
                        tps = tokensPerSecond
                    }

                    override fun onError(message: String) {
                        error = message
                    }
                }

                LlamaBridge.nativeChat(
                    currentHandle,
                    prompt,
                    activeImagePath,
                    params.maxTokens,
                    params.temperature,
                    params.topP,
                    params.topK,
                    params.repeatPenalty,
                    callback
                )

                ChatOutcome(produced, tps, error)
            }
        }
    }

    private fun applyTemplate(
        handle: Long,
        roles: List<String>,
        contents: List<String>,
        startIndex: Int
    ): String {
        val r = ArrayList<String>()
        val c = ArrayList<String>()
        r.add(roles[0])
        c.add(contents[0])
        for (i in startIndex until roles.size) {
            r.add(roles[i])
            c.add(contents[i])
        }
        return String(
            LlamaBridge.nativeApplyTemplate(handle, r.toTypedArray(), c.toTypedArray(), true),
            Charsets.UTF_8
        )
    }

    fun stop() {
        val h = handle
        if (h != 0L) LlamaBridge.nativeStop(h)
    }

    suspend fun unload() {
        mutex.withLock { unloadLocked() }
    }

    private fun unloadLocked() {
        val h = handle
        handle = 0L
        loadedId = null
        loadedCtx = 0
        loadedKey = ""
        loadedVision = false
        if (h != 0L) {
            runCatching { LlamaBridge.nativeFree(h) }
        }
        state.value = EngineState.Idle
    }
}
