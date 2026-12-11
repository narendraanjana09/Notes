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

private class PhotoPickerDelegate(val onImage: (UIImage?) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, null)
        val result = didFinishPicking.firstOrNull() as? PHPickerResult
        val provider = result?.itemProvider
        if (provider == null) { onImage(null); return }
        provider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ ->
            onImage(data?.let { UIImage.imageWithData(it) })
        }
    }
}

private val keepAlive = mutableListOf<PhotoPickerDelegate>()

/** PHPicker runs out of process: it opens instantly and needs no photo-library permission. */
@Composable
actual fun rememberImagePicker(onPicked: (String) -> Unit): () -> Unit = remember {
    {
        val root = UIApplication.sharedApplication.keyWindow?.rootViewController
        if (root != null) {
            val config = PHPickerConfiguration()
            config.selectionLimit = 1
            config.filter = PHPickerFilter.imagesFilter
            val picker = PHPickerViewController(config)
            val delegate = PhotoPickerDelegate { img ->
                // Encode off the main thread so the sheet closes and the UI stays responsive.
                kotlinx.coroutines.CoroutineScope(Dispatchers.Default).launch {
                    val data = img?.let { UIImageJPEGRepresentation(it, 0.85) }
                    if (data != null) {
                        val name = "img_${nowMillis()}.jpg"
                        data.writeToFile(imagesDir() + "/" + name, atomically = true)
                        withContext(Dispatchers.Main) { onPicked(name) }
                    }
                }
                keepAlive.clear()
            }
            keepAlive.add(delegate)
            picker.delegate = delegate
            root.presentViewController(picker, animated = true, completion = null)
        }
    }
}

actual suspend fun loadStoredImage(name: String): ImageBitmap? = withContext(Dispatchers.Default) {
    val data = NSData.dataWithContentsOfFile(imagesDir() + "/" + name) ?: return@withContext null
    val bytes = ByteArray(data.length.toInt())
    if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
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

actual fun readStoredImageBytes(name: String): ByteArray? = NSData.dataWithContentsOfFile(imagesDir() + "/" + name)?.toBytes()

actual fun writeStoredImageBytes(name: String, bytes: ByteArray) {
    bytes.toNSData().writeToFile(imagesDir() + "/" + name.substringAfterLast('/'), atomically = true)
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
            val picker = platform.UIKit.UIDocumentPickerViewController(forOpeningContentTypes = listOf(platform.UniformTypeIdentifiers.UTTypeZIP), asCopy = true)
            val d = PickDocDelegate { it?.let(onPicked) }
            docKeepAlive.add(d); picker.delegate = d
            root.presentViewController(picker, animated = true, completion = null)
        }
    }
}
