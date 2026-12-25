@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.nsa.notes.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.UIKit.UIApplication
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.popoverPresentationController
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.darwin.NSObject
import kotlinx.coroutines.launch
import platform.posix.memcpy

private fun imagesDir(): String {
    val dir = documentsPathForMedia() + "/images"
    NSFileManager.defaultManager.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
    return dir
}

internal fun documentsPathForMedia(): String {
    val url = NSFileManager.defaultManager.URLForDirectory(
        directory = platform.Foundation.NSDocumentDirectory, inDomain = platform.Foundation.NSUserDomainMask,
        appropriateForURL = null, create = true, error = null,
    )
    return requireNotNull(url?.path)
}

private class PhotoPickerDelegate(val onImages: (List<UIImage>) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, null)
        val providers = didFinishPicking.mapNotNull { (it as? PHPickerResult)?.itemProvider }
        if (providers.isEmpty()) return
        val slots = arrayOfNulls<UIImage>(providers.size)
        var remaining = providers.size
        providers.forEachIndexed { i, provider ->
            provider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ ->
                slots[i] = data?.let { UIImage.imageWithData(it) }
                remaining -= 1
                if (remaining == 0) onImages(slots.filterNotNull())
            }
        }
    }
}

private val keepAlive = mutableListOf<PhotoPickerDelegate>()

/** PHPicker runs out of process: it opens instantly and needs no photo-library permission. Several pictures can be chosen. */
@Composable
actual fun rememberImagePicker(onPicked: (List<String>) -> Unit): () -> Unit = remember {
    {
        val root = activeRootViewController()
        if (root != null) {
            val config = PHPickerConfiguration()
            config.selectionLimit = 10
            config.filter = PHPickerFilter.imagesFilter
            val picker = PHPickerViewController(config)
            val delegate = PhotoPickerDelegate { images ->
                // Encode off the main thread so the sheet closes and the UI stays responsive.
                kotlinx.coroutines.CoroutineScope(Dispatchers.Default).launch {
                    val base = nowMillis()
                    val names = images.mapIndexedNotNull { i, img ->
                        UIImageJPEGRepresentation(img, 0.85)?.let { data ->
                            val name = "img_${base + i}.jpg"
                            data.writeToFile(imagesDir() + "/" + name, atomically = true)
                            name
                        }
                    }
                    if (names.isNotEmpty()) withContext(Dispatchers.Main) { onPicked(names) }
                }
                keepAlive.clear()
            }
            keepAlive.add(delegate)
            picker.delegate = delegate
            root.presentViewController(picker, animated = true, completion = null)
        }
    }
}

actual suspend fun saveImageToGallery(name: String): Boolean = withContext(Dispatchers.Main) {
    val img = UIImage.imageWithContentsOfFile(imagesDir() + "/" + name) ?: return@withContext false
    platform.UIKit.UIImageWriteToSavedPhotosAlbum(img, null, null, null)
    true
}

actual fun platformShareImages(names: List<String>) {
    val root = activeRootViewController() ?: return
    val items = names.mapNotNull { UIImage.imageWithContentsOfFile(imagesDir() + "/" + it) }
    if (items.isEmpty()) return
    root.presentViewController(platform.UIKit.UIActivityViewController(items, null), animated = true, completion = null)
}

private fun sharedDir() = platform.Foundation.NSTemporaryDirectory() + "shared"
actual fun clearSharedPictures() { NSFileManager.defaultManager.removeItemAtPath(sharedDir(), error = null) }

actual class TallPicture actual constructor(width: Int, height: Int) {
    private val sheet = org.jetbrains.skia.Surface.makeRasterN32Premul(width, height)

    actual fun add(strip: ImageBitmap, top: Int) {
        val img = org.jetbrains.skia.Image.makeFromBitmap(strip.asSkiaBitmap())
        sheet.canvas.drawImage(img, 0f, top.toFloat())
        img.close()
    }

    actual suspend fun share(title: String): Boolean {
        val path = withContext(Dispatchers.Default) {
            val img = sheet.makeImageSnapshot()
            val bytes = img.encodeToData(org.jetbrains.skia.EncodedImageFormat.JPEG, 92)?.bytes
            img.close(); sheet.close()
            clearSharedPictures()
            val dir = sharedDir()
            NSFileManager.defaultManager.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
            val p = dir + "/" + pictureFileName(title)
            if (bytes != null && bytes.toNSData().writeToFile(p, atomically = true)) p else null
        } ?: return false
        val root = activeRootViewController() ?: return false
        val sheetVc = platform.UIKit.UIActivityViewController(listOf(NSURL.fileURLWithPath(path)), null)
        sheetVc.popoverPresentationController?.let { pop ->   // iPad shows it as a popover, which needs a place to point at
            pop.sourceView = root.view
            pop.sourceRect = root.view.bounds.useContents { platform.CoreGraphics.CGRectMake(size.width / 2, size.height / 2, 1.0, 1.0) }
            pop.permittedArrowDirections = 0u
        }
        root.presentViewController(sheetVc, animated = true, completion = null)
        return true
    }
}

