package com.nsa.notes.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode { Light, Dark, System }
enum class ViewMode { Grid, List }

/** Capitalises the first letter of each part of a person's name ("narendra anjana" -> "Narendra Anjana"); other letters stay as typed. */
fun capitalizeName(name: String): String = buildString {
    name.forEachIndexed { i, ch -> append(if (i == 0 || name[i - 1].isWhitespace() || name[i - 1] == '-') ch.titlecaseChar() else ch) }
}

data class AppSettings(
    val onboardingDone: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.Light,
    val notifications: Boolean = true,
    val autoSync: Boolean = false,
    val viewMode: ViewMode = ViewMode.Grid,
    val userName: String = "",
    val userEmail: String = "",
    val userUid: String = "",
    val signedIn: Boolean = false,
    /** Stored picture name of the profile photo, or empty. */
    val userPhoto: String = "",
    val morningReminder: Boolean = true,
    val eveningReminder: Boolean = true,
    val lockMethod: LockMethod = LockMethod.None,
    val lockHint: String = "",
    /** True once v1's local data has been imported and deleted. */
    val legacyLocalMigrated: Boolean = false,
    /** True once v1's Firebase data has been imported and deleted. */
    val legacyCloudMigrated: Boolean = false,
)

/** Typed wrapper over a DataStore of preferences; the single place keys are defined. */
class Prefs(private val store: DataStore<Preferences>) {
    private object K {
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val theme = stringPreferencesKey("theme_mode")
        val notifications = booleanPreferencesKey("notifications")
        val autoSync = booleanPreferencesKey("auto_sync")
        val viewMode = stringPreferencesKey("view_mode")
        val userName = stringPreferencesKey("user_name")
        val userEmail = stringPreferencesKey("user_email")
        val userUid = stringPreferencesKey("user_uid")
        val userPhoto = stringPreferencesKey("user_photo")
        val morning = booleanPreferencesKey("reminder_morning")
        val evening = booleanPreferencesKey("reminder_evening")
        val lockMethod = stringPreferencesKey("lock_method")
        val lockSalt = stringPreferencesKey("lock_salt")
        val lockHash = stringPreferencesKey("lock_hash")
        val lockRounds = intPreferencesKey("lock_rounds")
        val lockHint = stringPreferencesKey("lock_hint")
        val refreshToken = stringPreferencesKey("refresh_token")
        val foldersMade = booleanPreferencesKey("folders_made")
        val personalRecoloured = booleanPreferencesKey("personal_recoloured")
        val folderOrderAt = longPreferencesKey("folder_order_at")
        val folderTombs = stringSetPreferencesKey("folder_tombstones")
        val goneImages = stringSetPreferencesKey("gone_images")
        val tombstones = stringSetPreferencesKey("tombstones")
        val legacyLocalMigrated = booleanPreferencesKey("legacy_local_migrated")
        val legacyCloudMigrated = booleanPreferencesKey("legacy_cloud_migrated")
    }

