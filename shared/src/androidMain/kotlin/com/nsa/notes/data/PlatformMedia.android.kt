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
import androidx.compose.ui.graphics.asAndroidBitmap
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
actual fun rememberImagePicker(onPicked: (List<String>) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val names = withContext(Dispatchers.IO) { uris.mapNotNull { runCatching { importImage(it) }.getOrNull() } }
            if (names.isNotEmpty()) onPicked(names)
        }
    }
    return { LockSession.allowTrip(); launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

actual suspend fun saveImageToGallery(name: String): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val src = File(imagesDir(), name).takeIf { it.exists() } ?: return@runCatching false
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "Notes_" + name)
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (android.os.Build.VERSION.SDK_INT >= 29) put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Notes")
        }
        if (android.os.Build.VERSION.SDK_INT < 29) return@runCatching false
        val cr = AndroidContext.app.contentResolver
        val uri = cr.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
        cr.openOutputStream(uri)?.use { out -> src.inputStream().use { it.copyTo(out) } }
        true
    }.getOrDefault(false)
}

actual fun platformShareImages(names: List<String>) {
    val ctx = AndroidContext.activity ?: AndroidContext.app
    val uris = ArrayList<Uri>(names.mapNotNull { n ->
        File(imagesDir(), n).takeIf { it.exists() }?.let { androidx.core.content.FileProvider.getUriForFile(AndroidContext.app, AndroidContext.app.packageName + ".files", it) }
    })
    if (uris.isEmpty()) return
    val send = if (uris.size == 1) android.content.Intent(android.content.Intent.ACTION_SEND).putExtra(android.content.Intent.EXTRA_STREAM, uris[0])
    else android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, uris)
    send.type = "image/jpeg"; send.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val chooser = android.content.Intent.createChooser(send, null)
    if (ctx !is android.app.Activity) chooser.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    ctx.startActivity(chooser)
}

/** Not in the cache folder: Android empties that when storage is low, even while another app is still reading the picture. */
private fun sharedDir() = File(AndroidContext.app.filesDir, "shared")
actual fun clearSharedPictures() { sharedDir().deleteRecursively() }

actual class TallPicture actual constructor(width: Int, height: Int) {
    private val sheet = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val canvas = android.graphics.Canvas(sheet)

    actual fun add(strip: ImageBitmap, top: Int) {
        val b = strip.asAndroidBitmap()
        // Strips come from the graphics chip; only an ordinary copy can be drawn into the sheet.
        val soft = if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false)
        canvas.drawBitmap(soft, 0f, top.toFloat(), null)
        if (soft !== b) soft.recycle()
        b.recycle()
    }

    actual suspend fun share(title: String): Boolean {
        val file = withContext(Dispatchers.IO) {
            clearSharedPictures()
            File(sharedDir().also { it.mkdirs() }, pictureFileName(title)).also { f -> f.outputStream().use { sheet.compress(Bitmap.CompressFormat.JPEG, 92, it) } }
        }
        sheet.recycle()
        val ctx = AndroidContext.activity ?: AndroidContext.app
        val uri = androidx.core.content.FileProvider.getUriForFile(AndroidContext.app, AndroidContext.app.packageName + ".files", file)
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("image/jpeg").putExtra(android.content.Intent.EXTRA_STREAM, uri)
            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri(null, uri)   // lets the share sheet itself read it, for the preview
        val chooser = android.content.Intent.createChooser(send, null)
        if (ctx !is android.app.Activity) chooser.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(chooser)
        return true
    }
}

actual suspend fun loadStoredImage(name: String, maxDim: Int): ImageBitmap? = withContext(Dispatchers.IO) {
    val f = File(imagesDir(), name)
    if (!f.exists()) return@withContext null
    runCatching {
        val opts = BitmapFactory.Options()
        if (maxDim > 0) {
            // Decode a thumbnail instead of the full photo: cuts memory and decode time on the grid.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, bounds)
            var n = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (n * 2) >= maxDim) n *= 2
            opts.inSampleSize = n
        }
        BitmapFactory.decodeFile(f.path, opts)?.asImageBitmap()
    }.getOrNull()
}

actual fun clearStoredFiles() {
    val ctx = AndroidContext.app
    imagesDir().deleteRecursively(); sharedDir().deleteRecursively()
    ctx.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    cancelAll(ctx); ctx.deleteSharedPreferences("reminders")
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
    return { name, bytes -> pending[0] = bytes; LockSession.allowTrip(); launcher.launch(name) }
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
