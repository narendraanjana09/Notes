package com.nsa.notes.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun imagesDir(): File = File(AndroidContext.app.filesDir, "images").also { it.mkdirs() }

/** Decodes [uri] at no more than [max] px on the long edge and stores it as JPEG; returns the file name. */
private fun importImage(uri: Uri, max: Int = 1600): String? {
    val cr = AndroidContext.app.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= max) sample *= 2
    val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
    val name = "img_${nowMillis()}.jpg"
    File(imagesDir(), name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
    return name
}

@Composable
actual fun rememberImagePicker(onPicked: (String) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { withContext(Dispatchers.IO) { runCatching { importImage(uri) }.getOrNull() }?.let(onPicked) }
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

actual suspend fun loadStoredImage(name: String): ImageBitmap? = withContext(Dispatchers.IO) {
    val f = File(imagesDir(), name)
    if (!f.exists()) null else runCatching { BitmapFactory.decodeFile(f.path)?.asImageBitmap() }.getOrNull()
}

actual fun deleteStoredImage(name: String) { File(imagesDir(), name).delete() }

actual fun readStoredImageBytes(name: String): ByteArray? = File(imagesDir(), name).takeIf { it.exists() }?.readBytes()

actual fun writeStoredImageBytes(name: String, bytes: ByteArray) { File(imagesDir(), File(name).name).writeBytes(bytes) }

@Composable
actual fun rememberFileExporter(): (name: String, bytes: ByteArray) -> Unit {
    val pending = androidx.compose.runtime.remember { arrayOfNulls<ByteArray>(1) }
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val data = pending[0]; pending[0] = null
        if (uri != null && data != null) scope.launch(Dispatchers.IO) {
            runCatching { AndroidContext.app.contentResolver.openOutputStream(uri)?.use { it.write(data) } }
        }
    }
    return { name, bytes -> pending[0] = bytes; launcher.launch(name) }
}

@Composable
actual fun rememberFileImporter(onPicked: (ByteArray) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val data = withContext(Dispatchers.IO) { runCatching { AndroidContext.app.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull() }
            if (data != null) onPicked(data)
        }
    }
    return { launcher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
}
