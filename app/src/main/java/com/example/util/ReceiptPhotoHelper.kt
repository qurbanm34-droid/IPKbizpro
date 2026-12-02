package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.adaptiveBrandAccent
import com.example.ui.theme.adaptiveBrandBorder
import com.example.ui.theme.adaptiveBrandContainer
import com.example.ui.theme.adaptiveSecondaryText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object ReceiptPhotoStorage {
    private const val DIR_NAME = "receipt_photos"

    private fun getPhotosDir(context: Context): File {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun createTempCameraFile(context: Context): Pair<Uri, File> {
        val cacheDir = File(context.cacheDir, "camera_tmp")
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val tempFile = File(cacheDir, "cam_${UUID.randomUUID().toString().take(8)}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", tempFile)
        return uri to tempFile
    }

    suspend fun savePickedUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, 1440, 1440)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext null

            val scaled = scaleDownIfNeeded(bitmap, 1440)
            val outFile = File(getPhotosDir(context), "rcpt_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos)
            }
            if (scaled !== bitmap) scaled.recycle()
            bitmap.recycle()
            outFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveCapturedFile(context: Context, tempFile: File): String? = withContext(Dispatchers.IO) {
        if (!tempFile.exists() || tempFile.length() == 0L) return@withContext null
        try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempFile.absolutePath, boundsOpts)
            val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, 1440, 1440)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOpts) ?: return@withContext null
            val scaled = scaleDownIfNeeded(bitmap, 1440)
            val outFile = File(getPhotosDir(context), "rcpt_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos)
            }
            if (scaled !== bitmap) scaled.recycle()
            bitmap.recycle()
            runCatching { tempFile.delete() }
            outFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun loadScaledBitmap(path: String, maxDimPx: Int = 1024): Bitmap? {
        if (path.isBlank()) return null
        return try {
            val file = File(path)
            if (!file.exists()) return null
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
            val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDimPx, maxDimPx)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
            val scaled = scaleDownIfNeeded(bmp, maxDimPx)
            if (scaled !== bmp) bmp.recycle()
            scaled
        } catch (_: Exception) {
            null
        }
    }

    private fun computeInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (height > reqH || width > reqW) {
            val halfH = height / 2
            val halfW = width / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun scaleDownIfNeeded(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDim && h <= maxDim) return src
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, newW, newH, true)
    }
}

@Composable
fun rememberLoadedReceiptBitmap(path: String, maxDimPx: Int = 720): Bitmap? {
    val bmp by produceState<Bitmap?>(initialValue = null, path, maxDimPx) {
        value = if (path.isBlank()) null else withContext(Dispatchers.IO) {
            ReceiptPhotoStorage.loadScaledBitmap(path, maxDimPx)
        }
    }
    return bmp
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReceiptPhotoAttachmentField(
    photoPath: String,
    onPhotoPathChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Receipt / Bill Photo (رسید فوٹو)",
    isAiScanning: Boolean = false,
    onAiReadReceipt: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    var pendingPickedUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var cameraLaunchToken by remember { mutableStateOf(0) }
    var showZoomDialog by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingPickedUri = uri
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && pendingCameraFile != null) {
            cameraLaunchToken++
        } else {
            pendingCameraFile?.let { runCatching { it.delete() } }
            pendingCameraFile = null
        }
    }

    androidx.compose.runtime.LaunchedEffect(pendingPickedUri) {
        val uri = pendingPickedUri ?: return@LaunchedEffect
        val saved = ReceiptPhotoStorage.savePickedUri(context, uri)
        pendingPickedUri = null
        if (saved != null) {
            onPhotoPathChanged(saved)
        } else {
            Toast.makeText(context, "Could not load selected photo", Toast.LENGTH_SHORT).show()
        }
    }

    androidx.compose.runtime.LaunchedEffect(cameraLaunchToken) {
        if (cameraLaunchToken == 0) return@LaunchedEffect
        val file = pendingCameraFile ?: return@LaunchedEffect
        val saved = ReceiptPhotoStorage.saveCapturedFile(context, file)
        pendingCameraFile = null
        if (saved != null) {
            onPhotoPathChanged(saved)
        } else {
            Toast.makeText(context, "Could not save camera photo", Toast.LENGTH_SHORT).show()
        }
    }

    val previewBmp = rememberLoadedReceiptBitmap(photoPath, 640)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, adaptiveBrandBorder())
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Image, contentDescription = null, tint = adaptiveBrandAccent(), modifier = Modifier.size(18.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (photoPath.isNotBlank()) {
                    IconButton(
                        onClick = { onPhotoPathChanged("") },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove photo", tint = CrimsonLoss, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (photoPath.isNotBlank() && previewBmp != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 160.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, adaptiveBrandBorder(), RoundedCornerShape(10.dp))
                        .clickable { showZoomDialog = true }
                ) {
                    Image(
                        bitmap = previewBmp.asImageBitmap(),
                        contentDescription = "Receipt attachment preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.65f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.ZoomIn, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Text("View Full", color = Color.White, fontSize = 11.sp)
                        }
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .testTag("pick_receipt_gallery_btn"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Gallery", fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    onClick = {
                        try {
                            val (uri, file) = ReceiptPhotoStorage.createTempCameraFile(context)
                            pendingCameraFile = file
                            cameraLauncher.launch(uri)
                        } catch (_: Exception) {
                            Toast.makeText(context, "Camera unavailable on this device", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .testTag("capture_receipt_camera_btn"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Camera", fontWeight = FontWeight.SemiBold)
                }

                if (photoPath.isNotBlank() && onAiReadReceipt != null) {
                    Button(
                        onClick = { if (!isAiScanning) onAiReadReceipt(photoPath) },
                        enabled = !isAiScanning,
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .testTag("ai_read_receipt_btn"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        if (isAiScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isAiScanning) "Reading..." else "AI Read Receipt", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showZoomDialog && photoPath.isNotBlank()) {
        ReceiptPhotoViewerDialog(
            photoPath = photoPath,
            title = label,
            onDismiss = { showZoomDialog = false }
        )
    }
}

@Composable
fun ReceiptPhotoThumbnailBadge(
    photoPath: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Receipt Photo"
) {
    if (photoPath.isBlank()) return
    val bmp = rememberLoadedReceiptBitmap(photoPath, 240)
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(8.dp),
        color = adaptiveBrandContainer(),
        border = BorderStroke(1.dp, adaptiveBrandBorder())
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Receipt thumbnail",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            } else {
                Icon(Icons.Default.Image, contentDescription = "Receipt", tint = adaptiveBrandAccent(), modifier = Modifier.size(16.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = adaptiveBrandAccent(),
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun ReceiptPhotoViewerDialog(
    photoPath: String,
    title: String = "Receipt Photo",
    onDismiss: () -> Unit
) {
    val bmp = rememberLoadedReceiptBitmap(photoPath, 1600)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(12.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp, max = 480.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.06f))
                    )
                } else {
                    Text("Photo file could not be loaded from this device.", color = adaptiveSecondaryText())
                }
            }
        }
    }
}
