package com.pocketai.attach

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.pocketai.data.Attachment
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class ReadAttachment(val attachment: Attachment, val text: String)

/**
 * Turns images, PDFs and text files into text the local model can read.
 * Images go through on-device ML Kit (object labels + OCR), so it works with every text-only model.
 */
class AttachmentReader(private val context: Context) {
    private var pdfBoxReady = false

    suspend fun read(uri: Uri, maxChars: Int): ReadAttachment = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: uri.lastPathSegment ?: "file"
        val mime = cr.getType(uri) ?: ""
        when {
            mime.startsWith("image/") -> ReadAttachment(Attachment(name, "image"), describeImage(uri, name).take(maxChars))
            mime == "application/pdf" || name.endsWith(".pdf", true) ->
                ReadAttachment(Attachment(name, "pdf"), readPdf(uri, name, maxChars))
            OFFICE.containsKey(name.substringAfterLast('.', "").lowercase()) -> {
                val ext = name.substringAfterLast('.').lowercase()
                val body = cr.openInputStream(uri)?.use { officeText(it, ext) }.orEmpty()
                ReadAttachment(Attachment(name, "doc"), "[Document \"$name\"]\n" + clip(body.ifBlank { "(no text found)" }, maxChars))
            }
            mime == "text/html" || name.endsWith(".html", true) || name.endsWith(".htm", true) -> {
                val body = cr.openInputStream(uri)?.bufferedReader()?.use { htmlToText(it.readText()) }.orEmpty()
                ReadAttachment(Attachment(name, "doc"), "[Web page \"$name\"]\n" + clip(body, maxChars))
            }
            else -> {
                val body = cr.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                ReadAttachment(Attachment(name, "file"), "[File \"$name\"]\n" + clip(body, maxChars))
            }
        }
    }

    /** Downloads a web page and keeps only its readable text (Web Article Summarizer). */
    suspend fun readUrl(url: String, maxChars: Int): ReadAttachment = withContext(Dispatchers.IO) {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) PocketAI")
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        val html = try {
            if (c.responseCode !in 200..299) error("The site answered HTTP ${c.responseCode}")
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
        val title = Regex("(?is)<title[^>]*>(.*?)</title>").find(html)?.groupValues?.get(1)?.trim()
        val host = runCatching { android.net.Uri.parse(url).host }.getOrNull() ?: url
        ReadAttachment(Attachment(title?.take(60) ?: host, "web"), "[Web article from $url]\n" + clip(htmlToText(html), maxChars))
    }

    private suspend fun describeImage(uri: Uri, name: String): String =
        describe(InputImage.fromFilePath(context, uri), name)

    private suspend fun describe(image: InputImage, name: String): String {
        val labels = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS).process(image).await()
            .filter { it.confidence >= 0.5f }
            .joinToString { "${it.text} (${(it.confidence * 100).toInt()}%)" }
        val text = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(image).await().text
        return buildString {
            append("[Image \"$name\" — analysed on the phone]\n")
            append("Things seen in the image: ").append(labels.ifBlank { "nothing recognised" }).append('\n')
            append("Text in the image: ").append(text.ifBlank { "none" })
        }
    }

    private suspend fun readPdf(uri: Uri, name: String, maxChars: Int): String {
        if (!pdfBoxReady) {
            PDFBoxResourceLoader.init(context)
            pdfBoxReady = true
        }
        val text = context.contentResolver.openInputStream(uri)?.use { input ->
            PDDocument.load(input).use { PDFTextStripper().getText(it) }
        }.orEmpty()
        val body = text.ifBlank { ocrPdf(uri) } // scanned PDF: no text layer
        return "[PDF \"$name\"]\n" + clip(body.ifBlank { "(no readable text found)" }, maxChars)
    }

    private suspend fun ocrPdf(uri: Uri, maxPages: Int = 5): String {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return ""
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val pages = mutableListOf<String>()
        PdfRenderer(pfd).use { r ->
            for (i in 0 until minOf(r.pageCount, maxPages)) {
                val bmp = r.openPage(i).use { page ->
                    Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888).also {
                        it.eraseColor(Color.WHITE)
                        page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
                pages += recognizer.process(InputImage.fromBitmap(bmp, 0)).await().text
                bmp.recycle()
            }
        }
        return pages.joinToString("\n\n")
    }

    private fun clip(s: String, max: Int) =
        if (s.length <= max) s else s.take(max) + "\n…(cut to fit the model's memory)"
}

/** Office files are zips of XML; paragraph-end tag per format. */
private val OFFICE = mapOf(
    "docx" to (Regex("^word/document\\.xml$") to "</w:p>"),
    "pptx" to (Regex("^ppt/slides/slide\\d+\\.xml$") to "</a:p>"),
    "odt" to (Regex("^content\\.xml$") to "</text:p>"),
    "odp" to (Regex("^content\\.xml$") to "</text:p>"),
)

internal fun officeText(input: java.io.InputStream, ext: String): String {
    val (entry, paragraphEnd) = OFFICE.getValue(ext)
    val parts = sortedMapOf<String, String>(compareBy({ it.length }, { it }))
    java.util.zip.ZipInputStream(input).use { zip ->
        while (true) {
            val e = zip.nextEntry ?: break
            if (entry.matches(e.name)) parts[e.name] = zip.readBytes().toString(Charsets.UTF_8)
        }
    }
    return parts.values.joinToString("\n\n") { xml ->
        unescapeXml(
            xml.replace(paragraphEnd, "\n").replace(Regex("<w:tab/>|<text:tab/>"), "\t")
                .replace(Regex("<[^>]+>"), "")
        )
    }.replace(Regex("\n{3,}"), "\n\n").trim()
}

internal fun htmlToText(html: String): String {
    val body = html.replace(Regex("(?is)<(script|style|noscript|svg|nav|footer|header)[^>]*>.*?</\\1>"), " ")
        .replace(Regex("(?i)<(br|/p|/div|/h[1-6]|/li|/tr)[^>]*>"), "\n")
        .replace(Regex("<[^>]+>"), " ")
    return unescapeXml(body).replace("&nbsp;", " ").replace(Regex("[ \\t]+"), " ")
        .replace(Regex(" *\n[ \n]*"), "\n\n").trim()
}

private fun unescapeXml(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
    .replace("&apos;", "'").replace("&#39;", "'").replace("&amp;", "&")

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
}
