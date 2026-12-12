package com.reminder.app.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.reminder.app.utils.AttachmentLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** One attached file; photos may carry their own GPS position. */
data class Attachment(
    val name: String,
    val uri: String,
    val latitude: Double? = null,
    val longitude: Double? = null
) {
    val hasLocation: Boolean get() = latitude != null && longitude != null
    val locationText: String
        get() = if (hasLocation) String.format(Locale.US, "%.5f, %.5f", latitude, longitude) else ""
}

@Composable
fun FileAttachmentComponent(
    attachedFiles: List<Attachment>,
    onFilesSelected: (List<Attachment>) -> Unit,
    onFileClick: (String) -> Unit = {},
    onFileRemove: (Int) -> Unit = {},
    onPhotoCaptured: (String) -> Unit = {},
    onLocationClick: (Attachment) -> Unit = {}
) {
    val context = LocalContext.current

    var pendingPhoto by remember { mutableStateOf<Pair<String, Uri>?>(null) }
    var pendingVideo by remember { mutableStateOf<Pair<String, Uri>?>(null) }

    fun newCaptureTarget(prefix: String, extension: String): Pair<String, Uri> {
        val dir = File(context.filesDir, "attachments").apply { mkdirs() }
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}.$extension")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file.name to uri
    }

    val photoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val target = pendingPhoto
        pendingPhoto = null
        if (success && target != null) {
            val exif = readExifLocation(context, target.second)
            onFilesSelected(
                attachedFiles + Attachment(
                    name = target.first,
                    uri = target.second.toString(),
                    latitude = exif?.first,
                    longitude = exif?.second
                )
            )
            // The camera may not embed GPS; let the editor capture the phone position.
            if (exif == null) onPhotoCaptured(target.second.toString())
        }
    }

    val videoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        val target = pendingVideo
        pendingVideo = null
        if (success && target != null) {
            onFilesSelected(
                attachedFiles + Attachment(target.first, target.second.toString())
            )
        }
    }

    fun launchPhoto() {
        android.util.Log.d("FileAttachment", "launchPhoto -> ACTION_IMAGE_CAPTURE")
        try {
            val target = newCaptureTarget("photo", "jpg")
            pendingPhoto = target
            photoLauncher.launch(target.second)
        } catch (e: Exception) {
            Log.e("FileAttachment", "Camera unavailable: ${e.message}")
            Toast.makeText(context, "No camera app available", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchVideo() {
        android.util.Log.d("FileAttachment", "launchVideo -> ACTION_VIDEO_CAPTURE")
        try {
            val target = newCaptureTarget("video", "mp4")
            pendingVideo = target
            videoLauncher.launch(target.second)
        } catch (e: Exception) {
            Log.e("FileAttachment", "Video camera unavailable: ${e.message}")
            Toast.makeText(context, "No camera app available", Toast.LENGTH_SHORT).show()
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        result.data?.let { data ->
            val uris = mutableListOf<Uri>()

            data.clipData?.let { clipData ->
                for (i in 0 until clipData.itemCount) {
                    clipData.getItemAt(i)?.uri?.let { uris.add(it) }
                }
            } ?: run {
                data.data?.let { uris.add(it) }
            }

            val newFiles = uris.mapNotNull { uri ->
                val name = getFileName(uri, context)
                val exif = if (isImage(context, uri, name)) readExifLocation(context, uri) else null
                Attachment(
                    name = name,
                    uri = uri.toString(),
                    latitude = exif?.first,
                    longitude = exif?.second
                )
            }

            if (newFiles.isNotEmpty()) {
                onFilesSelected(attachedFiles + newFiles)
            }
        }
    }

    fun launchFilePicker() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "*/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        filePickerLauncher.launch(Intent.createChooser(intent, "Select files"))
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Add to this reminder",
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = "Photos and videos are attached to the reminder. Photos keep their GPS position when available.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { launchPhoto() },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Take photo", fontSize = 11.sp, maxLines = 1)
            }
            Button(
                onClick = { launchVideo() },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Quick video", fontSize = 11.sp, maxLines = 1)
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        OutlinedButton(
            onClick = { launchFilePicker() },
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
        ) {
            Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Attach a file from phone storage", fontSize = 12.sp)
        }

        if (attachedFiles.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    attachedFiles.forEach { attachment ->
                        FileItem(
                            attachment = attachment,
                            onClick = { onFileClick(attachment.uri) },
                            onRemove = {
                                val index = attachedFiles.indexOf(attachment)
                                if (index != -1) onFileRemove(index)
                            },
                            onLocationClick = { onLocationClick(attachment) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FileItem(
    attachment: Attachment,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    onLocationClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AttachmentThumbnail(fileName = attachment.name, fileUri = attachment.uri)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp)
                ) {
                    Text(
                        text = attachment.name,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1
                    )
                    if (attachment.hasLocation) {
                        Text(
                            text = "📍 ${attachment.locationText}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                }
            }

            Row {
                if (attachment.hasLocation) {
                    IconButton(onClick = onLocationClick, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Default.LocationOn,
                            contentDescription = "Open photo location",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.OpenInBrowser,
                        contentDescription = "View File",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Remove File",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AttachmentThumbnail(fileName: String, fileUri: String) {
    val context = LocalContext.current
    val isImage = remember(fileName, fileUri) { looksLikeImage(fileName, fileUri, context) }
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, fileUri) {
        if (isImage) {
            value = withContext(Dispatchers.IO) {
                loadThumbnail(context, Uri.parse(fileUri), 160)
            }
        }
    }

    val bitmapValue = bitmap
    if (isImage && bitmapValue != null) {
        Image(
            bitmap = bitmapValue.asImageBitmap(),
            contentDescription = fileName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(6.dp))
        )
    } else {
        Text(text = if (isImage) "🖼️" else "📎", fontSize = 18.sp)
    }
}

private fun looksLikeImage(fileName: String, fileUri: String, context: Context): Boolean {
    val mime = try {
        context.contentResolver.getType(Uri.parse(fileUri))
    } catch (e: Exception) {
        null
    }
    if (mime?.startsWith("image/") == true) return true
    val lower = fileName.lowercase()
    return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
        lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".bmp") ||
        lower.endsWith(".heic") || lower.endsWith(".heif")
}

private fun isImage(context: Context, uri: Uri, name: String): Boolean {
    val mime = try {
        context.contentResolver.getType(uri)
    } catch (e: Exception) {
        null
    }
    if (mime?.startsWith("image/") == true) return true
    val lower = name.lowercase()
    return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
        lower.endsWith(".webp") || lower.endsWith(".heic") || lower.endsWith(".heif")
}

private fun readExifLocation(context: Context, uri: Uri): Pair<Double, Double>? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val exif = ExifInterface(input)
            val latLong = exif.latLong
            if (latLong != null && latLong.size >= 2) {
                latLong[0].toDouble() to latLong[1].toDouble()
            } else {
                null
            }
        }
    } catch (e: Exception) {
        android.util.Log.d("FileAttachment", "No EXIF location: ${e.message}")
        null
    }
}

private fun loadThumbnail(context: Context, uri: Uri, maxSize: Int): android.graphics.Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > maxSize || bounds.outHeight / sample > maxSize) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
    } catch (e: Exception) {
        Log.e("FileAttachment", "Thumbnail failed: ${e.message}")
        null
    }
}

private fun getFileName(uri: Uri, context: Context): String {
    var fileName = "unknown_file"
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        cursor.moveToFirst()
        fileName = cursor.getString(nameIndex) ?: "unknown_file"
    }
    return fileName
}

