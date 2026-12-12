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

/** Decodes a stored picture (already downscaled) or null if the file is missing, e.g. synced from another device. */
expect suspend fun loadStoredImage(name: String): ImageBitmap?

/** Removes a picture from private storage. */
expect fun deleteStoredImage(name: String)

/** Encrypts a picture file that was stored before encryption existed (no-op if already encrypted or missing). */
expect fun sealStoredImage(name: String)

/** Decrypted bytes of a stored picture (for backups), or null if absent. */
expect fun readStoredImageBytes(name: String): ByteArray?
/** Writes a picture restored from a backup. */
expect fun writeStoredImageBytes(name: String, bytes: ByteArray)

/** Lets the user save [bytes] as a file called `name` (system "save as" on Android, share sheet on iOS). */
@Composable
expect fun rememberFileExporter(): (name: String, bytes: ByteArray) -> Unit

/** Opens the system file picker; [onPicked] receives the chosen file's bytes. */
@Composable
expect fun rememberFileImporter(onPicked: (ByteArray) -> Unit): () -> Unit
