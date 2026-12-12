@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.nsa.notes.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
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
        val root = UIApplication.sharedApplication.keyWindow?.rootViewController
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
                            writeStoredImageBytes(name, data.toBytes())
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
    val img = readStoredImageBytes(name)?.let { UIImage.imageWithData(it.toNSData()) } ?: return@withContext false
    platform.UIKit.UIImageWriteToSavedPhotosAlbum(img, null, null, null)
    true
}

actual fun platformShareImages(names: List<String>) {
    val root = UIApplication.sharedApplication.keyWindow?.rootViewController ?: return
    val items = names.mapNotNull { n -> readStoredImageBytes(n)?.let { UIImage.imageWithData(it.toNSData()) } }
    if (items.isEmpty()) return
    root.presentViewController(platform.UIKit.UIActivityViewController(items, null), animated = true, completion = null)
}

actual suspend fun loadStoredImage(name: String): ImageBitmap? = withContext(Dispatchers.Default) {
    val bytes = readStoredImageBytes(name) ?: return@withContext null
    runCatching { org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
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

actual fun readStoredImageBytes(name: String): ByteArray? =
    NSData.dataWithContentsOfFile(imagesDir() + "/" + name)?.toBytes()?.let { com.nsa.notes.crypto.Vault.openBytes(it, name) }

actual fun sealStoredImage(name: String) {
    val raw = NSData.dataWithContentsOfFile(imagesDir() + "/" + name)?.toBytes() ?: return
    if (!com.nsa.notes.crypto.Vault.isSealedBytes(raw)) com.nsa.notes.crypto.Vault.sealBytes(raw, name).toNSData().writeToFile(imagesDir() + "/" + name, atomically = true)
}

actual fun writeStoredImageBytes(name: String, bytes: ByteArray) {
    val n = name.substringAfterLast('/')
    com.nsa.notes.crypto.Vault.sealBytes(bytes, n).toNSData().writeToFile(imagesDir() + "/" + n, atomically = true)
}

@Composable
actual fun rememberFileExporter(): (name: String, bytes: ByteArray) -> Unit = remember {
    { name, bytes ->
        val path = platform.Foundation.NSTemporaryDirectory() + name
        bytes.toNSData().writeToFile(path, atomically = true)
        val root = UIApplication.sharedApplication.keyWindow?.rootViewController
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
        val root = UIApplication.sharedApplication.keyWindow?.rootViewController
        if (root != null) {
            val picker = platform.UIKit.UIDocumentPickerViewController(forOpeningContentTypes = listOf(platform.UniformTypeIdentifiers.UTTypeData), asCopy = true)
            val d = PickDocDelegate { it?.let(onPicked) }
            docKeepAlive.add(d); picker.delegate = d
            root.presentViewController(picker, animated = true, completion = null)
        }
    }
}