    val settings: Flow<AppSettings> = store.data.map { p ->
        AppSettings(
            onboardingDone = p[K.onboardingDone] ?: false,
            themeMode = p[K.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.Light,
            notifications = p[K.notifications] ?: true,
            autoSync = p[K.autoSync] ?: false,
            viewMode = p[K.viewMode]?.let { runCatching { ViewMode.valueOf(it) }.getOrNull() } ?: ViewMode.Grid,
            userName = capitalizeName(p[K.userName].orEmpty()),
            userEmail = p[K.userEmail].orEmpty(),
            userUid = p[K.userUid].orEmpty(),
            signedIn = !p[K.userUid].isNullOrEmpty(),
            userPhoto = p[K.userPhoto].orEmpty(),
            morningReminder = p[K.morning] ?: true,
            eveningReminder = p[K.evening] ?: true,
            lockMethod = p[K.lockMethod]?.let { runCatching { LockMethod.valueOf(it) }.getOrNull() } ?: LockMethod.None,
            lockHint = p[K.lockHint].orEmpty(),
            legacyLocalMigrated = p[K.legacyLocalMigrated] ?: false,
            legacyCloudMigrated = p[K.legacyCloudMigrated] ?: false,
        )
    }

    /** Back to a fresh install: every setting, the account and the lock. */
    suspend fun clearAll() = store.edit { it.clear() }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setOnboardingDone(v: Boolean) = store.edit { it[K.onboardingDone] = v }
    suspend fun setTheme(v: ThemeMode) = store.edit { it[K.theme] = v.name }
    suspend fun setNotifications(v: Boolean) = store.edit {
        it[K.notifications] = v
        if (v && it[K.morning] == false && it[K.evening] == false) { it[K.morning] = true; it[K.evening] = true }   // "on" must mean something arrives
    }
    suspend fun setAutoSync(v: Boolean) = store.edit { it[K.autoSync] = v }
    suspend fun setViewMode(v: ViewMode) = store.edit { it[K.viewMode] = v.name }
    suspend fun setLegacyLocalMigrated(v: Boolean) = store.edit { it[K.legacyLocalMigrated] = v }
    suspend fun setLegacyCloudMigrated(v: Boolean) = store.edit { it[K.legacyCloudMigrated] = v }
    suspend fun setUserName(v: String) = store.edit { it[K.userName] = v }

    suspend fun setUserPhoto(v: String) = store.edit { if (v.isEmpty()) it.remove(K.userPhoto) else it[K.userPhoto] = v }

    /** The two daily reminders; with both off, reminders as a whole are off. */
    suspend fun setReminders(morning: Boolean, evening: Boolean) = store.edit { it[K.morning] = morning; it[K.evening] = evening; it[K.notifications] = morning || evening }

    // ---- lock for private notes ----
    suspend fun usePhoneLock() = store.edit { clearLock(it); it[K.lockMethod] = LockMethod.Phone.name }
    suspend fun usePassword(password: String, hint: String) {
        val salt = PasswordHash.newSalt()
        val hash = PasswordHash.derive(password, salt)
        store.edit {
            it[K.lockMethod] = LockMethod.Password.name; it[K.lockSalt] = salt; it[K.lockHash] = hash; it[K.lockRounds] = PasswordHash.ROUNDS; it[K.lockHint] = hint
        }
    }
    suspend fun checkPassword(password: String): Boolean {
        val p = store.data.first()
        val salt = p[K.lockSalt] ?: return false; val hash = p[K.lockHash] ?: return false
        return PasswordHash.same(PasswordHash.derive(password, salt, p[K.lockRounds] ?: PasswordHash.ROUNDS), hash)
    }
    private fun clearLock(p: androidx.datastore.preferences.core.MutablePreferences) {
        p.remove(K.lockMethod); p.remove(K.lockSalt); p.remove(K.lockHash); p.remove(K.lockRounds); p.remove(K.lockHint)
    }

    suspend fun setUser(uid: String, name: String, email: String, refreshToken: String) = store.edit {
        it[K.userUid] = uid; it[K.userName] = name; it[K.userEmail] = email; it[K.refreshToken] = refreshToken
    }

    /** `createdAt` of notes deleted for good, so a sync can tell "deleted here" from "not downloaded yet". */
    suspend fun tombstones(): Set<Long> = store.data.map { p -> p[K.tombstones].orEmpty().mapNotNull { it.toLongOrNull() }.toSet() }.first()
    suspend fun addTombstones(ids: Collection<Long>) = store.edit { it[K.tombstones] = it[K.tombstones].orEmpty() + ids.map(Long::toString) }

    /** True once the default folders were made, so deleting every folder doesn't bring them back. */
    suspend fun foldersMade() = store.data.first()[K.foldersMade] ?: false
    suspend fun setFoldersMade() = store.edit { it[K.foldersMade] = true }
    suspend fun personalRecoloured() = store.data.first()[K.personalRecoloured] ?: false
    suspend fun setPersonalRecoloured() = store.edit { it[K.personalRecoloured] = true }

    /** Folders deleted or renamed here, by sync key. Only kept while signed in: they are about that account's cloud copy. */
    suspend fun folderTombs(): Map<String, FolderTomb> = store.data.first()[K.folderTombs].orEmpty().mapNotNull(::parseTomb).toMap()
    suspend fun addFolderTomb(key: String, tomb: FolderTomb) = store.edit { p ->
        if (p[K.userUid].isNullOrEmpty()) return@edit
        p[K.folderTombs] = p[K.folderTombs].orEmpty().filter { parseTomb(it)?.first != key }.toSet() + "${tomb.at}|$key|${tomb.to}"
    }
    private fun parseTomb(s: String): Pair<String, FolderTomb>? {
        val p = s.split('|'); if (p.size != 3) return null
        return p[1] to FolderTomb(p[0].toLongOrNull() ?: return null, p[2])
    }

    /** When the folders were last put in a different order, here or on another device; 0 if never. */
    suspend fun folderOrderAt(): Long = store.data.first()[K.folderOrderAt] ?: 0L
    suspend fun setFolderOrderAt(at: Long) = store.edit { it[K.folderOrderAt] = at }

    /** Pictures of notes deleted with their folder, still to be removed from the cloud. */
    suspend fun goneImages(): Set<String> = store.data.first()[K.goneImages].orEmpty()
    suspend fun addGoneImages(names: Collection<String>) = store.edit { if (!it[K.userUid].isNullOrEmpty() && names.isNotEmpty()) it[K.goneImages] = it[K.goneImages].orEmpty() + names }
    suspend fun clearGoneImage(name: String) = store.edit { it[K.goneImages] = it[K.goneImages].orEmpty() - name }

    suspend fun refreshToken(): String? = store.data.map { it[K.refreshToken] }.first()

    suspend fun clearUser() = store.edit {
        it.remove(K.userUid); it.remove(K.userName); it.remove(K.userEmail); it.remove(K.refreshToken); it.remove(K.userPhoto)
        it.remove(K.folderTombs); it.remove(K.goneImages); it.remove(K.folderOrderAt)
        it[K.autoSync] = false
    }
}
