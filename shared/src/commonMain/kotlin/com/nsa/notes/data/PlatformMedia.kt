package com.nsa.notes.data

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

/**
 * Returns a function that opens the system photo picker (several pictures allowed); once chosen they are copied
 * (downscaled) into the app's private storage and [onPicked] receives its file name.
 */
@Composable
expect fun rememberImagePicker(onPicked: (List<String>) -> Unit): () -> Unit

/** Saves a stored picture into the device gallery / Photos. Returns false if it could not be written. */
expect suspend fun saveImageToGallery(name: String): Boolean

/** Opens the share sheet with the given stored pictures. */
expect fun platformShareImages(names: List<String>)

/** A tall picture put together from strips, so a note of any length fits; [share] saves it as "[title].jpg" and opens the share sheet. */
expect class TallPicture(width: Int, height: Int) {
    fun add(strip: ImageBitmap, top: Int)
    suspend fun share(title: String): Boolean
}

/** Removes the picture left from the last share. */
expect fun clearSharedPictures()

/** [title] without the characters a file name can't have. */
internal fun pictureFileName(title: String): String =
    title.map { if (it.isLetterOrDigit() || it == ' ' || it == '-' || it == '_') it else ' ' }.joinToString("").replace(Regex(" +"), " ").trim().take(40).trim().ifEmpty { "Note" } + ".jpg"

/** Decodes a stored picture (already downscaled) or null if the file is missing, e.g. synced from another device. */
expect suspend fun loadStoredImage(name: String, maxDim: Int = 0): ImageBitmap?

/** Small in-memory cache of decoded pictures (about 48 MB), so scrolling the grid never re-decodes a photo. Main thread only. */
object ImageCache {
    private const val BUDGET = 48 * 1024 * 1024
    private val map = LinkedHashMap<String, ImageBitmap>()
    private var bytes = 0
    private fun size(b: ImageBitmap) = b.width * b.height * 4

    fun clear() { map.clear(); bytes = 0 }

    /** The picture if it is already decoded, so a card scrolled back to shows it at once. */
    fun peek(name: String, maxDim: Int): ImageBitmap? = map["$name@$maxDim"]

    suspend fun load(name: String, maxDim: Int): ImageBitmap? {
        val key = "$name@$maxDim"
        map.remove(key)?.let { map[key] = it; return it }
        val b = loadStoredImage(name, maxDim) ?: return null
        map[key] = b; bytes += size(b)
        val it = map.entries.iterator()
        while (bytes > BUDGET && map.size > 1 && it.hasNext()) { val e = it.next(); bytes -= size(e.value); it.remove() }
        return b
    }
}

/** Removes everything the app keeps in files of its own: all pictures, shared and exported copies, and leftovers. */
expect fun clearStoredFiles()

/** Removes a picture from private storage. */
expect fun deleteStoredImage(name: String)

/** Raw bytes of a stored picture (for backups), or null if absent. */
expect fun readStoredImageBytes(name: String): ByteArray?
/** Writes a picture restored from a backup. */
expect fun writeStoredImageBytes(name: String, bytes: ByteArray)

/** Lets the user save [bytes] as a file called `name` (system "save as" on Android, share sheet on iOS). */
@Composable
expect fun rememberFileExporter(): (name: String, bytes: ByteArray) -> Unit

/** Opens the system file picker; [onPicked] receives the chosen file's bytes. */
@Composable
expect fun rememberFileImporter(onPicked: (ByteArray) -> Unit): () -> Unit
