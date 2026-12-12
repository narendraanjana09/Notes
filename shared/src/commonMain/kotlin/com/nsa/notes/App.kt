package com.nsa.notes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nsa.notes.data.nowMillis
import com.nsa.notes.data.platformOpenUrl
import com.nsa.notes.ui.N
import com.nsa.notes.ui.ConfirmDialog
import com.nsa.notes.ui.NewFolderDialog
import com.nsa.notes.ui.NotesTheme
import com.nsa.notes.ui.Toast
import com.nsa.notes.ui.navBottom
import com.nsa.notes.ui.screens.*
import kotlinx.coroutines.delay

private val Tabs = Nav.Tabs
private fun depth(route: String) = when (route) { "home", "folders", "profile" -> 1; else -> 2 }
private fun tabIndex(route: String) = Tabs.indexOf(route)

@Composable
fun App() {
    val vm: AppViewModel = viewModel { AppViewModel() }
    val settings by vm.settings.collectAsState()
    val ready by vm.ready.collectAsState()
    val s = settings
    NotesTheme(s?.themeMode ?: com.nsa.notes.data.ThemeMode.System) {
        if (s == null || !ready) { Box(Modifier.fillMaxSize().let { it }) { com.nsa.notes.ui.Backdrop() }; return@NotesTheme }
        AppRoot(vm, s)
    }
}

