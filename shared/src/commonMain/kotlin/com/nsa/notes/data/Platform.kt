package com.nsa.notes.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.room.RoomDatabase

/** Everything platform specific lives behind these declarations. */
expect fun platformDatabaseBuilder(): RoomDatabase.Builder<NotesDatabase>
expect fun platformDataStore(): DataStore<Preferences>

/** Opens the share sheet with [text]. */
expect fun platformShareText(text: String)
expect fun platformOpenUrl(url: String)
expect val platformIsAndroid: Boolean

/** A note as stored by v1 of the app (`notes_db` / `notes_table`). */
data class LegacyNote(val id: Int, val title: String, val description: String, val timeStamp: String?)

/** Values v1 kept in SharedPreferences ("Notes"). */
data class LegacyPrefs(val firstTime: String, val sync: String, val joinDate: String)

/** Reads, and afterwards deletes, v1's on-device data. iOS never had a v1, so it is empty there. */
expect class LegacyLocalSource() {
    fun hasLegacyData(): Boolean
    fun readNotes(): List<LegacyNote>
    fun readPrefs(): LegacyPrefs
    /** Removes the old database files and the old SharedPreferences. */
    fun deleteAll()
}
