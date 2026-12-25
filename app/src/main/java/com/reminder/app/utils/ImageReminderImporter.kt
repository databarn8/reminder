package com.reminder.app.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.reminder.app.data.Reminder
import com.reminder.app.data.ReminderDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Image-first path: a shared screenshot or a camera/gallery picture arrives
 * first, and this object reads text + QR/barcodes from it, auto-saves the
 * reminder, attaches the image, and schedules its alarm.
 */
object ImageReminderImporter {
    enum class Source(val filePrefix: String) {
        SHARED_IMAGE("shared"),
        CAMERA("photo"),
        GALLERY("picture")
    }

    data class ImportResult(
        val reminder: Reminder,
        val parsed: ScreenshotReminderParser.ParsedScreenshot
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun createCameraOutputFile(context: Context): File {
        val dir = File(context.filesDir, "attachments").apply { mkdirs() }
        return File(dir, "photo_${System.currentTimeMillis()}.jpg")
    }

    fun fileUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    /** Copies a shared/gallery image into app storage, then creates the reminder. */
    fun importFromUri(
        context: Context,
        uri: Uri,
        source: Source,
        sharedText: String? = null,
        onDone: ((ImportResult?) -> Unit)? = null
    ) {
        val app = context.applicationContext
        scope.launch {
            var copied: File? = null
            try {
                val file = copyToAttachments(app, uri, source)
                copied = file
                val result = analyzeAndSave(app, file, source, sharedText)
                notifyDone(app, result, onDone, null)
            } catch (e: Exception) {
                Log.e("ImageReminder", "Could not import image from $uri: ${e.message}", e)
                if (copied != null && copied.length() == 0L) copied.delete()
                notifyDone(app, null, onDone, e)
            }
        }
    }

    /** Camera output is already an app-storage file; process it directly. */
    fun importFromFile(
        context: Context,
        file: File,
        source: Source,
        sharedText: String? = null,
        onDone: ((ImportResult?) -> Unit)? = null
    ) {
        val app = context.applicationContext
        scope.launch {
            try {
                val result = analyzeAndSave(app, file, source, sharedText)
                notifyDone(app, result, onDone, null)
            } catch (e: Exception) {
                Log.e("ImageReminder", "Could not import image file ${file.name}: ${e.message}", e)
                notifyDone(app, null, onDone, e)
            }
        }
    }

    private fun notifyDone(
        app: Context,
        result: ImportResult?,
        onDone: ((ImportResult?) -> Unit)?,
        error: Exception?
    ) {
        mainHandler.post {
            if (result != null) {
                val label = if (result.parsed.isAmazonReturn) {
                    "Saved to ${result.parsed.category}"
                } else {
                    "Reminder auto-saved from picture"
                }
                Toast.makeText(app, label, Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(
                    app,
                    "Could not create reminder from picture: ${error?.message ?: "unknown error"}",
                    Toast.LENGTH_LONG
                ).show()
            }
            onDone?.invoke(result)
        }
    }

    private fun copyToAttachments(context: Context, uri: Uri, source: Source): File {
        val mime = context.contentResolver.getType(uri)?.lowercase()
        val guessed = android.webkit.MimeTypeMap.getFileExtensionFromUrl(uri.toString())
            .lowercase()
            .takeIf { it in setOf("png", "jpg", "jpeg", "webp", "gif", "heic", "heif") }
        val ext = when (mime) {
            "image/png" -> "png"
            "image/jpeg", "image/jpg" -> "jpg"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/heic", "image/heif" -> "heic"
            else -> guessed ?: "jpg"
        }
        val dir = File(context.filesDir, "attachments").apply { mkdirs() }
        val file = File(
            dir,
            "${source.filePrefix}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$ext"
        )
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Could not open image")
        input.use { sourceStream ->
            file.outputStream().use { out -> sourceStream.copyTo(out) }
        }
        if (file.length() == 0L) {
            file.delete()
            throw IOException("Image file is empty")
        }
        return file
    }

    private suspend fun analyzeAndSave(
        context: Context,
        file: File,
        source: Source,
        sharedText: String?
    ): ImportResult {
        val now = LocalDateTime.now()
        val bitmap = decodeBitmap(file) ?: throw IOException("Could not decode image")

        val ocrText = try {
            readText(bitmap)
        } catch (e: Exception) {
            Log.e("ImageReminder", "OCR failed: ${e.message}", e)
            ""
        }
        val barcodes = try {
            readBarcodes(bitmap)
        } catch (e: Exception) {
            Log.e("ImageReminder", "Barcode scan failed: ${e.message}", e)
            emptyList()
        }
        bitmap.recycle()

        val parsed = ScreenshotReminderParser.parse(
            ocrText = ocrText,
            barcodes = barcodes,
            sharedText = sharedText,
            now = now
        )
        val attachmentUri = fileUri(context, file)
        val attachmentMarker = "📎 File: ${file.name}\nLink: $attachmentUri"
        val content = parsed.content.trimEnd() + "\n\n" + attachmentMarker
        val due = parsed.dueDateTime
        val reminder = Reminder(
            content = content,
            category = parsed.category,
            importance = 5,
            reminderTime = due.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            whenDay = ReminderDateUtils.dayLabel(due.toLocalDate(), now.toLocalDate()),
            whenTime = ReminderDateUtils.time(due.toLocalTime()),
            voiceInput = ocrText.trim().take(3000).ifBlank { null },
            isProcessed = true,
            alertLevel = "LOW",
            repeatType = "none",
            repeatInterval = 1,
            isCaptured = true
        )

        val dao = ReminderDatabase.getDatabase(context).reminderDao()
        val newId = dao.insertReminder(reminder)
        val saved = reminder.copy(id = newId.toInt())
        try {
            NotificationScheduler.scheduleReminder(context, saved)
        } catch (e: Exception) {
            Log.e("ImageReminder", "Could not schedule alarm for ${saved.id}: ${e.message}", e)
        }
        Log.d(
            "ImageReminder",
            "Saved ${saved.id} from ${source.name}: ${parsed.title} [${parsed.category}] due=${parsed.dueDateTime}"
        )
        return ImportResult(saved, parsed)
    }

    private fun decodeBitmap(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (maxDim / sample > 2400) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
        val orientation = try {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
        }
        if (matrix.isIdentity) return decoded
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated != decoded) decoded.recycle()
        return rotated
    }

    private fun readText(bitmap: Bitmap): String {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val result = Tasks.await(recognizer.process(image), 20, TimeUnit.SECONDS)
            result.text
        } finally {
            recognizer.close()
        }
    }