@Composable
private fun AppRoot(vm: AppViewModel, s: com.nsa.notes.data.AppSettings) {
    val start = "intro"
    val nav = rememberNav(start)
    // Entrance micro-animations play once per screen per app session; closing and reopening the app replays them.
    val notes by vm.notes.collectAsState()
    val trash by vm.trash.collectAsState()
    val folders by vm.folders.collectAsState()
    val busy by vm.busy.collectAsState()
    var toast by remember { mutableStateOf<String?>(null) }
    var newFolder by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val saveFile = com.nsa.notes.data.rememberFileExporter()
    // Backups are encrypted: a password is chosen on export and asked for on import.
    var exportFor by remember { mutableStateOf<Long?>(null) }          // note id, 0 = every note
    var exportBusy by remember { mutableStateOf(false) }
    var importBytes by remember { mutableStateOf<ByteArray?>(null) }
    var importBusy by remember { mutableStateOf(false) }
    val pickBackup = com.nsa.notes.data.rememberFileImporter { bytes ->
        if (com.nsa.notes.crypto.BackupCrypto.isEncrypted(bytes)) importBytes = bytes else vm.importBackup(bytes)
    }
    val reminders = com.nsa.notes.data.rememberReminderController()
    val setNotif: (Boolean) -> Unit = { on ->
        if (on) reminders.enable { ok -> if (ok) vm.setNotifications(true) else { vm.setNotifications(false); vm.toast("Allow notifications in system settings to get reminders") } }
        else { reminders.disable(); vm.setNotifications(false) }
    }
    LaunchedEffect(s.notifications, s.onboardingDone) {
        if (s.onboardingDone) {
            if (s.notifications) reminders.enable { ok -> if (!ok) vm.setNotifications(false) } else reminders.disable()
        }
    }
    val doExport: () -> Unit = { exportFor = 0L }
    val doImport: () -> Unit = { pickBackup() }
    var prev by remember { mutableStateOf(nav.top) }

    LaunchedEffect(Unit) { vm.messages.collect { toast = it; delay(2400); if (toast == it) toast = null } }
    PlatformBackHandler(enabled = nav.stack.size > 1) { nav.pop() }

    val top = nav.top
    val enterHome = { vm.finishOnboarding(); nav.reset("home") }
    val afterAuth = { vm.finishOnboarding(); nav.reset("home") }

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val ad = com.nsa.notes.ui.Adaptive.of(maxWidth.value)
        androidx.compose.runtime.CompositionLocalProvider(com.nsa.notes.ui.LocalAdaptive provides ad) {
        AnimatedContent(
            targetState = top, label = "nav",
            transitionSpec = {
                val from = initialState; val to = targetState
                val ease = com.nsa.notes.ui.Out5
                val d = tween<androidx.compose.ui.unit.IntOffset>(460, easing = ease)
                when {
                    from == "intro" -> fadeIn(tween(420)) + scaleIn(tween(520, easing = ease), 1.04f) togetherWith fadeOut(tween(200))
                    from in Tabs && to in Tabs -> {
                        val dir = if (tabIndex(to) > tabIndex(from)) 1 else -1
                        (slideInHorizontally(tween(420, easing = ease)) { it / 10 * dir } + fadeIn(tween(300, 60))) togetherWith (slideOutHorizontally(tween(320, easing = ease)) { -it / 14 * dir } + fadeOut(tween(160)))
                    }
                    to.startsWith("editor/") -> (slideInVertically(tween(480, easing = ease)) { it / 14 } + fadeIn(tween(320)) + scaleIn(tween(480, easing = ease), 0.96f)) togetherWith (fadeOut(tween(240)) + scaleOut(tween(480, easing = ease), 0.97f))
                    from.startsWith("editor/") -> (fadeIn(tween(340)) + scaleIn(tween(480, easing = ease), 0.97f)) togetherWith (slideOutVertically(tween(360, easing = ease)) { it / 14 } + fadeOut(tween(260)) + scaleOut(tween(360, easing = ease), 0.96f))
                    depth(to) > depth(from) || to == "welcome" || to == "onboarding" || from == "splash" -> (slideInHorizontally(d) { it / 3 } + fadeIn(tween(340))) togetherWith (slideOutHorizontally(d) { -it / 7 } + fadeOut(tween(260)))
                    else -> (slideInHorizontally(d) { -it / 7 } + fadeIn(tween(340))) togetherWith (slideOutHorizontally(d) { it / 3 } + fadeOut(tween(260)))
                }.using(null)
            },
        ) { route ->
            val type = N.t
            val bump = route == "splash" || route == "onboarding" || route == "welcome" || route == "home" || route == "folders"
            androidx.compose.runtime.CompositionLocalProvider(com.nsa.notes.ui.LocalType provides (if (bump) com.nsa.notes.ui.NotesType(type.jakartaMid, type.poppins, type.jakartaMid) else type)) {
            val playHere = remember(route) { com.nsa.notes.ui.EntrancePlayed.claim(route.substringBefore('/')) }
            androidx.compose.runtime.CompositionLocalProvider(com.nsa.notes.ui.LocalEntrance provides playHere) {
            val fullBleed = route == "intro" || route == "splash" || route == "onboarding" || route == "welcome"
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            if (!fullBleed) com.nsa.notes.ui.Backdrop()
            androidx.compose.runtime.CompositionLocalProvider(com.nsa.notes.ui.LocalSkipBackdrop provides !fullBleed) {
            Box(if (fullBleed) Modifier.fillMaxSize() else Modifier.widthIn(max = if (route == "home" || route == "folders" || route.startsWith("folder/") || route.startsWith("list/")) ad.listWidth else ad.formWidth).fillMaxSize()) {
                when {
                    route == "intro" -> IntroScreen { if (s.onboardingDone) nav.reset("home") else nav.reset("splash") }
                    route == "splash" -> SplashScreen({ nav.push("onboarding") }, { nav.reset("welcome") })
                    route == "onboarding" -> OrganiseScreen { nav.push("welcome") }
                    route == "welcome" -> WelcomeScreen(busy, { if (!nav.pop()) nav.reset("splash") }, { vm.googleSignIn(afterAuth) }, { vm.appleSignIn(afterAuth) }, { enterHome() })
                    route == "home" -> HomeScreen(notes, folders, s, { nav.push("editor/$it") }, { f -> nav.push(if (f != null) "editor/new/$f" else "editor/new") })
                    route == "folders" -> FoldersScreen(folders, notes, trash.size, { nav.push(it) }, { newFolder = true })
                    route == "profile" -> ProfileScreen(
                        s, { nav.push("editprofile") }, { nav.push("settings") }, { nav.push("about") }, { nav.push("welcome") }, { confirmSignOut = true },
                        vm::setTheme, setNotif, vm::setAutoSync, { confirmClear = true }, { nav.push("data") },
                        { platformOpenUrl("mailto:support@notesapp.example") }, { platformOpenUrl("https://play.google.com/store/apps/details?id=com.nsa.notes") }, { vm.toast("Share link copied") },
                    )
                    route == "editprofile" -> EditProfileScreen(s, { nav.pop() }, { vm.setUserName(it); vm.toast("Profile updated"); nav.pop() }, { vm.toast("Coming soon") })
                    route == "data" -> DataTransferScreen({ nav.pop() }, doExport, doImport, { vm.exportReadable { b -> saveFile("my-notes-data-${com.nsa.notes.data.dateStamp()}.zip", b) } })
                    route == "about" -> AboutScreen({ nav.pop() }, { vm.toast("You're on the latest version") }, { vm.toast("Terms of Service") }, { vm.toast("Privacy Policy") })
                    route == "settings" -> NotesSettingsScreen(s, { nav.pop() }, vm::setViewMode, vm::setSortMode, vm::setShowPreviews, { nav.push("data") }, { vm.toast("Cache cleared") }, { confirmClear = true })
                    route.startsWith("editor/") -> {
                        val parts = route.removePrefix("editor/").split("/")
                        val id = parts[0].toLongOrNull()
                        val folder = parts.getOrNull(1)?.toLongOrNull()
                        EditorScreen(
                            id, folder, folders, { nav.pop() }, vm::loadNote, vm::saveNote,
                            vm::trashNote, vm::duplicate, vm::markShared, { vm.toast(it) }, { nid -> exportFor = nid },
                            { n, st, cb -> vm.addFolder(n, st, cb) },
                        )
                    }
                    route.startsWith("folder/") -> {
                        val fid = route.removePrefix("folder/").toLongOrNull()
                        val f = folders.firstOrNull { it.id == fid }
                        NotesListScreen(f?.name ?: "Folder", "Folder", notes.filter { it.folderId == fid && !it.locked }, folders, s, "No notes in this folder yet.", { nav.pop() }, { nav.push("editor/$it") })
                    }
                    route == "list/pinned" -> NotesListScreen("Pinned notes", "Smart list", notes.filter { it.pinned && !it.locked }, folders, s, "Pin a note to see it here.", { nav.pop() }, { nav.push("editor/$it") })
                    route == "list/shared" -> NotesListScreen("Shared notes", "Smart list", notes.filter { it.sharedAt != null }, folders, s, "Notes you share show up here.", { nav.pop() }, { nav.push("editor/$it") })
                    route == "list/locked" -> NotesListScreen("Locked notes", "Private", notes.filter { it.locked }, folders, s.copy(showPreviews = false), "Locked notes are kept private here.", { nav.pop() }, { nav.push("editor/$it") })
                    route == "list/deleted" -> TrashScreen(trash, folders, s, { nav.pop() }, vm::restoreNote, vm::deleteForever, vm::emptyTrash, { vm.purgeTrash() })
                }
            }
            }
            }
            }
            }
        }
        if (top in Tabs) PillNav(top, { nav.switchTab(it) }, Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp.coerceAtMost(ad.listWidth)))
        Toast(toast, Modifier.align(Alignment.BottomCenter).padding(bottom = (110 + 0).dp))
        com.nsa.notes.ui.PasswordDialog(
            exportFor != null, "Protect your backup", "Backups are encrypted. Choose a password; you'll need it to restore this file on any device.", "Export", confirm = true, busy = exportBusy,
            onSubmit = { pw ->
                val target = exportFor; exportBusy = true
                vm.exportBackup(target?.takeIf { it != 0L }, pw) { b ->
                    exportBusy = false; exportFor = null
                    saveFile(if (target == null || target == 0L) "notes-backup-${com.nsa.notes.data.dateStamp()}.nbk" else "note-$target-${com.nsa.notes.data.dateStamp()}.nbk", b)
                }
            },
            onDismiss = { exportFor = null; exportBusy = false },
        )
        com.nsa.notes.ui.PasswordDialog(
            importBytes != null, "Backup password", "This backup is encrypted. Enter the password you chose when you exported it.", "Restore", confirm = false, busy = importBusy,
            onSubmit = { pw -> val b = importBytes; if (b != null) { importBusy = true; vm.importBackup(b, pw) { wrong -> importBusy = false; if (!wrong) importBytes = null } } },
            onDismiss = { importBytes = null; importBusy = false },
        )
        NewFolderDialog(newFolder, { n, st -> vm.addFolder(n, st); newFolder = false }, { newFolder = false })
        ConfirmDialog(confirmSignOut, "Sign out of your account? Your notes stay on this device.", "Sign out", { confirmSignOut = false; vm.signOut { vm.toast("Signed out") } }, { confirmSignOut = false })
        ConfirmDialog(confirmClear, "Delete all your data and sign out? This can't be undone.", "Delete all", { confirmClear = false; vm.clearAllData { nav.reset("intro") } }, { confirmClear = false })
        }
    }
}

