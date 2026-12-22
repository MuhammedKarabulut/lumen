package com.lumen.ai.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Xml
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.math.max
import kotlin.math.roundToInt

enum class AttachmentKind { IMAGE, PDF, DOCUMENT, TEXT }

data class ProcessedAttachment(
    val name: String,
    val kind: AttachmentKind,
    val extractedText: String,
    val imagePath: String? = null,
    val summary: String = ""
)

/**
 * Çevrimdışı çoklu ortam ve belge işleyici:
 *  - Görseller (JPG/PNG/WEBP/HEIC/Kamera): boyutlandırıp kalıcı kaydeder,
 *    cihaz içi ML Kit OCR + görsel etiketleme üretir (metin-only modellerde bile
 *    görseli okur; vision/mmproj modellerde piksel verisi doğrudan mtmd'ye gider).
 *  - PDF: PDFBox ile gömülü metni çıkarır; taranmış (görsel) PDF ise Android
 *    PdfRenderer + ML Kit OCR ile sayfaları okuyup metne döker.
 *  - Office (.docx, .xlsx, .pptx): harici bağımlılık olmadan ZIP+XML metin çıkarımı.
 *  - Düz metin / kod (.txt, .md, .json, .csv, .py, .kt, vb.).
 */
object AttachmentProcessor {

    @Volatile
    private var pdfBoxInitialized = false

    fun attachmentsDir(context: Context): File {
        val dir = File(context.filesDir, "attachments")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun processUri(context: Context, uri: Uri): ProcessedAttachment? = withContext(Dispatchers.IO) {
        runCatching {
            val name = queryFileName(context, uri)
            val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext null
            processBytes(context, name, mime, bytes)
        }.getOrNull()
    }

    suspend fun processBitmap(context: Context, bitmap: Bitmap, name: String = "kamera.jpg"): ProcessedAttachment? =
        withContext(Dispatchers.IO) {
            runCatching {
                val scaled = scaleBitmap(bitmap, 1280)
                val outFile = File(attachmentsDir(context), "${UUID.randomUUID()}.jpg")
                FileOutputStream(outFile).use { fos ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                }
                analyzeSavedImage(scaled, outFile, name)
            }.getOrNull()
        }

    suspend fun processBytes(
        context: Context,
        rawName: String,
        mimeType: String,
        bytes: ByteArray
    ): ProcessedAttachment? = withContext(Dispatchers.IO) {
        if (bytes.isEmpty() || bytes.size > 25_000_000) return@withContext null
        val name = rawName.trim().ifBlank { "ek_dosya" }.take(80)
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = mimeType.lowercase()

        when {
            mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "bmp", "gif", "heic") ->
                processImageBytes(context, name, bytes)

            mime == "application/pdf" || ext == "pdf" ->
                processPdfBytes(context, name, bytes)

            ext == "docx" || mime.contains("wordprocessingml") ->
                processOfficeDocx(name, bytes)

            ext == "xlsx" || mime.contains("spreadsheetml") ->
                processOfficeXlsx(name, bytes)

            ext == "pptx" || mime.contains("presentationml") ->
                processOfficePptx(name, bytes)

            else ->
                processPlainText(name, bytes)
        }
    }