// Function to format file attachments for storage in reminder content
fun formatFileAttachmentsForStorage(files: List<Attachment>): String {
    if (files.isEmpty()) return ""
    return files.joinToString("\n\n") { attachment ->
        val builder = StringBuilder()
        builder.append("📎 File: ${attachment.name}\nLink: ${attachment.uri}")
        if (attachment.hasLocation) {
            builder.append(
                String.format(
                    Locale.US,
                    "\n📍 Geo: %.6f,%.6f",
                    attachment.latitude,
                    attachment.longitude
                )
            )
        }
        builder.toString()
    }
}

// Function to parse file attachments from reminder content
fun parseFileAttachmentsFromContent(content: String): List<Attachment> {
    val pattern = Regex(
        "📎 File: ([^\\n]+)\\nLink: ([^\\n]+)(?:\\n📍 Geo: (-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?))?",
        RegexOption.DOT_MATCHES_ALL
    )
    return pattern.findAll(content).mapNotNull { match ->
        val name = match.groupValues[1].trim()
        val uri = match.groupValues[2].trim()
        if (name.isEmpty()) return@mapNotNull null
        Attachment(
            name = name,
            uri = uri,
            latitude = match.groupValues[3].toDoubleOrNull(),
            longitude = match.groupValues[4].toDoubleOrNull()
        )
    }.toList()
}

// Function to clean content for display (remove file attachments and their geo lines)
fun cleanContentForDisplay(content: String): String = AttachmentLocation.stripAttachments(content)
