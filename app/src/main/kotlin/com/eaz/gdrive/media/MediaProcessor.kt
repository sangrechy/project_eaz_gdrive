package com.eaz.gdrive.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.eaz.gdrive.config.CameraOutputFormat
import com.eaz.gdrive.config.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.LocalDateTime
import kotlin.math.max
import kotlin.math.min

/** A file on disk that is ready to be uploaded, plus the moment it was captured or chosen. */
data class PreparedUpload(
    val file: File,
    val mediaType: MediaType,
    val capturedAt: LocalDateTime
)

object MediaProcessor {

    private const val CAMERA_DIR = "camera"
    private const val UPLOAD_DIR = "uploads"
    private const val MAX_PDF_EDGE = 2480
    private const val MAX_IMAGE_EDGE = 4096
    private const val PDF_PAGE_SHORT = 595
    private const val PDF_PAGE_LONG = 842
    private const val PDF_MARGIN = 24f
    private const val STALE_AFTER_MS = 24L * 60 * 60 * 1000

    private fun dir(context: Context, name: String): File =
        File(context.cacheDir, name).apply { mkdirs() }

    fun newCaptureTarget(context: Context): Pair<File, Uri> {
        val file = File(dir(context, CAMERA_DIR), "capture_${System.nanoTime()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    /** Removes temporary files left behind by crashes or abandoned uploads. */
    fun pruneCache(context: Context) {
        val cutoff = System.currentTimeMillis() - STALE_AFTER_MS
        for (name in listOf(CAMERA_DIR, UPLOAD_DIR)) {
            File(context.cacheDir, name).listFiles()?.forEach { f ->
                if (f.isFile && f.lastModified() < cutoff) f.delete()
            }
        }
    }

    suspend fun fromCapture(
        context: Context,
        photo: File,
        format: CameraOutputFormat
    ): PreparedUpload = withContext(Dispatchers.IO) {
        if (photo.length() == 0L) throw IOException("The camera did not return a photo.")
        val capturedAt = LocalDateTime.now()
        when (format) {
            CameraOutputFormat.JPG -> PreparedUpload(photo, MediaType.PHOTO, capturedAt)
            CameraOutputFormat.PDF -> {
                val out = File(dir(context, UPLOAD_DIR), "scan_${System.nanoTime()}.pdf")
                try {
                    val bitmap = decodeOriented(photo, MAX_PDF_EDGE)
                    try {
                        writePdf(bitmap, out)
                    } finally {
                        bitmap.recycle()
                    }
                } catch (e: Exception) {
                    out.delete()
                    throw e
                }
                photo.delete()
                PreparedUpload(out, MediaType.PDF, capturedAt)
            }
        }
    }

    suspend fun fromPicked(context: Context, uri: Uri): PreparedUpload = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri)?.lowercase().orEmpty()
        val displayName = displayName(context, uri)
        val lowerName = displayName.orEmpty().lowercase()
        val capturedAt = LocalDateTime.now()
        val uploads = dir(context, UPLOAD_DIR)

        val isPdf = mime == "application/pdf" || lowerName.endsWith(".pdf")
        val isJpeg = mime == "image/jpeg" || mime == "image/jpg" ||
            lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg")

        when {
            isPdf -> {
                val out = copyToCache(context, uri, File(uploads, "pick_${System.nanoTime()}.pdf"))
                if (!looksLikePdf(out)) {
                    out.delete()
                    throw IllegalArgumentException("${displayName ?: "That file"} is not a valid PDF.")
                }
                PreparedUpload(out, MediaType.PDF, capturedAt)
            }
            isJpeg -> PreparedUpload(
                copyToCache(context, uri, File(uploads, "pick_${System.nanoTime()}.jpg")),
                MediaType.PHOTO,
                capturedAt
            )
            else -> PreparedUpload(
                convertToJpeg(context, uri, File(uploads, "pick_${System.nanoTime()}.jpg"), displayName),
                MediaType.PHOTO,
                capturedAt
            )
        }
    }

    private fun copyToCache(context: Context, uri: Uri, target: File): File {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Could not open the selected file.")
        try {
            input.use { source -> target.outputStream().use { source.copyTo(it) } }
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        if (target.length() == 0L) {
            target.delete()
            throw IOException("The selected file is empty.")
        }
        return target
    }

    private fun looksLikePdf(file: File): Boolean = runCatching {
        file.inputStream().use { stream ->
            val head = ByteArray(1024)
            val read = stream.read(head)
            read >= 5 && String(head, 0, read, Charsets.ISO_8859_1).contains("%PDF-")
        }
    }.getOrDefault(false)

    private fun convertToJpeg(context: Context, uri: Uri, target: File, name: String?): File {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalArgumentException("${name ?: "That file"} is not a photo or a PDF.")
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_EDGE)
        }
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("Could not read ${name ?: "the selected image"}.")
        try {
            FileOutputStream(target).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        } catch (e: Exception) {
            target.delete()
            throw e
        } finally {
            bitmap.recycle()
        }
        return target
    }

    /** Decodes with subsampling, applies EXIF rotation and caps the longest edge in one pass. */
    private fun decodeOriented(file: File, maxEdge: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
        }
        val source = BitmapFactory.decodeFile(file.absolutePath, options)
            ?: throw IOException("The captured photo could not be read.")

        val orientation = runCatching {
            ExifInterface(file.absolutePath)
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
        }
        val longest = max(source.width, source.height)
        if (longest > maxEdge) {
            val scale = maxEdge / longest.toFloat()
            matrix.postScale(scale, scale)
        }
        if (matrix.isIdentity) return source

        val result = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (result !== source) source.recycle()
        return result
    }

    private fun sampleSize(width: Int, height: Int, maxEdge: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var sample = 1
        val longest = max(width, height)
        while (longest / (sample * 2) >= maxEdge) sample *= 2
        return sample
    }

    private fun writePdf(bitmap: Bitmap, target: File) {
        val landscape = bitmap.width > bitmap.height
        val pageWidth = if (landscape) PDF_PAGE_LONG else PDF_PAGE_SHORT
        val pageHeight = if (landscape) PDF_PAGE_SHORT else PDF_PAGE_LONG

        val document = PdfDocument()
        try {
            val page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
            val availableWidth = pageWidth - PDF_MARGIN * 2
            val availableHeight = pageHeight - PDF_MARGIN * 2
            val scale = min(availableWidth / bitmap.width, availableHeight / bitmap.height)
            val drawWidth = bitmap.width * scale
            val drawHeight = bitmap.height * scale
            val left = (pageWidth - drawWidth) / 2f
            val top = (pageHeight - drawHeight) / 2f
            page.canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawWidth, top + drawHeight), null)
            document.finishPage(page)
            FileOutputStream(target).use { document.writeTo(it) }
        } finally {
            document.close()
        }
    }

    private fun displayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()
}
