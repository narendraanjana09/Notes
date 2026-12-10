package com.nsa.notes.data

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

/**
 * Returns a function that opens the system photo picker; once the user chooses a picture it is copied
 * (downscaled) into the app's private storage and [onPicked] receives its file name.
 */
@Composable
expect fun rememberImagePicker(onPicked: (String) -> Unit): () -> Unit

/** Decodes a stored picture (already downscaled) or null if the file is missing, e.g. synced from another device. */
expect suspend fun loadStoredImage(name: String): ImageBitmap?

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