    private suspend fun processImageBytes(
        context: Context,
        name: String,
        bytes: ByteArray
    ): ProcessedAttachment? {
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val scaled = scaleBitmap(raw, 1280)
        if (scaled !== raw) raw.recycle()

        val outFile = File(attachmentsDir(context), "${UUID.randomUUID()}.jpg")
        FileOutputStream(outFile).use { fos ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos)
        }
        return try {
            analyzeSavedImage(scaled, outFile, name)
        } finally {
            scaled.recycle()
        }
    }

    private suspend fun analyzeSavedImage(
        bitmap: Bitmap,
        savedFile: File,
        name: String
    ): ProcessedAttachment {
        val inputImage = InputImage.fromBitmap(bitmap, 0)

        val ocrText = runCatching {
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                recognizer.process(inputImage).await().text.trim()
            } finally {
                recognizer.close()
            }
        }.getOrDefault("")

        val labels = runCatching {
            val opts = ImageLabelerOptions.Builder()
                .setConfidenceThreshold(0.58f)
                .build()
            val labeler = ImageLabeling.getClient(opts)
            try {
                labeler.process(inputImage).await()
                    .sortedByDescending { it.confidence }
                    .take(8)
                    .map { "${it.text} (%${(it.confidence * 100).roundToInt()})" }
            } finally {
                labeler.close()
            }
        }.getOrDefault(emptyList())

        val extracted = buildString {
            append("[Görsel: ").append(name)
            append(" · ").append(bitmap.width).append("x").append(bitmap.height).append(" px]\n")
            if (labels.isNotEmpty()) {
                append("Görselde tespit edilen öğeler: ").append(labels.joinToString(", ")).append("\n")
            }
            if (ocrText.isNotBlank()) {
                append("Görselden okunan metin (OCR):\n").append(ocrText.take(24_000))
            } else if (labels.isEmpty()) {
                append("Görselde belirgin metin veya etiket bulunamadı.")
            }
        }.trim()

        val summary = buildString {
            append("${bitmap.width}×${bitmap.height}")
            if (ocrText.isNotBlank()) append(" · OCR ${ocrText.length} karakter")
            else if (labels.isNotEmpty()) append(" · ${labels.size} öğe algılandı")
        }

        return ProcessedAttachment(
            name = name,
            kind = AttachmentKind.IMAGE,
            extractedText = extracted,
            imagePath = savedFile.absolutePath,
            summary = summary
        )
    }

    private suspend fun processPdfBytes(
        context: Context,
        name: String,
        bytes: ByteArray
    ): ProcessedAttachment? {
        if (!pdfBoxInitialized) {
            runCatching {
                PDFBoxResourceLoader.init(context.applicationContext)
                pdfBoxInitialized = true
            }
        }
        val tmpPdf = File(context.cacheDir, "tmp_${UUID.randomUUID()}.pdf")
        tmpPdf.writeBytes(bytes)

        var pageCount = 0
        var extracted = ""
        try {
            PDDocument.load(tmpPdf).use { doc ->
                pageCount = doc.numberOfPages
                val maxPages = pageCount.coerceAtMost(40)
                val stripper = PDFTextStripper().apply {
                    startPage = 1
                    endPage = maxPages
                    sortByPosition = true
                }
                extracted = stripper.getText(doc).orEmpty().trim()
            }
        } catch (_: Throwable) {
            extracted = ""
        }

        var usedOcr = false
        var previewPath: String? = null

        // Gömülü metin yoksa (taranmış PDF) Android PdfRenderer + ML Kit OCR ile sayfaları oku.
        if (extracted.length < 30) {
            runCatching {
                ParcelFileDescriptor.open(tmpPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        pageCount = max(pageCount, renderer.pageCount)
                        val pagesToOcr = renderer.pageCount.coerceAtMost(6)
                        val sb = StringBuilder()
                        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                        try {
                            for (i in 0 until pagesToOcr) {
                                renderer.openPage(i).use { page ->
                                    val targetW = 1280
                                    val targetH = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetW)
                                        .roundToInt().coerceIn(320, 2200)
                                    val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                                    val canvas = Canvas(bmp)
                                    canvas.drawColor(Color.WHITE)
                                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                                    if (i == 0) {
                                        val pFile = File(attachmentsDir(context), "${UUID.randomUUID()}_pdf.jpg")
                                        FileOutputStream(pFile).use { fos ->
                                            bmp.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                                        }
                                        previewPath = pFile.absolutePath
                                    }

                                    val pageText = runCatching {
                                        recognizer.process(InputImage.fromBitmap(bmp, 0)).await().text.trim()
                                    }.getOrDefault("")
                                    bmp.recycle()
                                    if (pageText.isNotBlank()) {
                                        sb.append("--- Sayfa ${i + 1} ---\n").append(pageText).append("\n\n")
                                    }
                                }
                            }
                        } finally {
                            recognizer.close()
                        }
                        if (sb.isNotBlank()) {
                            extracted = sb.toString().trim()
                            usedOcr = true
                        }
                    }
                }
            }
        }

        runCatching { tmpPdf.delete() }

        val finalText = if (extracted.isNotBlank()) {
            "[PDF Belgesi: $name · $pageCount sayfa" + (if (usedOcr) " · OCR ile okundu" else "") + "]\n" +
                extracted.take(45_000)
        } else {
            "[PDF Belgesi: $name · $pageCount sayfa]\nBelgeden okunabilir metin çıkarılamadı."
        }

        val summary = buildString {
            append("$pageCount sayfa PDF")
            if (usedOcr) append(" · OCR")
            if (extracted.isNotBlank()) append(" · ${(extracted.length / 1000).coerceAtLeast(1)} bin karakter")
        }

        return ProcessedAttachment(
            name = name,
            kind = AttachmentKind.PDF,
            extractedText = finalText,
            imagePath = previewPath,
            summary = summary
        )
    }

    private fun processOfficeDocx(name: String, bytes: ByteArray): ProcessedAttachment? {
        val text = extractZipXmlText(bytes) { entryName -> entryName == "word/document.xml" }
        if (text.isBlank()) return null
        return ProcessedAttachment(
            name = name,
            kind = AttachmentKind.DOCUMENT,
            extractedText = "[Word Belgesi: $name]\n${text.take(45_000)}",
            summary = "Word · ${(text.length / 1000).coerceAtLeast(1)} bin karakter"
        )
    }

    private fun processOfficeXlsx(name: String, bytes: ByteArray): ProcessedAttachment? {
        val text = extractZipXmlText(bytes) { entryName ->
            entryName == "xl/sharedStrings.xml" || (entryName.startsWith("xl/worksheets/sheet") && entryName.endsWith(".xml"))
        }
        if (text.isBlank()) return null
        return ProcessedAttachment(
            name = name,
            kind = AttachmentKind.DOCUMENT,
            extractedText = "[Excel Tablosu: $name]\n${text.take(45_000)}",
            summary = "Excel · ${(text.length / 1000).coerceAtLeast(1)} bin karakter"
        )
    }

    private fun processOfficePptx(name: String, bytes: ByteArray): ProcessedAttachment? {
        val text = extractZipXmlText(bytes) { entryName ->
            entryName.startsWith("ppt/slides/slide") && entryName.endsWith(".xml")
        }
        if (text.isBlank()) return null
        return ProcessedAttachment(
            name = name,
            kind = AttachmentKind.DOCUMENT,
            extractedText = "[Sunum: $name]\n${text.take(45_000)}",
            summary = "PowerPoint · ${(text.length / 1000).coerceAtLeast(1)} bin karakter"
        )
    }

    private fun extractZipXmlText(bytes: ByteArray, filter: (String) -> Boolean): String {
        val sb = StringBuilder()
        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (!entry.isDirectory && filter(entry.name)) {
                        val xmlBytes = zis.readBytes()
                        val parser = Xml.newPullParser()
                        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
                        var event = parser.eventType
                        while (event != XmlPullParser.END_DOCUMENT) {
                            when (event) {
                                XmlPullParser.START_TAG -> {
                                    val tag = parser.name
                                    if (tag == "p" || tag == "row" || tag == "br") {
                                        if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                                    }
                                }
                                XmlPullParser.TEXT -> {
                                    val t = parser.text
                                    if (!t.isNullOrBlank()) {
                                        if (sb.isNotEmpty() && sb.last() != '\n' && sb.last() != ' ') sb.append(' ')
                                        sb.append(t.trim())
                                    }
                                }
                            }
                            event = parser.next()
                        }
                        sb.append('\n')
                    }
                    zis.closeEntry()
                }
            }
        }
        return sb.toString().replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun processPlainText(name: String, bytes: ByteArray): ProcessedAttachment? {
        if (bytes.size > 1_500_000) return null
        val text = String(bytes, Charsets.UTF_8)
        if (text.isEmpty()) return null
        val printable = text.count { it == '\n' || it == '\r' || it == '\t' || it >= ' ' }
        if (printable.toDouble() / text.length < 0.85) return null
        return ProcessedAttachment(
            name = name,
            kind = AttachmentKind.TEXT,
            extractedText = text.take(45_000),
            summary = "${(text.length / 1000).coerceAtLeast(1)} bin karakter"
        )
    }

    private fun scaleBitmap(src: Bitmap, maxEdge: Int): Bitmap {
        val w = src.width
        val h = src.height
        val longest = max(w, h)
        if (longest <= maxEdge) return src
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val nw = (w * ratio).roundToInt().coerceAtLeast(1)
        val nh = (h * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }

    private fun queryFileName(context: Context, uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
        return (queried ?: uri.lastPathSegment ?: "ek_dosya").substringAfterLast('/').take(80)
    }
}
