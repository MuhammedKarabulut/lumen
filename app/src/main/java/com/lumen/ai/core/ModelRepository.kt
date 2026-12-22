package com.lumen.ai.core

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL

enum class DownloadStatus { RUNNING, DONE, FAILED, CANCELLED }

data class DownloadState(
    val modelId: String,
    val bytes: Long,
    val total: Long,
    val speedBps: Long,
    val status: DownloadStatus,
    val error: String? = null
) {
    val progress: Float
        get() = if (total <= 0) 0f else (bytes.toDouble() / total).toFloat().coerceIn(0f, 1f)
}

class ModelRepository(private val context: Context) {

    private val dir: File = DeviceProfiler.modelsDir(context)

    private val _installed = MutableStateFlow<Map<String, File>>(emptyMap())
    val installed: StateFlow<Map<String, File>> = _installed

    private val _download = MutableStateFlow<DownloadState?>(null)
    val download: StateFlow<DownloadState?> = _download

    @Volatile
    private var cancelRequested = false

    init {
        refresh()
    }

    fun fileFor(spec: ModelSpec): File = File(dir, spec.fileName)

    fun mmprojFileFor(spec: ModelSpec): File? =
        spec.mmprojFileName?.let { File(dir, it) }?.takeIf { it.exists() && it.length() > 4L * 1024 * 1024 }

    fun isInstalled(spec: ModelSpec): Boolean = _installed.value.containsKey(spec.id)

    fun refresh() {
        val map = LinkedHashMap<String, File>()
        for (spec in ModelCatalog.all) {
            val f = fileFor(spec)
            if (f.exists() && f.length() > 4L * 1024 * 1024) {
                map[spec.id] = f
            }
        }
        _installed.value = map
    }

    fun startDownload(spec: ModelSpec) {
        cancelRequested = false
        _download.value = DownloadState(spec.id, 0, spec.totalDownloadBytes, 0, DownloadStatus.RUNNING)
        val intent = Intent(context, ModelDownloadService::class.java)
            .putExtra(ModelDownloadService.EXTRA_MODEL_ID, spec.id)
        context.startForegroundService(intent)
    }

    fun cancelDownload() {
        cancelRequested = true
    }

    fun delete(spec: ModelSpec) {
        cancelDownload()
        runCatching { fileFor(spec).delete() }
        runCatching { File(dir, spec.fileName + ".part").delete() }
        spec.mmprojFileName?.let { mm ->
            runCatching { File(dir, mm).delete() }
            runCatching { File(dir, "$mm.part").delete() }
        }
        refresh()
        if (_download.value?.modelId == spec.id) _download.value = null
    }

    fun clearFinishedDownload() {
        val current = _download.value ?: return
        if (current.status != DownloadStatus.RUNNING) _download.value = null
    }

    /**
     * Tek seferlik model indirmesi. Yarım kalan indirmeler HTTP Range ile devam eder.
     * İndirme sonrası GGUF imzası doğrulanır; bozuk dosya asla modele dönüşmez.
     */
    suspend fun performDownload(spec: ModelSpec) = withContext(Dispatchers.IO) {
        val totalExpected = spec.totalDownloadBytes
        try {
            val mainTarget = fileFor(spec)
            if (!mainTarget.exists() || mainTarget.length() <= 4L * 1024 * 1024) {
                downloadSingleGguf(
                    modelId = spec.id,
                    url = spec.url,
                    target = mainTarget,
                    expectedBytes = spec.sizeBytes,
                    baseOffset = 0L,
                    grandTotal = totalExpected
                )
            }
            if (spec.supportsVision) {
                val mmTarget = File(dir, spec.mmprojFileName!!)
                if (!mmTarget.exists() || mmTarget.length() <= 4L * 1024 * 1024) {
                    downloadSingleGguf(
                        modelId = spec.id,
                        url = spec.mmprojUrl!!,
                        target = mmTarget,
                        expectedBytes = spec.mmprojSizeBytes,
                        baseOffset = mainTarget.length(),
                        grandTotal = mainTarget.length() + spec.mmprojSizeBytes
                    )
                }
            }
            refresh()
            val doneBytes = mainTarget.length() + (mmprojFileFor(spec)?.length() ?: 0L)
            _download.value = DownloadState(spec.id, doneBytes, doneBytes, 0, DownloadStatus.DONE)
        } catch (c: CancellationException) {
            _download.value = DownloadState(spec.id, 0, totalExpected, 0, DownloadStatus.CANCELLED)
        } catch (t: Throwable) {
            _download.value = DownloadState(spec.id, 0, totalExpected, 0, DownloadStatus.FAILED, t.message)
        }
    }

