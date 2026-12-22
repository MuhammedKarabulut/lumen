package com.lumen.ai.engine

import android.util.Log
import java.io.File

/**
 * llama.cpp C API'sinin ince JNI köprüsü.
 * Tüm ağır işler native tarafta; Kotlin yalnızca tamponları taşır.
 *
 * Cihazın CPU özelliklerine göre üç native varyanttan biri yüklenir:
 *  - `lumen_llm`       : ARMv8.6 + dotprod + fp16 + i8mm + bf16 (en hızlı)
 *  - `lumen_llm_mid`   : ARMv8.2 + dotprod + fp16
 *  - `lumen_llm_base`  : baseline ARMv8-A (her cihazda çalışır)
 * Seçilen kütüphane yüklenemezse bir alt kademeye düşülür; SIGILL yerine
 * sessizce uyumlu sürüme geçilir.
 */
object LlamaBridge {

    val hasDotProduct: Boolean by lazy { cpuFeatures().contains("asimddp") }
    val hasI8mm: Boolean by lazy { cpuFeatures().contains("i8mm") }
    val hasBf16: Boolean by lazy { cpuFeatures().contains("bf16") }

    private fun cpuFeatures(): Set<String> = try {
        File("/proc/cpuinfo").useLines { lines ->
            lines.firstOrNull { it.startsWith("Features") }
                ?.removePrefix("Features")
                ?.trim()
                ?.split(Regex("\\s+"))
                ?.toSet()
                ?: emptySet()
        }
    } catch (_: Exception) {
        emptySet()
    }

    /** CPU'nun desteklediği en hızlı varyanttan başlayıp geriye doğru dener. */
    private val libraryCandidates: List<String> = buildList {
        if (hasI8mm && hasDotProduct) add("lumen_llm")
        if (hasDotProduct) add("lumen_llm_mid")
        add("lumen_llm_base")
    }.distinct()

    val loadedLibrary: String

    init {
        var lastError: UnsatisfiedLinkError? = null
        var loaded: String? = null
        for (lib in libraryCandidates) {
            try {
                System.loadLibrary(lib)
                loaded = lib
                break
            } catch (e: UnsatisfiedLinkError) {
                lastError = e
                Log.w("LumenEngine", "$lib yüklenemedi, sonraki deneniyor: ${e.message}")
            }
        }
        loadedLibrary = loaded ?: throw (lastError ?: UnsatisfiedLinkError("native kütüphane yok"))
        Log.i(
            "LumenEngine",
            "Native kütüphane: $loadedLibrary (i8mm=$hasI8mm dotprod=$hasDotProduct bf16=$hasBf16)"
        )
    }

    interface TokenCallback {
        fun onToken(bytes: ByteArray)
        fun onDone(tokens: Int, tokensPerSecond: Float)
        fun onError(message: String)
    }

    external fun nativeLoad(
        path: String,
        mmprojPath: String,
        nCtx: Int,
        nThreads: Int,
        nThreadsBatch: Int,
        nBatch: Int,
        nUbatch: Int,
        kvQuant: Boolean,
        flashAttn: Boolean,
        prefetch: Boolean
    ): Long

    external fun nativeFree(handle: Long)
    external fun nativeHasVision(handle: Long): Boolean
    external fun nativeMediaMarker(): String
    external fun nativeStop(handle: Long)
    external fun nativeTemplate(handle: Long): String
    external fun nativeApplyTemplate(
        handle: Long,
        roles: Array<String>,
        contents: Array<String>,
        addAssistant: Boolean
    ): ByteArray

    external fun nativeTokenCount(handle: Long, text: String): Int
    external fun nativeChat(
        handle: Long,
        prompt: String,
        imagePath: String,
        maxTokens: Int,
        temp: Float,
        topP: Float,
        topK: Int,
        repeatPenalty: Float,
        callback: TokenCallback
    )
}
