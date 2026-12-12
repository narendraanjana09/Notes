package com.nsa.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nsa.notes.auth.AuthOutcome
import com.nsa.notes.data.AppSettings
import com.nsa.notes.data.FolderEntity
import com.nsa.notes.data.MigrationResult
import com.nsa.notes.data.NoteEntity
import com.nsa.notes.data.SortMode
import com.nsa.notes.data.ThemeMode
import com.nsa.notes.data.ViewMode
import com.nsa.notes.data.nowMillis
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Single source of truth for the UI; survives configuration changes. */
@OptIn(FlowPreview::class)
class AppViewModel : ViewModel() {
    private val c = AppContainer.instance
    private val repo = c.repo
    private val prefs = c.prefs

    /** `null` until DataStore has loaded, so the UI can hold the splash instead of flashing defaults. */
    val settings: StateFlow<AppSettings?> = prefs.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val notes: StateFlow<List<NoteEntity>> = repo.activeNotes.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val trash: StateFlow<List<NoteEntity>> = repo.deletedNotes.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val folders: StateFlow<List<FolderEntity>> = repo.allFolders.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _ready = MutableStateFlow(false)
    /** True once folders exist and the one-time migration of v1 data has finished. */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    init {
        viewModelScope.launch {
            repo.ensureDefaultFolders()
            when (val r = c.migrator.migrateLocal()) {
                is MigrationResult.Migrated -> _messages.tryEmit("Moved ${r.notes} ${if (r.notes == 1) "note" else "notes"} from the old app")
                is MigrationResult.Failed -> _messages.tryEmit(r.reason)
                MigrationResult.NothingToMigrate -> {}
            }
            runCatching { repo.encryptExisting() }   // idempotent: seals notes/pictures stored before encryption existed
            repo.purgeExpiredTrash()
            _ready.value = true
            // A returning signed-in user: import any leftover v1 cloud data once, quietly.
            runCatching { c.auth.freshIdToken() }.getOrNull()?.let { (uid, token) -> migrateCloud(uid, token) }
        }
    }

    private var lastSyncError: String? = null

    init {
        // Auto Sync: whenever it's on and we're signed in, sync now and again after every local change settles.
        viewModelScope.launch {
            settings.filterNotNull().map { it.autoSync && it.signedIn }.distinctUntilChanged().collectLatest { on ->
                if (!on) return@collectLatest
                var first = true
                combine(notes, trash, folders) { _, _, _ -> }.debounce(1500).collect {
                    runCatching { c.sync.sync() }.onSuccess {
                        lastSyncError = null
                        if (first) { first = false; toast("Notes synced") }
                    }.onFailure { e ->
                        val m = "Sync failed: ${e.message ?: "check your connection"}"
                        if (m != lastSyncError) { lastSyncError = m; toast(m) }
                    }
                }
            }
        }
    }

    fun toast(message: String) { _messages.tryEmit(message) }

    // ---- onboarding / settings ----
    fun finishOnboarding() = viewModelScope.launch { prefs.setOnboardingDone(true) }
    fun setTheme(m: ThemeMode) = viewModelScope.launch { prefs.setTheme(m) }
    fun setNotifications(v: Boolean) = viewModelScope.launch { prefs.setNotifications(v) }
    fun setAutoSync(v: Boolean) = viewModelScope.launch {
        if (v && !prefs.current().signedIn) toast("Sign in to turn on Auto Sync") else prefs.setAutoSync(v)
    }
    fun setViewMode(m: ViewMode) = viewModelScope.launch { prefs.setViewMode(m) }
    fun setSortMode(m: SortMode) = viewModelScope.launch { prefs.setSortMode(m) }
    fun setShowPreviews(v: Boolean) = viewModelScope.launch { prefs.setShowPreviews(v) }
    fun setUserName(name: String) = viewModelScope.launch { prefs.setUserName(name.trim()) }

    // ---- notes ----
    suspend fun loadNote(id: Long): NoteEntity? = repo.get(id)

