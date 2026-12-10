package com.nsa.notes.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okio.Path.Companion.toPath
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication

@OptIn(ExperimentalForeignApi::class)
private fun documentsPath(): String {
    val url = NSFileManager.defaultManager.URLForDirectory(
        directory = NSDocumentDirectory, inDomain = NSUserDomainMask,
        appropriateForURL = null, create = true, error = null,
    )
    return requireNotNull(url?.path)
}

actual fun platformDatabaseBuilder(): RoomDatabase.Builder<NotesDatabase> =
    Room.databaseBuilder<NotesDatabase>(name = documentsPath() + "/notes_v2.db")
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.Default)

private var dataStore: DataStore<Preferences>? = null

actual fun platformDataStore(): DataStore<Preferences> = dataStore
    ?: PreferenceDataStoreFactory.createWithPath(
        scope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
        produceFile = { (documentsPath() + "/notes.preferences_pb").toPath() },
    ).also { dataStore = it }

actual fun platformShareText(text: String) {
    val root = UIApplication.sharedApplication.keyWindow?.rootViewController ?: return
    root.presentViewController(UIActivityViewController(listOf(text), null), animated = true, completion = null)
}

actual fun platformOpenUrl(url: String) {
    NSURL.URLWithString(url)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any?>(), null) }
}

actual val platformIsAndroid: Boolean = false

/** iOS never shipped v1, so there is never anything to migrate. */
actual class LegacyLocalSource actual constructor() {
    actual fun hasLegacyData(): Boolean = false
    actual fun readNotes(): List<LegacyNote> = emptyList()
    actual fun readPrefs(): LegacyPrefs = LegacyPrefs("", "", "")
    actual fun deleteAll() {}
}
