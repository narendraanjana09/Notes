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
import com.nsa.notes.data.platformShareText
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

private val OnboardOrder = listOf("splash", "onboarding", "welcome")

@Composable
fun App() {
    val vm: AppViewModel = viewModel { AppViewModel() }
    val settings by vm.settings.collectAsState()
    val ready by vm.ready.collectAsState()
    val s = settings
    com.nsa.notes.data.ReminderCopy.userName = s?.userName.orEmpty()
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
    val migrating by vm.migrating.collectAsState()
    val askSync by vm.askSync.collectAsState()
    var toast by remember { mutableStateOf<String?>(null) }
    var newFolder by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val saveFile = com.nsa.notes.data.rememberFileExporter()
    val pickBackup = com.nsa.notes.data.rememberFileImporter { vm.importBackup(it) }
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
    val doExport: () -> Unit = { vm.exportBackup { b -> saveFile("notes-backup-${com.nsa.notes.data.dateStamp()}.zip", b) } }
    val doImport: () -> Unit = { pickBackup() }
    var prev by remember { mutableStateOf(nav.top) }

    LaunchedEffect(Unit) { vm.messages.collect { toast = it; delay(2400); if (toast == it) toast = null } }
    PlatformBackHandler(enabled = nav.stack.size > 1) { nav.pop() }

    val top = nav.top
    val enterHome = { vm.finishOnboarding(); nav.reset("home") }
    val afterAuth = { vm.finishOnboarding(); nav.reset("home") }

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val ad = com.nsa.notes.ui.Adaptive.of(maxWidth.value)
        val noteActions = androidx.compose.runtime.remember(vm) {
            com.nsa.notes.ui.screens.NoteActions(
                pin = { vm.setPinned(it.id, !it.pinned) }, lock = { vm.setLocked(it.id, !it.locked) }, duplicate = { vm.duplicate(it.id) },
                share = { n -> platformShareText((n.title.ifBlank { "Note" }) + "\n\n" + com.nsa.notes.data.NoteBody.plain(n.body)); vm.markShared(n.id) },
                delete = { vm.trashNote(it.id) },
            )
        }
        androidx.compose.runtime.CompositionLocalProvider(com.nsa.notes.ui.LocalAdaptive provides ad, com.nsa.notes.ui.screens.LocalNoteActions provides noteActions) {
        AnimatedContent(
            targetState = top, label = "nav", modifier = Modifier.fillMaxSize().background(N.c.bg),
            transitionSpec = {
                val from = initialState; val to = targetState
                val ease = com.nsa.notes.ui.Out5
                val slide = tween<androidx.compose.ui.unit.IntOffset>(420, easing = ease)
                val forward = depth(to) > depth(from) || to == "welcome" || to == "onboarding" || from == "splash"
                when {
                    from == "intro" -> (fadeIn(tween(420)) + scaleIn(tween(520, easing = ease), 1.04f) togetherWith fadeOut(tween(200))).apply { targetContentZIndex = 1f }
                    // Onboarding pages: new page fades + slides in from the right, old one fades + slides out to the left; going back mirrors it.
                    from in OnboardOrder && to in OnboardOrder -> {
                        val dir = if (OnboardOrder.indexOf(to) > OnboardOrder.indexOf(from)) 1 else -1
                        val t = tween<androidx.compose.ui.unit.IntOffset>(480, easing = ease)
                        (slideInHorizontally(t) { it / 3 * dir } + fadeIn(tween(420, easing = ease))) togetherWith (slideOutHorizontally(t) { -it / 3 * dir } + fadeOut(tween(300, easing = ease)))
                    }
                    // Tabs: the old page fades out quickly, the new one fades in with a short slide, so the two never blend into each other.
                    from in Tabs && to in Tabs -> {
                        val dir = if (tabIndex(to) > tabIndex(from)) 1 else -1
                        (slideInHorizontally(tween(380, easing = ease)) { it / 12 * dir } + fadeIn(tween(240, 50))) togetherWith (slideOutHorizontally(tween(260, easing = ease)) { -it / 16 * dir } + fadeOut(tween(90)))
                    }
                    // Editor rises over the list; closing sinks it back down and reveals the list that is already underneath.
                    to.startsWith("editor/") -> (slideInVertically(tween(440, easing = ease)) { it / 10 } + fadeIn(tween(260))) togetherWith (fadeOut(tween(240, 120)) + scaleOut(tween(440, easing = ease), 0.97f))
                    from.startsWith("editor/") -> (fadeIn(tween(1)) + scaleIn(tween(380, easing = ease), 0.97f)) togetherWith (slideOutVertically(tween(340, easing = ease)) { it / 10 } + fadeOut(tween(260)))
                    // Forward: new page slides in from the right over a page that drifts left; back: the page on top slides away to the right.
                    forward -> (slideInHorizontally(slide) { it } togetherWith (slideOutHorizontally(slide) { -it / 4 } + fadeOut(tween(300, 60)))).apply { targetContentZIndex = 1f }
                    else -> ((slideInHorizontally(slide) { -it / 4 } + fadeIn(tween(1))) togetherWith slideOutHorizontally(slide) { it }).apply { targetContentZIndex = -1f }
                }.using(null).also { if (to.startsWith("editor/")) it.targetContentZIndex = 1f else if (from.startsWith("editor/")) it.targetContentZIndex = -1f }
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
                    route == "welcome" -> WelcomeScreen(busy, { if (!nav.pop()) nav.reset("splash") }, { vm.googleSignIn(afterAuth) }, { vm.appleSignIn(afterAuth) }, { enterHome() }, showSkip = !s.onboardingDone)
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
                            vm::trashNote, vm::duplicate, vm::markShared, { vm.toast(it) }, { nid -> vm.exportBackup(nid) { b -> saveFile("note-$nid-${com.nsa.notes.data.dateStamp()}.zip", b) } },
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
        com.nsa.notes.ui.MigrationDialog(migrating)
        com.nsa.notes.ui.AutoSyncSheet(askSync && !migrating, { vm.answerSync(true) }, { vm.answerSync(false) })
        NewFolderDialog(newFolder, { n, st -> vm.addFolder(n, st); newFolder = false }, { newFolder = false })
        ConfirmDialog(confirmSignOut, "Sign out of your account? Your notes stay on this device.", "Sign out", { confirmSignOut = false; vm.signOut { vm.toast("Signed out") } }, { confirmSignOut = false })
        ConfirmDialog(confirmClear, "Delete all your data and sign out? This can't be undone.", "Delete all", { confirmClear = false; vm.clearAllData { nav.reset("intro") } }, { confirmClear = false })
        }
    }
}