actual suspend fun loadStoredImage(name: String, maxDim: Int): ImageBitmap? = withContext(Dispatchers.Default) {
    val data = NSData.dataWithContentsOfFile(imagesDir() + "/" + name) ?: return@withContext null
    val bytes = ByteArray(data.length.toInt())
    if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
    runCatching {
        val img = org.jetbrains.skia.Image.makeFromEncoded(bytes)
        val big = maxOf(img.width, img.height)
        if (maxDim > 0 && big > maxDim * 2) {
            // Thumbnail: draw the photo into a small surface so the grid never holds full-size pixels.
            val k = maxDim.toFloat() / big
            val w = maxOf(1, (img.width * k).toInt()); val h = maxOf(1, (img.height * k).toInt())
            val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(w, h)
            surface.canvas.drawImageRect(img, org.jetbrains.skia.Rect.makeWH(w.toFloat(), h.toFloat()))
            surface.makeImageSnapshot().toComposeImageBitmap()
        } else img.toComposeImageBitmap()
    }.getOrNull()
}

actual fun clearStoredFiles() {
    val fm = NSFileManager.defaultManager
    fm.removeItemAtPath(imagesDir(), error = null)
    val tmp = platform.Foundation.NSTemporaryDirectory()
    fm.contentsOfDirectoryAtPath(tmp, error = null)?.forEach { fm.removeItemAtPath(tmp + "/" + it, error = null) }   // shared pictures and exported zips
}

actual fun deleteStoredImage(name: String) {
    NSFileManager.defaultManager.removeItemAtPath(imagesDir() + "/" + name, error = null)
}

private fun NSData.toBytes(): ByteArray {
    val bytes = ByteArray(length.toInt())
    if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) }
    return bytes
}

private fun ByteArray.toNSData(): NSData = usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

actual fun readStoredImageBytes(name: String): ByteArray? = NSData.dataWithContentsOfFile(imagesDir() + "/" + name)?.toBytes()

actual fun writeStoredImageBytes(name: String, bytes: ByteArray) {
    bytes.toNSData().writeToFile(imagesDir() + "/" + name.substringAfterLast('/'), atomically = true)
}

@Composable
actual fun rememberFileExporter(): (name: String, bytes: ByteArray) -> Unit = remember {
    { name, bytes ->
        val path = platform.Foundation.NSTemporaryDirectory() + name
        bytes.toNSData().writeToFile(path, atomically = true)
        val root = activeRootViewController()
        root?.presentViewController(platform.UIKit.UIActivityViewController(listOf(NSURL.fileURLWithPath(path)), null), animated = true, completion = null)
    }
}

private class PickDocDelegate(val onData: (ByteArray?) -> Unit) : NSObject(), platform.UIKit.UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: platform.UIKit.UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
        val ok = url?.startAccessingSecurityScopedResource() ?: false
        val data = url?.path?.let { NSData.dataWithContentsOfFile(it) }?.toBytes()
        if (ok) url?.stopAccessingSecurityScopedResource()
        onData(data)
        docKeepAlive.clear()
    }
    override fun documentPickerWasCancelled(controller: platform.UIKit.UIDocumentPickerViewController) { docKeepAlive.clear() }
}

private val docKeepAlive = mutableListOf<PickDocDelegate>()

@Composable
actual fun rememberFileImporter(onPicked: (ByteArray) -> Unit): () -> Unit = remember {
    {
        val root = activeRootViewController()
        if (root != null) {
            val picker = platform.UIKit.UIDocumentPickerViewController(forOpeningContentTypes = listOf(platform.UniformTypeIdentifiers.UTTypeZIP), asCopy = true)
            val d = PickDocDelegate { it?.let(onPicked) }
            docKeepAlive.add(d); picker.delegate = d
            root.presentViewController(picker, animated = true, completion = null)
        }
    }
}
