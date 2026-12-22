package com.eaz.gatedrive.media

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
import com.eaz.gatedrive.config.CameraOutputFormat
import com.eaz.gatedrive.config.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.min

data class PreparedUploadFile(
    val bytes: ByteArray,
    val mediaType: MediaType
)

object MediaProcessor {

    private const val A4_WIDTH_PT = 595
    private const val A4_HEIGHT_PT = 842
    private const val PDF_MARGIN_PT = 24f
    private const val MAX_BITMAP_DIMENSION = 2480

    fun createCameraTempFile(context: Context): Pair<File, Uri> {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        // Prune stale temp captures older than 1 hour so cache stays clean
        val cutoff = System.currentTimeMillis() - 60 * 60 * 1000L
        dir.listFiles()?.forEach { old ->
            if (old.isFile && old.lastModified() < cutoff) {
                old.delete()
            }
        }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return file to uri
    }

    suspend fun prepareCapturedPhoto(
        photoFile: File,
        outputFormat: CameraOutputFormat
    ): PreparedUploadFile = withContext(Dispatchers.IO) {
        require(photoFile.exists() && photoFile.length() > 0L) {
            "Captured photo file is missing or empty."
        }
        when (outputFormat) {
            CameraOutputFormat.JPG -> {
                PreparedUploadFile(
                    bytes = photoFile.readBytes(),
                    mediaType = MediaType.PHOTO
                )
            }
            CameraOutputFormat.PDF -> {
                val bitmap = decodeOrientedBitmap(photoFile)
                try {
                    val pdfBytes = bitmapToPdfBytes(bitmap)
                    PreparedUploadFile(
                        bytes = pdfBytes,
                        mediaType = MediaType.PDF
                    )
                } finally {
                    bitmap.recycle()
                }
            }
        }
    }

    suspend fun preparePickedDocument(
        context: Context,
        uri: Uri
    ): PreparedUploadFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri)?.lowercase().orEmpty()
        val displayName = queryDisplayName(context, uri)?.lowercase().orEmpty()

        val isPdf = mimeType == "application/pdf" || displayName.endsWith(".pdf")
        if (isPdf) {
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Could not read selected PDF file.")
            require(bytes.isNotEmpty()) { "Selected PDF file is empty." }
            return@withContext PreparedUploadFile(bytes = bytes, mediaType = MediaType.PDF)
        }

        val isAlreadyJpeg = mimeType == "image/jpeg" || mimeType == "image/jpg" ||
            displayName.endsWith(".jpg") || displayName.endsWith(".jpeg")
        if (isAlreadyJpeg) {
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Could not read selected photo.")
            require(bytes.isNotEmpty()) { "Selected photo is empty." }
            return@withContext PreparedUploadFile(bytes = bytes, mediaType = MediaType.PHOTO)
        }

        // Safely downsample & convert other image formats (PNG, WEBP, HEIC, etc.) to JPEG
        val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not read selected file.")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_BITMAP_DIMENSION)
        }
        val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: throw IllegalArgumentException("Unsupported file type. Please choose a photo or PDF.")
        try {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            PreparedUploadFile(bytes = out.toByteArray(), mediaType = MediaType.PHOTO)
        } finally {
            bitmap.recycle()
        }
    }

    private fun decodeOrientedBitmap(file: File): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_BITMAP_DIMENSION)
        }
        val original = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
            ?: throw IllegalStateException("Unable to decode captured photo.")

        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return original
        }
        val rotated = Bitmap.createBitmap(
            original,
            0,
            0,
            original.width,
            original.height,
            matrix,
            true
        )
        if (rotated !== original) {
            original.recycle()
        }
        return rotated
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var sampleSize = 1
        val longest = max(width, height)
        while (longest / sampleSize > maxDim * 2) {
            sampleSize *= 2
        }
        return sampleSize
    }

    private fun bitmapToPdfBytes(bitmap: Bitmap): ByteArray {
        val isLandscape = bitmap.width > bitmap.height
        val pageWidth = if (isLandscape) A4_HEIGHT_PT else A4_WIDTH_PT
        val pageHeight = if (isLandscape) A4_WIDTH_PT else A4_HEIGHT_PT

        val pdfDocument = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas

            val availW = pageWidth - PDF_MARGIN_PT * 2
            val availH = pageHeight - PDF_MARGIN_PT * 2
            val scale = min(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
            val drawW = bitmap.width * scale
            val drawH = bitmap.height * scale
            val left = (pageWidth - drawW) / 2f
            val top = (pageHeight - drawH) / 2f

            canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawW, top + drawH), null)
            pdfDocument.finishPage(page)

            val output = ByteArrayOutputStream()
            pdfDocument.writeTo(output)
            return output.toByteArray()
        } finally {
            pdfDocument.close()
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}
