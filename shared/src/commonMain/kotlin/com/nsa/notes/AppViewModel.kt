package com.nsa.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nsa.notes.auth.AuthOutcome
import com.nsa.notes.data.AppSettings
import com.nsa.notes.data.FolderEntity
import com.nsa.notes.data.MigrationResult
import com.nsa.notes.data.NoteEntity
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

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
    private val _migrating = MutableStateFlow(false)
    /** True while old notes are being moved in (shows the "moving your notes" dialog). */
    val migrating: StateFlow<Boolean> = _migrating.asStateFlow()
    private val _askSync = MutableStateFlow(false)
    /** True after a sign-in when Auto Sync is still off (shows the "turn on Auto Sync?" sheet). */
    val askSync: StateFlow<Boolean> = _askSync.asStateFlow()
    fun answerSync(on: Boolean) { _askSync.value = false; if (on) setAutoSync(true) }
    private var migrationShownAt = 0L
    private val showMigrating = { migrationShownAt = nowMillis(); _migrating.value = true }
    /** Keeps the dialog up long enough to read, so it never just flashes. */
    private suspend fun hideMigrating() {
        if (!_migrating.value) return
        val left = 1600 - (nowMillis() - migrationShownAt)
        if (left > 0) kotlinx.coroutines.delay(left)
        _migrating.value = false
    }
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _ready = MutableStateFlow(false)
    /** True once folders exist and the one-time migration of v1 data has finished. */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    init {
        viewModelScope.launch {
            Perf.trace("startup.ensureFolders") { repo.ensureDefaultFolders() }
            when (val r = Perf.trace("startup.migrateLocal") { c.migrator.migrateLocal(showMigrating) }.also { hideMigrating() }) {
                is MigrationResult.Migrated -> _messages.tryEmit("Moved ${r.notes} ${if (r.notes == 1) "note" else "notes"} from the old app")
                is MigrationResult.Failed -> _messages.tryEmit("Couldn't bring your old notes across. They are safe; we'll try again next time.")
                MigrationResult.NothingToMigrate -> {}
            }
            repo.purgeExpiredTrash()
            _ready.value = true
            // A returning signed-in user: import any leftover v1 cloud data once, quietly.
            runCatching { c.auth.freshIdToken() }.getOrNull()?.let { (uid, token) -> migrateCloud(uid, token) }
        }
    }

    /** Set when the user turns Auto Sync on: the next result gets a message. After that syncing is silent, or it would be said on every launch. */
    private var sayWhenSynced = false
    private var saidSyncFailed = false

    init {
        // Auto Sync: whenever it's on and we're signed in, sync now and again after every local change settles.
        viewModelScope.launch {
            settings.filterNotNull().map { it.autoSync && it.signedIn }.distinctUntilChanged().collectLatest { on ->
                if (!on) return@collectLatest
                combine(notes, trash, folders) { _, _, _ -> }.debounce(1500).collect {
                    runCatching { c.sync.sync() }.onSuccess {
                        if (sayWhenSynced) { sayWhenSynced = false; toast("Notes synced") }
                    }.onFailure { e ->
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        val offline = isOffline(e)
                        // Being offline is normal and sorts itself out, so it is only worth a word right after turning sync on.
                        if (sayWhenSynced || (!offline && !saidSyncFailed)) {
                            if (!offline) saidSyncFailed = true
                            sayWhenSynced = false
                            toast(if (offline) "You're offline. Notes will sync when you're back online." else "Couldn't sync your notes right now. We'll try again soon.")
                        }
                    }
                }
            }
        }
    }

    /** True when the failure looks like a missing / flaky network rather than a server or app problem. */
    private fun isOffline(e: Throwable): Boolean {
        val n = e::class.simpleName.orEmpty() + " " + e.message.orEmpty()
        return listOf("UnresolvedAddress", "UnknownHost", "ConnectException", "Timeout", "Unable to resolve", "offline", "Network", "SocketException", "nodename").any { n.contains(it, true) }
    }

    fun toast(message: String) { _messages.tryEmit(message) }

    // ---- onboarding / settings ----
    fun finishOnboarding() = viewModelScope.launch { prefs.setOnboardingDone(true) }
    fun setTheme(m: ThemeMode) = viewModelScope.launch { prefs.setTheme(m) }
    fun setNotifications(v: Boolean) = viewModelScope.launch { prefs.setNotifications(v) }
    fun setAutoSync(v: Boolean) = viewModelScope.launch {
        if (v && !prefs.current().signedIn) toast("Sign in to turn on Auto Sync") else { sayWhenSynced = v; prefs.setAutoSync(v) }
    }
    fun setViewMode(m: ViewMode) = viewModelScope.launch { prefs.setViewMode(m) }
    fun setUserName(name: String) = viewModelScope.launch { prefs.setUserName(name.trim()) }

    fun setUserPhoto(name: String) = viewModelScope.launch {
        val old = prefs.current().userPhoto
        if (old == name) return@launch
        prefs.setUserPhoto(name)
        if (old.isNotEmpty()) com.nsa.notes.data.deleteStoredImage(old)
    }
    fun setReminders(morning: Boolean, evening: Boolean) = viewModelScope.launch { prefs.setReminders(morning, evening) }

    // ---- locked notes ----
    private val _unlocked = MutableStateFlow(false)
    /** True while the locked notes may be shown. Kept in memory only, so a restarted app is always locked. */
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()
    fun setUnlocked(v: Boolean) { _unlocked.value = v }
    private var wrongTries = 0
    private var waitUntil = 0L
    /** Checks the password; after five wrong ones in a row there is a 30 second pause. [onResult] gets null when right, else what to say. */
    fun checkPassword(password: String, onResult: (String?) -> Unit) = viewModelScope.launch {
        val left = (waitUntil - nowMillis() + 999) / 1000
        if (left > 0) { onResult("Too many tries. Wait $left seconds and try again."); return@launch }
        if (withContext(Dispatchers.Default) { prefs.checkPassword(password) }) { wrongTries = 0; onResult(null) }
        else {
            wrongTries++
            if (wrongTries >= 5) { wrongTries = 0; waitUntil = nowMillis() + 30_000; onResult("Too many tries. Wait 30 seconds and try again.") }
            else onResult("That password isn't right. Try again.")
        }
    }
    fun usePhoneLock(onDone: () -> Unit) = viewModelScope.launch { prefs.usePhoneLock(); settings.first { it?.lockMethod == com.nsa.notes.data.LockMethod.Phone }; onDone() }
    fun usePassword(password: String, hint: String, onDone: () -> Unit) = viewModelScope.launch {
        withContext(Dispatchers.Default) { prefs.usePassword(password, hint.trim()) }
        settings.first { it?.lockMethod == com.nsa.notes.data.LockMethod.Password }; onDone()
    }

    // ---- notes ----
    suspend fun loadNote(id: Long): NoteEntity? = repo.get(id)

    suspend fun saveNote(note: NoteEntity): Long = note.id.takeIf { it != 0L }.let { id ->
        // The editor holds its own copy; never let it bring a deleted note back, forget that it was shared or change its lock.
        val now = id?.let { repo.get(it) }
        repo.save(note.copy(updatedAt = nowMillis(), deletedAt = now?.deletedAt ?: note.deletedAt, sharedAt = now?.sharedAt ?: note.sharedAt, locked = now?.locked ?: note.locked))
    }
    fun trashNote(id: Long) = viewModelScope.launch { repo.moveToTrash(id); toast("Note moved to Recently deleted") }
    fun recoverNotes(ids: List<Long>) = viewModelScope.launch { ids.forEach { repo.restore(it) }; toast(if (ids.size == 1) "Note recovered" else "${ids.size} notes recovered") }
    fun purgeTrash() = viewModelScope.launch { repo.purgeExpiredTrash() }
    /** Builds a backup zip (all notes, or just [id]) and hands the bytes to [onReady]. */
    fun exportBackup(id: Long? = null, onReady: (ByteArray) -> Unit) = viewModelScope.launch {
        runCatching { c.backup.export(id?.let { setOf(it) }) }.onSuccess(onReady).onFailure { toast("Couldn't export your notes. Please try again.") }
    }
    fun exportReadable(onReady: (ByteArray) -> Unit) = viewModelScope.launch {
        runCatching { c.backup.exportReadable() }.onSuccess(onReady).onFailure { toast("Couldn't export your notes. Please try again.") }
    }
    fun importBackup(bytes: ByteArray) = viewModelScope.launch {
        runCatching { c.backup.import(bytes) }.onSuccess {
            toast(if (it.notes == 0 && it.skipped > 0) "Everything in the backup is already here" else "Imported ${it.notes} ${if (it.notes == 1) "note" else "notes"}" + if (it.images > 0) " and ${it.images} ${if (it.images == 1) "picture" else "pictures"}" else "")
        }.onFailure { toast("That file couldn't be imported. Choose a backup made with this app.") }
    }
    fun deleteForever(ids: List<Long>) = viewModelScope.launch { repo.deleteForever(ids); toast(if (ids.size == 1) "Note deleted" else "${ids.size} notes deleted") }
    /** A note left with nothing in it goes for good: there is nothing to recover. */
    fun dropEmptyNote(id: Long) = viewModelScope.launch { repo.deleteForever(listOf(id)) }
    fun emptyTrash() = viewModelScope.launch { repo.emptyTrash() }
    fun setPinned(id: Long, pinned: Boolean) = viewModelScope.launch { repo.setPinned(id, pinned) }
    fun setLocked(id: Long, locked: Boolean) = viewModelScope.launch { repo.setLocked(id, locked); toast(if (locked) "Locked. Find it in Profile, under Locked notes." else "Note unlocked") }
    /** Locks without a message; the "Note locked" page says it instead. */
    fun lockQuietly(id: Long) = viewModelScope.launch { repo.setLocked(id, true) }
    fun markShared(id: Long) = viewModelScope.launch { repo.markShared(id) }
    fun duplicate(id: Long) = viewModelScope.launch { repo.duplicate(id)?.let { toast("Note duplicated") } }
    fun addFolder(name: String, style: String, onCreated: (Long) -> Unit = {}) = viewModelScope.launch { val id = repo.addFolder(name, style); onCreated(id) }
    fun arrangeFolders(ids: List<Long>) = viewModelScope.launch { repo.arrangeFolders(ids) }
    fun editFolder(id: Long, name: String, style: String) = viewModelScope.launch { repo.editFolder(id, name, style) }
    /** Notes and folder go for good, here and (with Auto Sync on) in the cloud. */
    fun deleteFolder(id: Long) = viewModelScope.launch { withContext(kotlinx.coroutines.NonCancellable) { repo.deleteFolder(id) }; toast("Folder deleted") }
    private val _clearing = MutableStateFlow(false)
    /** True from the final "Clear Data" until the app has started over. */
    val clearing: StateFlow<Boolean> = _clearing.asStateFlow()

    /**
     * Back to a fresh install. Signed in, the cloud copy (notes, pictures, legacy data) and the account go first, and nothing
     * on the device is touched unless that worked. Then every note, folder, picture and setting goes, and [onDone] starts the app over.
     */
    fun clearAllData(onDone: () -> Unit) {
        if (_clearing.value) return
        _clearing.value = true
        viewModelScope.launch {
            val shownAt = nowMillis()
            val problem = c.sync.paused {
                deleteAccountAndCloud()?.let { return@paused it }
                try {
                    withContext(kotlinx.coroutines.NonCancellable) {
                        repo.clearAll()
                        withContext(Dispatchers.Default) { com.nsa.notes.data.LegacyLocalSource().deleteAll(); com.nsa.notes.data.clearStoredFiles() }
                        com.nsa.notes.data.ImageCache.clear()
                        prefs.clearAll()
                    }
                    null
                } catch (e: Exception) {
                    CrashReporter.record("clear data", e)
                    "Couldn't clear everything. Please try again."
                }
            }
            kotlinx.coroutines.delay((1400 - (nowMillis() - shownAt)).coerceAtLeast(0))   // long enough to read, so the page never just flashes
            if (problem != null) { _clearing.value = false; toast(problem) } else onDone()
        }
    }

    /** Null when done or signed out, else what to tell the user. */
    private suspend fun deleteAccountAndCloud(): String? {
        if (!prefs.current().signedIn) return null
        val again = "Please sign out and sign in again, then clear your data."
        return try {
            val (uid, token) = c.auth.freshIdToken() ?: return again
            listOf("NotesApp/v2/$uid", "NotesApp/images/$uid", "NotesApp/data/$uid", "NotesApp/users/$uid").forEach { c.cloud.delete(it, token) }
            c.auth.deleteAccount(token)
            null
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (e: com.nsa.notes.auth.SignInAgainException) { again
        } catch (e: Exception) {
            CrashReporter.record("account deletion", e)
            if (isOffline(e)) "You're offline. Connect to the internet to delete your account and data." else "Couldn't delete your account. Please try again."
        }
    }

    // ---- auth ----
    fun googleSignIn(onSuccess: () -> Unit) = launchAuth(onSuccess) { c.auth.signInWithGoogle() }
    fun appleSignIn(onSuccess: () -> Unit) = launchAuth(onSuccess) { c.auth.signInWithApple() }
    fun signOut(onDone: () -> Unit) = viewModelScope.launch { c.auth.signOut(); onDone() }

    private var afterName: () -> Unit = {}
    private val _confirmName = MutableStateFlow<AuthOutcome.Success?>(null)
    /** The account waiting for its owner to confirm their name; signing in finishes with [completeSignIn]. */
    val confirmName: StateFlow<AuthOutcome.Success?> = _confirmName.asStateFlow()
    fun cancelSignIn() { if (!_busy.value) _confirmName.value = null }
    fun completeSignIn(name: String) {
        val account = _confirmName.value ?: return
        if (_busy.value || name.isBlank()) return
        _busy.value = true
        viewModelScope.launch {
            try {
                c.auth.complete(account, com.nsa.notes.data.capitalizeName(name.trim()))
                migrateCloud(account.uid, account.idToken)
                _confirmName.value = null; afterName()
                // Only ask when there is something to back up: notes already on the device, or ones just brought in.
                if (settings.value?.autoSync != true && (repo.activeNotes.first() + repo.deletedNotes.first()).isNotEmpty()) _askSync.value = true
            } finally { _busy.value = false }
        }
    }

    private fun launchAuth(onSuccess: () -> Unit, call: suspend () -> AuthOutcome) = viewModelScope.launch {
        _busy.value = true
        try {
            when (val r = runCatching { call() }.getOrElse { CrashReporter.record("sign-in", it); AuthOutcome.Error(if (isOffline(it)) "No internet connection. Please try again." else "Couldn't sign you in. Please try again.") }) {
                is AuthOutcome.Success -> { afterName = onSuccess; _confirmName.value = r }
                AuthOutcome.Cancelled -> {}
                is AuthOutcome.Error -> toast(r.message)
            }
        } finally { _busy.value = false }
    }

    private suspend fun migrateCloud(uid: String, idToken: String) {
        when (val r = c.migrator.migrateCloud(uid, idToken, showMigrating).also { hideMigrating() }) {
            is MigrationResult.Migrated -> toast("Imported ${r.notes} ${if (r.notes == 1) "note" else "notes"} from your old account")
            is MigrationResult.Failed -> toast("Couldn't restore your cloud notes right now. They are safe; please try again later.")
            MigrationResult.NothingToMigrate -> {}
        }
    }
}