    private fun readBarcodes(bitmap: Bitmap): List<ScreenshotReminderParser.BarcodeHit> {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        val scanner = BarcodeScanning.getClient(options)
        return try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val result = Tasks.await(scanner.process(image), 20, TimeUnit.SECONDS)
            result.mapNotNull { barcode ->
                val value = barcode.rawValue ?: barcode.displayValue
                if (value.isNullOrBlank()) {
                    null
                } else {
                    ScreenshotReminderParser.BarcodeHit(value, barcodeFormatName(barcode.format))
                }
            }
        } finally {
            scanner.close()
        }
    }

    private fun barcodeFormatName(format: Int): String = when (format) {
        Barcode.FORMAT_QR_CODE -> "QR_CODE"
        Barcode.FORMAT_CODE_128 -> "CODE_128"
        Barcode.FORMAT_CODE_39 -> "CODE_39"
        Barcode.FORMAT_CODE_93 -> "CODE_93"
        Barcode.FORMAT_CODABAR -> "CODABAR"
        Barcode.FORMAT_DATA_MATRIX -> "DATA_MATRIX"
        Barcode.FORMAT_EAN_13 -> "EAN_13"
        Barcode.FORMAT_EAN_8 -> "EAN_8"
        Barcode.FORMAT_ITF -> "ITF"
        Barcode.FORMAT_UPC_A -> "UPC_A"
        Barcode.FORMAT_UPC_E -> "UPC_E"
        Barcode.FORMAT_PDF417 -> "PDF417"
        Barcode.FORMAT_AZTEC -> "AZTEC"
        else -> "BARCODE"
    }
}
