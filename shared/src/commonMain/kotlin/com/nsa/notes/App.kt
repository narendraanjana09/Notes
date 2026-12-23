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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import com.nsa.notes.ui.safeSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.windowInsetsPadding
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
    androidx.compose.runtime.LaunchedEffect(ready) { if (ready) perfAppReady() }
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
    var toast by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var newFolder by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var confirmSignOut by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var confirmClear by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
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

    var detail by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }

    var picture by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }   // a note's picture, shown over the whole window

    LaunchedEffect(Unit) { vm.messages.collect { toast = it; delay(2400); if (toast == it) toast = null } }
    PlatformBackHandler(enabled = nav.stack.size > 1) { nav.pop() }

    val top = nav.top
    val enterHome = { vm.finishOnboarding(); nav.reset("home") }
    val afterAuth = { vm.finishOnboarding(); nav.reset("home") }

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val ad = com.nsa.notes.ui.Adaptive.of(maxWidth.value)
        val wideNav = ad.cls != com.nsa.notes.ui.WindowClass.Compact
        // iPhone Duo guidelines: bars go vertical on the side of the display (closed, or open in landscape), on the camera side;
        // they stay horizontal when the inner display is open in portrait.
        val (rawL, rawR) = com.nsa.notes.ui.rawSideInsets()
        val sideBar = com.nsa.notes.data.platformUsesSideBar && !wideNav && maxOf(rawL, rawR) >= 56.dp
        // Open in landscape, the camera strip is on one side only (a rotated iPhone reports both sides equally, and its island sits
        // where the rail would go). The rail then lives inside that strip, under the clock, instead of leaving the strip empty.
        val stripRail = com.nsa.notes.data.platformUsesSideBar && wideNav && maxOf(rawL, rawR) >= 56.dp && (rawL > rawR + 20.dp || rawR > rawL + 20.dp)
        // Turned upright or folded with a note open beside the list: it goes on on its own page.
        var wasWide by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(wideNav) }
        LaunchedEffect(wideNav) {
            if (wasWide && !wideNav && nav.top == "home") detail?.let { nav.push("editor/$it") }
            wasWide = wideNav
        }
        val barAtStart = (sideBar || stripRail) && rawL > rawR + 20.dp
        val barW = 60.dp
        // Where the navigation is the icon-only rail, the add button sits right under it, 12dp apart. Too short a window has no room there.
        val railFab = sideBar || (wideNav && maxHeight >= 340.dp)
        var homeFolder by remember { mutableStateOf<Long?>(null) }
        val noteActions = androidx.compose.runtime.remember(vm) {
            com.nsa.notes.ui.screens.NoteActions(
                pin = { vm.setPinned(it.id, !it.pinned) }, lock = { vm.setLocked(it.id, !it.locked) }, duplicate = { vm.duplicate(it.id) },
                share = { n -> platformShareText((n.title.ifBlank { "Note" }) + "\n\n" + com.nsa.notes.data.NoteBody.plain(n.body)); vm.markShared(n.id) },
                delete = { n -> vm.trashNote(n.id); if (detail == n.id.toString()) detail = null },
            )
        }
        androidx.compose.runtime.CompositionLocalProvider(com.nsa.notes.ui.LocalBottomNav provides !(sideBar || wideNav), com.nsa.notes.ui.LocalAdaptive provides ad, com.nsa.notes.ui.screens.LocalNoteActions provides noteActions) {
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
                    // Flow screens move as one strip: forward, the new page comes in from the right while the old one leaves to the left; back mirrors it.
                    forward -> (slideInHorizontally(slide) { it } togetherWith slideOutHorizontally(slide) { -it })
                    else -> (slideInHorizontally(slide) { -it } togetherWith slideOutHorizontally(slide) { it })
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
            Box(if (fullBleed) Modifier.fillMaxSize() else (if ((sideBar || stripRail) && route in Tabs) Modifier.padding(start = if (barAtStart) maxOf(rawL, barW + 20.dp) else rawL, end = if (barAtStart) rawR else maxOf(rawR, barW + 20.dp)) else (if (wideNav) Modifier.padding(start = rawL, end = rawR) else Modifier.safeSides()).padding(end = if (wideNav && route in Tabs) 76.dp else 0.dp)).widthIn(max = if (route.startsWith("editor/")) androidx.compose.ui.unit.Dp.Infinity else if (route == "home" && wideNav) 1400.dp else if (route == "home" || route == "folders" || route.startsWith("folder/") || route.startsWith("list/")) ad.listWidth else ad.formWidth).fillMaxSize()) {
                when {
                    route == "intro" -> IntroScreen { if (s.onboardingDone) nav.reset("home") else nav.reset("splash") }
                    route == "splash" -> SplashScreen({ nav.push("onboarding") }, { nav.reset("welcome") })
                    route == "onboarding" -> OrganiseScreen { nav.push("welcome") }
                    route == "welcome" -> WelcomeScreen(busy, { if (!nav.pop()) nav.reset("splash") }, { vm.googleSignIn(afterAuth) }, { vm.appleSignIn(afterAuth) }, { enterHome() }, showSkip = !s.onboardingDone)
                    route == "home" && wideNav -> {
                        // Large windows: notes list on the left, the open note on the right (list-detail).
                        val firstId = notes.firstOrNull { !it.locked }?.id
                        val sel = detail ?: firstId?.toString()
                                                Row(Modifier.fillMaxSize()) {
                            Box(Modifier.weight(0.45f).fillMaxHeight()) {
                                androidx.compose.runtime.CompositionLocalProvider(com.nsa.notes.ui.screens.LocalListPane provides true) { HomeScreen(notes, folders, s, { detail = it.toString() }, { f -> nav.push(if (f != null) "editor/new/$f" else "editor/new") }, showFab = !railFab, onFolderFilter = { homeFolder = it }) }
                            }
                            Box(Modifier.weight(0.55f).fillMaxHeight()) {
                                if (sel == null) androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { com.nsa.notes.ui.T("Select a note to read it here", 15f, androidx.compose.ui.text.font.FontWeight.SemiBold, N.c.ink2) }
                                else androidx.compose.runtime.CompositionLocalProvider(com.nsa.notes.ui.screens.LocalEditorEmbedded provides true) {
                                    // View only: the pencil opens the note on its own page to edit it. The key makes the pane follow every edit and sync.
                                    val shown = notes.firstOrNull { it.id.toString() == sel }
                                    androidx.compose.runtime.key(sel, shown?.title, shown?.body, shown?.folderId, shown?.color) {
                                        EditorScreen(
                                            sel.toLongOrNull(), null, folders, { detail = null }, vm::loadNote, vm::saveNote,
                                            { vm.trashNote(it); detail = null }, vm::duplicate, vm::markShared, { vm.toast(it) }, { nid -> vm.exportBackup(nid) { b -> saveFile("note-$nid-${com.nsa.notes.data.dateStamp()}.zip", b) } },
                                            { n, st, cb -> vm.addFolder(n, st, cb) }, notes, onEdit = { detail = sel; nav.push("editor/$sel") }, onViewImage = { names, at -> picture = names to at },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    route == "home" -> HomeScreen(notes, folders, s, { detail = it.toString(); nav.push("editor/$it") }, { f -> nav.push(if (f != null) "editor/new/$f" else "editor/new") }, showFab = !railFab, onFolderFilter = { homeFolder = it })
                    route == "folders" -> FoldersScreen(folders, notes, trash.size, { nav.push(it) }, { newFolder = true }, showFab = !railFab)
                    route == "profile" -> ProfileScreen(
                        s, { nav.push("editprofile") }, { nav.push("settings") }, { nav.push("about") }, { nav.push("welcome") }, { confirmSignOut = true },
                        vm::setTheme, setNotif, vm::setAutoSync, { confirmClear = true }, { nav.push("data") },
                        { platformOpenUrl("mailto:support@notesapp.example") }, { platformOpenUrl("https://play.google.com/store/apps/details?id=com.nsa.notes") }, { platformShareText("Check out Notes \u2014 a calm, private notes app.\nhttps://play.google.com/store/apps/details?id=com.nsa.notes") },
                    )
                    route == "editprofile" -> EditProfileScreen(s, { nav.pop() }, { vm.setUserName(it); vm.toast("Profile updated"); nav.pop() }, { vm.toast("Coming soon") })
                    route == "data" -> DataTransferScreen({ nav.pop() }, doExport, doImport, { vm.exportReadable { b -> saveFile("my-notes-data-${com.nsa.notes.data.dateStamp()}.zip", b) } })
                    route == "about" -> AboutScreen({ nav.pop() }, { vm.toast("You're on the latest version") }, { vm.toast("Terms of Service") }, { platformOpenUrl("https://narendraanjana09.github.io/Notes/privacy.html") })
                    route == "settings" -> NotesSettingsScreen(s, { nav.pop() }, vm::setViewMode, vm::setSortMode, vm::setShowPreviews, { nav.push("data") }, { vm.toast("Cache cleared") }, { confirmClear = true })
                    route.startsWith("editor/") -> {
                        val parts = route.removePrefix("editor/").split("/")
                        val id = parts[0].toLongOrNull()
                        val folder = parts.getOrNull(1)?.toLongOrNull()
                        EditorScreen(
                            id, folder, folders, { nav.pop() }, vm::loadNote, { n -> vm.saveNote(n).also { if (id == null) detail = it.toString() } },   // a new note is the one shown beside the list afterwards
                            { if (detail == it.toString()) detail = null; vm.trashNote(it) }, vm::duplicate, vm::markShared, { vm.toast(it) }, { nid -> vm.exportBackup(nid) { b -> saveFile("note-$nid-${com.nsa.notes.data.dateStamp()}.zip", b) } },
                            { n, st, cb -> vm.addFolder(n, st, cb) }, notes, onViewImage = { names, at -> picture = names to at },
                        )
                    }
                    route.startsWith("folder/") -> {
                        val fid = route.removePrefix("folder/").toLongOrNull()
                        val f = folders.firstOrNull { it.id == fid }
                        NotesListScreen(f?.name ?: "Folder", "Folder", notes.filter { it.folderId == fid && !it.locked }, folders, s, "No notes in this folder yet.", { nav.pop() }, { nav.push("editor/$it") })
                    }
                    route == "list/pinned" -> NotesListScreen("Pinned notes", "Smart list", notes.filter { it.pinned && !it.locked }, folders, s, "Pin a note to see it here.", { nav.pop() }, { nav.push("editor/$it") })
                    route == "list/shared" -> NotesListScreen("Shared notes", "Smart list", notes.filter { it.sharedAt != null && !it.locked }, folders, s, "Notes you share show up here.", { nav.pop() }, { nav.push("editor/$it") })
                    route == "list/locked" -> NotesListScreen("Locked notes", "Private", notes.filter { it.locked }, folders, s.copy(showPreviews = false), "Locked notes are kept private here.", { nav.pop() }, { nav.push("editor/$it") })
                    route == "list/deleted" -> TrashScreen(trash, folders, s, { nav.pop() }, vm::restoreNote, vm::deleteForever, vm::emptyTrash, { vm.purgeTrash() })
                }
            }
            }
            }
            }
            }
        }
        if (top in Tabs && (sideBar || stripRail)) {
            val strip = maxOf(if (barAtStart) rawL else rawR, barW + 20.dp)
            val gap = (strip - barW) / 2
            com.nsa.notes.ui.screens.RailNav(
                top, { nav.switchTab(it) },
                Modifier.align(if (stripRail) (if (barAtStart) Alignment.CenterStart else Alignment.CenterEnd) else if (barAtStart) Alignment.BottomStart else Alignment.BottomEnd)
                    .padding(start = if (barAtStart) gap else 0.dp, end = if (barAtStart) 0.dp else gap, bottom = if (stripRail) 0.dp else 28.dp + barW + 12.dp + navBottom()),   // room for the add button below, on every tab
                compact = true,
            )
        } else if (top in Tabs && wideNav) com.nsa.notes.ui.screens.RailNav(top, { nav.switchTab(it) }, Modifier.align(Alignment.CenterEnd).padding(end = rawR + 10.dp), compact = true)
        else if (top in Tabs) PillNav(top, { nav.switchTab(it) }, Modifier.align(Alignment.BottomCenter).safeSides().widthIn(max = 560.dp.coerceAtMost(ad.listWidth)))
        if (railFab && (top == "home" || top == "folders")) {
            val gap = if (sideBar || stripRail) (maxOf(if (barAtStart) rawL else rawR, barW + 20.dp) - barW) / 2 else rawR + 10.dp
            val home = top == "home"
            com.nsa.notes.ui.screens.FabButton(
                if (home) com.nsa.notes.ui.Ico.Plus else com.nsa.notes.ui.Ico.FolderPlus, if (home) "New note" else "New folder",
                { if (home) nav.push(homeFolder?.let { "editor/new/$it" } ?: "editor/new") else newFolder = true },
                // The rail is 180dp tall: centred in the window on wide screens, standing on this button on a closed foldable.
                (if (sideBar) Modifier.align(if (barAtStart) Alignment.BottomStart else Alignment.BottomEnd).padding(bottom = 28.dp + navBottom())
                else Modifier.align(if (barAtStart) Alignment.CenterStart else Alignment.CenterEnd).offset(y = 90.dp + 12.dp + barW / 2))
                    .padding(start = if (barAtStart) gap else 0.dp, end = if (barAtStart) 0.dp else gap),
                iconSize = if (home) 28 else 32, pulse = home && notes.isEmpty(), size = 60,
            )
        }
        androidx.compose.animation.AnimatedVisibility(picture != null, enter = fadeIn(tween(200)), exit = fadeOut(tween(160))) {
            picture?.let { (names, at) -> com.nsa.notes.ui.screens.ImageViewer(names, at, { picture = null }, { vm.toast(it) }) }
        }
        if (picture != null) {
            PlatformBackHandler(true) { picture = null }   // added only now, so it comes before the note's own back handling
            androidx.compose.runtime.DisposableEffect(Unit) {
                com.nsa.notes.data.platformSetSystemBarsDark(true)   // white clock and icons on the black page
                onDispose { com.nsa.notes.data.platformSetSystemBarsDark(false) }
            }
        }
        Toast(toast, Modifier.align(Alignment.BottomCenter).padding(bottom = (if (top in Tabs) 180.dp else 110.dp) + navBottom()))   // clear of the + button
        com.nsa.notes.ui.MigrationDialog(migrating)
        com.nsa.notes.ui.AutoSyncSheet(askSync && !migrating, { vm.answerSync(true) }, { vm.answerSync(false) })
        NewFolderDialog(newFolder, { n, st -> vm.addFolder(n, st); newFolder = false }, { newFolder = false })
        ConfirmDialog(confirmSignOut, "Sign out of your account? Your notes stay on this device.", "Sign out", { confirmSignOut = false; vm.signOut { vm.toast("Signed out") } }, { confirmSignOut = false })
        ConfirmDialog(confirmClear, "Delete your account? This permanently erases your notes and pictures from this device and from the cloud, and deletes your account. This can't be undone.", "Delete account", { confirmClear = false; vm.clearAllData { nav.reset("intro") } }, { confirmClear = false })
        }
    }
}

