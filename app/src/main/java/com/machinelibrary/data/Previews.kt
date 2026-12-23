package com.machinelibrary.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.os.ParcelFileDescriptor
import android.text.Html
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val JPEG = "image/jpeg"
const val PNG = "image/png"
const val PDF = "application/pdf"
const val EPUB = "application/epub+zip"

/** Supported imports and their stored extension. WebP and HEIC are what phone photo pickers also hand out. */
val EXTENSIONS = mapOf(PDF to "pdf", EPUB to "epub", JPEG to "jpg", PNG to "png", "image/webp" to "webp", "image/heic" to "heic")

/** Decides the type from the file's first bytes, because names and reported types are often wrong. */
fun sniffMime(file: File): String? {
    val head = ByteArray(1024)
    val n = file.inputStream().use { it.read(head) }.coerceAtLeast(0)
    val s = String(head, 0, n, Charsets.ISO_8859_1)
    return when {
        s.startsWith("\u00FF\u00D8\u00FF") -> JPEG
        s.startsWith("\u0089PNG\r\n") -> PNG
        s.contains("%PDF-") -> PDF
        s.startsWith("PK") && s.startsWith("mimetype$EPUB", 30) -> EPUB
        s.startsWith("RIFF") && s.startsWith("WEBP", 8) -> "image/webp"
        s.startsWith("ftyp", 4) && s.drop(8).take(4) in setOf("heic", "heix", "hevc", "mif1", "msf1") -> "image/heic"
        else -> null
    }
}

private val CAMERA_NAME = Regex("""(IMG|PXL|DSC|DSCN|DSCF|MVIMG|P)?[\d_\-. ()]+(\.\w+)?""", RegexOption.IGNORE_CASE)

/** Android's photo picker hands out names like 1000000023.jpg. The day it was taken says more. */
fun photoTitle(file: File, name: String, mime: String): String? {
    if (!mime.startsWith("image/") || !CAMERA_NAME.matches(name)) return null
    val taken = runCatching {
        val exif = ExifInterface(file.path)
        val stamp = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
        SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(stamp!!)
    }.getOrNull()
    return "Photo " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(taken ?: Date())
}

/** Small picture of a photo or the first page of a PDF, or null when there is nothing to show. */
fun filePreview(file: File, mime: String?): Bitmap? = try {
    when {
        mime == PDF -> pdfFirstPage(file)
        mime?.startsWith("image/") == true -> decodeScaled(file, 800)
        else -> null
    }
} catch (_: Throwable) { // damaged, password-protected or too big: a missing preview must never stop the others
    null
}

private fun pdfFirstPage(file: File): Bitmap =
    PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
        pdf.openPage(0).use { page ->
            val height = (600L * page.height / page.width).coerceIn(1, 1200).toInt()
            Bitmap.createBitmap(600, height, Bitmap.Config.ARGB_8888).also {
                it.eraseColor(Color.WHITE)
                val scale = 600f / page.width
                page.render(it, null, Matrix().apply { setScale(scale, scale) }, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
        }
    }

/** Decodes at roughly [max] pixels on the long side, turned the right way up. */
fun decodeScaled(file: File, max: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    val options = BitmapFactory.Options()
    options.inSampleSize = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (options.inSampleSize * 2) >= max) options.inSampleSize *= 2
    val bitmap = BitmapFactory.decodeFile(file.path, options) ?: return null
    val matrix = Matrix()
    val scale = max.toFloat() / maxOf(bitmap.width, bitmap.height)
    if (scale < 1) matrix.setScale(scale, scale)
    if (bounds.outMimeType == JPEG) {
        val degrees = when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        matrix.postRotate(degrees)
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

fun Bitmap.saveJpeg(file: File) {
    // JPEG has no transparency; without a white base, clear areas of a PNG diagram turn black.
    val flat = if (hasAlpha()) Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
        android.graphics.Canvas(it).apply { drawColor(Color.WHITE); drawBitmap(this@saveJpeg, 0f, 0f, null) }
    } else this
    val tmp = File(file.path + ".tmp")
    tmp.outputStream().use { if (!flat.compress(Bitmap.CompressFormat.JPEG, 85, it)) throw IOException("compress") }
    if (!tmp.renameTo(file)) throw IOException("rename")
}

class LinkPreview(val title: String?, val image: ByteArray?)

/** Reads a page's own title and picture. Throws IOException when offline, returns null when the site refuses. */
fun fetchLinkPreview(url: String): LinkPreview? {
    var title: String?
    var image: String?
    if (Links.isYouTube(Links.domain(url))) {
        val api = "https://www.youtube.com/oembed?format=json&url=" + URLEncoder.encode(url, "UTF-8")
        val (body, _) = get(api, 100_000) ?: return null
        val json = runCatching { Json.parseToJsonElement(String(body)).jsonObject }.getOrNull() ?: return null
        title = json["title"]?.jsonPrimitive?.content
        image = json["thumbnail_url"]?.jsonPrimitive?.content
    } else {
        val (body, page) = get(url, 600_000) ?: return null
        val html = String(body)
        title = metaContent(html, "og:title")
            ?: Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(html)?.groupValues?.get(1)
        image = (metaContent(html, "og:image") ?: metaContent(html, "twitter:image"))
            ?.let { runCatching { URL(page, unescape(it)).toString() }.getOrNull() }
        title = title?.let(::unescape)
    }
    title = title?.replace(Regex("\\s+"), " ")?.trim()?.take(MAX_TITLE)?.ifEmpty { null }
    // The picture is a bonus: losing it must not lose the title.
    val bytes = image?.let { runCatching { get(it, 6_000_000)?.first }.getOrNull() }
    return LinkPreview(title, bytes)
}

private fun unescape(s: String) = Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString()

internal fun metaContent(html: String, name: String): String? {
    val tag = Regex("""<meta\b[^>]*?(?:property|name)\s*=\s*["']${Regex.escape(name)}["'][^>]*>""", RegexOption.IGNORE_CASE)
        .find(html)?.value ?: return null
    return Regex("""\bcontent\s*=\s*(["'])(.*?)\1""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        .find(tag)?.groupValues?.get(2)?.ifBlank { null }
}

/** GET over HTTPS, reading at most [limit] bytes. Null for anything but a plain success. */
private fun get(address: String, limit: Int): Pair<ByteArray, URL>? {
    var url = URL(address)
    repeat(6) {
        // Android blocks plain HTTP. Most sites answer on HTTPS too, and a miss only costs the preview.
        if (url.protocol == "http") url = URL("https", url.host, url.file)
        if (url.protocol != "https") return null
        val c = url.openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 10_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) MachineLibrary/1.0")
            when (c.responseCode) {
                200 -> {
                    val out = java.io.ByteArrayOutputStream()
                    c.inputStream.use { input ->
                        val buffer = ByteArray(16_384)
                        while (out.size() < limit) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                        }
                    }
                    return out.toByteArray() to url
                }
                301, 302, 303, 307, 308 -> url = URL(url, c.getHeaderField("Location") ?: return null)
                else -> return null
            }
        } finally {
            c.disconnect()
        }
    }
    return null
}