    private fun downloadSingleGguf(
        modelId: String,
        url: String,
        target: File,
        expectedBytes: Long,
        baseOffset: Long,
        grandTotal: Long
    ) {
        val part = File(dir, target.name + ".part")
        if (!dir.exists()) dir.mkdirs()

        var existing = if (part.exists()) part.length() else 0L
        if (existing >= expectedBytes && existing > 0) {
            existing = 0
            part.delete()
        }

        fun openConn(rangeFrom: Long): HttpURLConnection =
            (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 25_000
                readTimeout = 45_000
                setRequestProperty("User-Agent", "Lumen/1.2 (Android; offline AI)")
                setRequestProperty("Accept", "*/*")
                if (rangeFrom > 0) setRequestProperty("Range", "bytes=$rangeFrom-")
            }

        var conn = openConn(existing)

        try {
            var code = conn.responseCode
            if (code == 416 && existing > 0) {
                conn.disconnect()
                part.delete()
                existing = 0
                conn = openConn(0)
                code = conn.responseCode
            }
            if (code == HttpURLConnection.HTTP_OK && existing > 0) {
                part.delete()
                existing = 0
            } else if (code != HttpURLConnection.HTTP_OK && code != 206) {
                throw IOException("Sunucu yanıtı: $code")
            }

            val totalFromServer = conn.contentLengthLong
            val thisTotal = when {
                code == 206 && totalFromServer > 0 -> existing + totalFromServer
                totalFromServer > 0 -> totalFromServer
                else -> expectedBytes
            }
            val displayTotal = maxOf(grandTotal, baseOffset + thisTotal)

            _download.value = DownloadState(modelId, baseOffset + existing, displayTotal, 0, DownloadStatus.RUNNING)

            RandomAccessFile(part, "rw").use { raf ->
                raf.seek(existing)
                var written = existing
                var lastBytes = existing
                var lastTime = System.currentTimeMillis()
                conn.inputStream.use { input ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        if (cancelRequested) throw CancellationException("İndirme iptal edildi")
                        val read = input.read(buffer)
                        if (read < 0) break
                        raf.write(buffer, 0, read)
                        written += read
                        val now = System.currentTimeMillis()
                        if (now - lastTime >= 400) {
                            val speed = if (now > lastTime) (written - lastBytes) * 1000L / (now - lastTime) else 0L
                            _download.value = DownloadState(modelId, baseOffset + written, displayTotal, speed, DownloadStatus.RUNNING)
                            lastBytes = written
                            lastTime = now
                        }
                    }
                }
                if (cancelRequested) throw CancellationException("İndirme iptal edildi")
                _download.value = DownloadState(modelId, baseOffset + written, displayTotal, 0, DownloadStatus.RUNNING)
            }

            if (part.length() < 8L * 1024 * 1024) throw IOException("İndirilen dosya eksik")
            val magic = ByteArray(4)
            FileInputStream(part).use { it.read(magic) }
            if (String(magic, Charsets.US_ASCII) != "GGUF") {
                part.delete()
                throw IOException("Dosya doğrulanamadı (GGUF imzası yok)")
            }

            if (target.exists()) target.delete()
            if (!part.renameTo(target)) throw IOException("Dosya taşınamadı")
        } finally {
            conn.disconnect()
        }
    }
}
