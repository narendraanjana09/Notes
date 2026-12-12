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
    val buf = java.io.ByteArrayOutputStream(); bmp.compress(Bitmap.CompressFormat.JPEG, 88, buf)
    File(imagesDir(), name).writeBytes(com.nsa.notes.crypto.Vault.sealBytes(buf.toByteArray(), name))
    return name
}

@Composable
actual fun rememberImagePicker(onPicked: (List<String>) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val names = withContext(Dispatchers.IO) { uris.mapNotNull { runCatching { importImage(it) }.getOrNull() } }
            if (names.isNotEmpty()) onPicked(names)
        }
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

actual suspend fun saveImageToGallery(name: String): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val plain = readStoredImageBytes(name) ?: return@runCatching false
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "Notes_" + name)
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (android.os.Build.VERSION.SDK_INT >= 29) put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Notes")
        }
        if (android.os.Build.VERSION.SDK_INT < 29) return@runCatching false
        val cr = AndroidContext.app.contentResolver
        val uri = cr.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
        cr.openOutputStream(uri)?.use { out -> out.write(plain) }
        true
    }.getOrDefault(false)
}

actual fun platformShareImages(names: List<String>) {
    val ctx = AndroidContext.activity ?: AndroidContext.app
    File(AndroidContext.app.cacheDir, "shared").listFiles()?.forEach { it.delete() }   // drop plain copies from earlier shares
    val uris = ArrayList<Uri>(names.mapNotNull { n ->
        readStoredImageBytes(n)?.let { bytes ->
            // Pictures are encrypted at rest, so share a short-lived plain copy from the cache folder.
            val tmp = File(AndroidContext.app.cacheDir, "shared").also { it.mkdirs() }.let { File(it, n) }.also { it.writeBytes(bytes) }
            androidx.core.content.FileProvider.getUriForFile(AndroidContext.app, AndroidContext.app.packageName + ".files", tmp)
        }
    })
    if (uris.isEmpty()) return
    val send = if (uris.size == 1) android.content.Intent(android.content.Intent.ACTION_SEND).putExtra(android.content.Intent.EXTRA_STREAM, uris[0])
    else android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, uris)
    send.type = "image/jpeg"; send.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val chooser = android.content.Intent.createChooser(send, null)
    if (ctx !is android.app.Activity) chooser.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    ctx.startActivity(chooser)
}

actual suspend fun loadStoredImage(name: String): ImageBitmap? = withContext(Dispatchers.IO) {
    val bytes = readStoredImageBytes(name)
    if (bytes == null) null else runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
}

actual fun deleteStoredImage(name: String) { File(imagesDir(), name).delete() }

actual fun readStoredImageBytes(name: String): ByteArray? =
    File(imagesDir(), name).takeIf { it.exists() }?.readBytes()?.let { com.nsa.notes.crypto.Vault.openBytes(it, name) }

actual fun sealStoredImage(name: String) {
    val f = File(imagesDir(), name).takeIf { it.exists() } ?: return
    val raw = f.readBytes()
    if (!com.nsa.notes.crypto.Vault.isSealedBytes(raw)) f.writeBytes(com.nsa.notes.crypto.Vault.sealBytes(raw, name))
}

actual fun writeStoredImageBytes(name: String, bytes: ByteArray) { val n = File(name).name; File(imagesDir(), n).writeBytes(com.nsa.notes.crypto.Vault.sealBytes(bytes, n)) }

@Composable
actual fun rememberFileExporter(): (name: String, bytes: ByteArray) -> Unit {
    val pending = androidx.compose.runtime.remember { arrayOfNulls<ByteArray>(1) }
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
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
