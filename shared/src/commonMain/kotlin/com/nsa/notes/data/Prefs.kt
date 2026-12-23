package com.nsa.notes.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode { Light, Dark, System }
enum class ViewMode { Grid, List }
enum class SortMode(val label: String) { LastEdited("Last edited"), Created("Date created"), Title("Title") }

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
    val sortMode: SortMode = SortMode.LastEdited,
    val showPreviews: Boolean = true,
    val userName: String = "",
    val userEmail: String = "",
    val userUid: String = "",
    val signedIn: Boolean = false,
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
        val sortMode = stringPreferencesKey("sort_mode")
        val showPreviews = booleanPreferencesKey("show_previews")
        val userName = stringPreferencesKey("user_name")
        val userEmail = stringPreferencesKey("user_email")
        val userUid = stringPreferencesKey("user_uid")
        val refreshToken = stringPreferencesKey("refresh_token")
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
            sortMode = p[K.sortMode]?.let { runCatching { SortMode.valueOf(it) }.getOrNull() } ?: SortMode.LastEdited,
            showPreviews = p[K.showPreviews] ?: true,
            userName = capitalizeName(p[K.userName].orEmpty()),
            userEmail = p[K.userEmail].orEmpty(),
            userUid = p[K.userUid].orEmpty(),
            signedIn = !p[K.userUid].isNullOrEmpty(),
            legacyLocalMigrated = p[K.legacyLocalMigrated] ?: false,
            legacyCloudMigrated = p[K.legacyCloudMigrated] ?: false,
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setOnboardingDone(v: Boolean) = store.edit { it[K.onboardingDone] = v }
    suspend fun setTheme(v: ThemeMode) = store.edit { it[K.theme] = v.name }
    suspend fun setNotifications(v: Boolean) = store.edit { it[K.notifications] = v }
    suspend fun setAutoSync(v: Boolean) = store.edit { it[K.autoSync] = v }
    suspend fun setViewMode(v: ViewMode) = store.edit { it[K.viewMode] = v.name }
    suspend fun setSortMode(v: SortMode) = store.edit { it[K.sortMode] = v.name }
    suspend fun setShowPreviews(v: Boolean) = store.edit { it[K.showPreviews] = v }
    suspend fun setLegacyLocalMigrated(v: Boolean) = store.edit { it[K.legacyLocalMigrated] = v }
    suspend fun setLegacyCloudMigrated(v: Boolean) = store.edit { it[K.legacyCloudMigrated] = v }
    suspend fun setUserName(v: String) = store.edit { it[K.userName] = v }

    suspend fun setUser(uid: String, name: String, email: String, refreshToken: String) = store.edit {
        it[K.userUid] = uid; it[K.userName] = name; it[K.userEmail] = email; it[K.refreshToken] = refreshToken
    }

    /** `createdAt` of notes deleted for good, so a sync can tell "deleted here" from "not downloaded yet". */
    suspend fun tombstones(): Set<Long> = store.data.map { p -> p[K.tombstones].orEmpty().mapNotNull { it.toLongOrNull() }.toSet() }.first()
    suspend fun addTombstones(ids: Collection<Long>) = store.edit { it[K.tombstones] = it[K.tombstones].orEmpty() + ids.map(Long::toString) }

    suspend fun refreshToken(): String? = store.data.map { it[K.refreshToken] }.first()

    suspend fun clearUser() = store.edit {
        it.remove(K.userUid); it.remove(K.userName); it.remove(K.userEmail); it.remove(K.refreshToken)
        it[K.autoSync] = false
    }
}
