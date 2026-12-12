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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun FileAttachmentComponent(
    attachedFiles: List<Pair<String, String>>, // List of (fileName, fileUri)
    onFilesSelected: (List<Pair<String, String>>) -> Unit,
    onFileClick: (String) -> Unit = {},
    onFileRemove: (Int) -> Unit = {},
    onPhotoCaptured: () -> Unit = {}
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

    // Photo capture
    val photoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val target = pendingPhoto
        pendingPhoto = null
        if (success && target != null) {
            onFilesSelected(attachedFiles + (target.first to target.second.toString()))
            onPhotoCaptured()
        }
    }

    // Short video capture
    val videoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        val target = pendingVideo
        pendingVideo = null
        if (success && target != null) {
            onFilesSelected(attachedFiles + (target.first to target.second.toString()))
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

    // File picker launcher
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
                Pair(getFileName(uri, context), uri.toString())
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
            text = "Take a photo or a quick video with the camera, or attach a file from storage.",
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
                    attachedFiles.forEach { (fileName, fileUri) ->
                        FileItem(
                            fileName = fileName,
                            fileUri = fileUri,
                            onClick = { onFileClick(fileUri) },
                            onRemove = {
                                val index = attachedFiles.indexOf(Pair(fileName, fileUri))
                                if (index != -1) onFileRemove(index)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FileItem(
    fileName: String,
    fileUri: String,
    onClick: () -> Unit,
    onRemove: () -> Unit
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
                AttachmentThumbnail(fileName = fileName, fileUri = fileUri)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp)
                ) {
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1
                    )
                }
            }

            Row {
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

/** Shows a small thumbnail for images, a paperclip for everything else. */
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
fun formatFileAttachmentsForStorage(files: List<Pair<String, String>>): String {
    if (files.isEmpty()) return ""
    return files.joinToString("\n\n") { (fileName, fileUri) ->
        "📎 File: $fileName\nLink: $fileUri"
    }
}

// Function to parse file attachments from reminder content
fun parseFileAttachmentsFromContent(content: String): List<Pair<String, String>> {
    val files = mutableListOf<Pair<String, String>>()
    val filePattern = Regex("📎 File: ([^\n]+)\nLink: ([^\n\n]+)", RegexOption.DOT_MATCHES_ALL)
    val matches = filePattern.findAll(content)

    for (match in matches) {
        val fileName = match.groupValues[1].trim()
        val fileUri = match.groupValues[2].trim()
        if (fileName.isNotEmpty()) {
            files.add(Pair(fileName, fileUri))
        }
    }
    return files
}

// Function to clean content for display (remove file attachments)
fun cleanContentForDisplay(content: String): String {
    return content.replace(Regex("📎 File: [^\n]+\nLink: [^\n\n]+(\n\n)?"), "")
}
