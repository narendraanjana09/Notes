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
/** Where people reach us. Also shown on the web pages in docs/ and on both stores. */
const val SUPPORT_EMAIL = "notes.app09@gmail.com"

/** Starts an email to [address]. [onProblem] is called when there is no mail app. */
expect fun platformEmail(address: String, onProblem: () -> Unit)

/** Opens this app's page in the phone's own store (Google Play or the App Store) for a rating. [onProblem] gets a message when it can't. */
expect fun platformRateApp(onProblem: (String) -> Unit)
/** Closes the app and opens it again. Returns false where the system doesn't allow that (iOS), so the app starts over by itself. */
expect fun platformRelaunch(): Boolean
expect val platformIsAndroid: Boolean

/** The version people see in the store, e.g. "2.0.0". */
expect val platformAppVersion: String

/** Makes the system status / navigation bar icons dark on light themes and light on dark themes, following the app theme (not the phone's). */
expect fun platformSetSystemBarsDark(dark: Boolean)

/** True on iPhone-idiom devices, which put wide / closed-foldable navigation on a trailing vertical bar (iPhone Duo guidelines). */
expect val platformUsesSideBar: Boolean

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