    suspend fun saveNote(note: NoteEntity): Long = repo.save(note.copy(updatedAt = nowMillis()))
    fun trashNote(id: Long) = viewModelScope.launch { repo.moveToTrash(id); toast("Note moved to Recently deleted") }
    fun restoreNote(id: Long) = viewModelScope.launch { repo.restore(id); toast("Note restored") }
    fun purgeTrash() = viewModelScope.launch { repo.purgeExpiredTrash() }
    /** Builds an encrypted, restorable backup (all notes, or just [id]) protected by [password]; hands the bytes to [onReady]. */
    fun exportBackup(id: Long? = null, password: String, onReady: (ByteArray) -> Unit) = viewModelScope.launch {
        runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { c.backup.export(password, id?.let { setOf(it) }) } }
            .onSuccess(onReady).onFailure { toast("Export failed: ${it.message}") }
    }
    fun exportReadable(onReady: (ByteArray) -> Unit) = viewModelScope.launch {
        runCatching { c.backup.exportReadable() }.onSuccess(onReady).onFailure { toast("Export failed: ${it.message}") }
    }
    fun importBackup(bytes: ByteArray, password: String? = null, onFinished: (wrongPassword: Boolean) -> Unit = {}) = viewModelScope.launch {
        runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { c.backup.import(bytes, password) } }.onSuccess {
            toast(if (it.notes == 0 && it.skipped > 0) "Everything in the backup is already here" else "Imported ${it.notes} ${if (it.notes == 1) "note" else "notes"}" + if (it.images > 0) " and ${it.images} ${if (it.images == 1) "picture" else "pictures"}" else "")
            onFinished(false)
        }.onFailure { if (it is com.nsa.notes.data.BackupWrongPassword) { toast("Wrong password"); onFinished(true) } else { toast("Import failed: ${it.message}"); onFinished(false) } }
    }
    fun deleteForever(id: Long) = viewModelScope.launch { repo.deleteForever(id) }
    fun emptyTrash() = viewModelScope.launch { repo.emptyTrash() }
    fun setPinned(id: Long, pinned: Boolean) = viewModelScope.launch { repo.setPinned(id, pinned) }
    fun markShared(id: Long) = viewModelScope.launch { repo.markShared(id) }
    fun duplicate(id: Long) = viewModelScope.launch { repo.duplicate(id)?.let { toast("Note duplicated") } }
    fun addFolder(name: String, style: String, onCreated: (Long) -> Unit = {}) = viewModelScope.launch { val id = repo.addFolder(name, style); onCreated(id) }
    fun clearAllData(onDone: () -> Unit) = viewModelScope.launch { repo.clearAll(); c.auth.signOut(); prefs.setOnboardingDone(false); onDone() }

    // ---- auth ----
    fun googleSignIn(onSuccess: () -> Unit) = launchAuth(onSuccess) { c.auth.signInWithGoogle() }
    fun appleSignIn(onSuccess: () -> Unit) = launchAuth(onSuccess) { c.auth.signInWithApple() }
    fun signOut(onDone: () -> Unit) = viewModelScope.launch { c.auth.signOut(); onDone() }

    private fun launchAuth(onSuccess: () -> Unit, call: suspend () -> AuthOutcome) = viewModelScope.launch {
        _busy.value = true
        try {
            when (val r = runCatching { call() }.getOrElse { AuthOutcome.Error(it.message ?: "Sign-in failed") }) {
                is AuthOutcome.Success -> { migrateCloud(r.uid, r.idToken); onSuccess() }
                AuthOutcome.Cancelled -> {}
                is AuthOutcome.Error -> toast(r.message)
            }
        } finally { _busy.value = false }
    }

    private suspend fun migrateCloud(uid: String, idToken: String) {
        when (val r = c.migrator.migrateCloud(uid, idToken)) {
            is MigrationResult.Migrated -> toast("Imported ${r.notes} ${if (r.notes == 1) "note" else "notes"} from your old account")
            is MigrationResult.Failed -> toast(r.reason)
            MigrationResult.NothingToMigrate -> {}
        }
    }
}
