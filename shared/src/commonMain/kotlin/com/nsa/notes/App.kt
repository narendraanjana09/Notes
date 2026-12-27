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
import androidx.compose.ui.input.pointer.pointerInput
import com.nsa.notes.data.LockMethod
import com.nsa.notes.data.platformOpenUrl
import com.nsa.notes.data.platformShareText
import com.nsa.notes.ui.N
import com.nsa.notes.ui.ConfirmDialog
import com.nsa.notes.ui.FolderDialog
import com.nsa.notes.ui.NotesTheme
import com.nsa.notes.ui.Toast
import com.nsa.notes.ui.navBottom
import com.nsa.notes.ui.screens.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private val Tabs = Nav.Tabs
private val FolderLists = listOf("list/pinned", "list/shared", "list/deleted")
private val SettingPages = listOf("reminders", "data", "cleardata", "about", "whatsnew")
private fun depth(route: String) = when (route) { "home", "folders", "profile" -> 1; else -> 2 }
private fun tabIndex(route: String) = Tabs.indexOf(route)

private val OnboardOrder = listOf("splash", "onboarding", "welcome")

@Composable
fun App() {
    // Where the system can't relaunch an app, "Clear Data" starts everything over from here instead: new state, new view model.
    var run by remember { mutableStateOf(0) }
    val store = androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current
    androidx.compose.runtime.key(run) {
        AppContent { if (!com.nsa.notes.data.platformRelaunch()) { com.nsa.notes.ui.EntrancePlayed.reset(); store?.viewModelStore?.clear(); run++ } }
    }
}

@Composable
private fun AppContent(onStartOver: () -> Unit) {
    val vm: AppViewModel = viewModel { AppViewModel() }
    val settings by vm.settings.collectAsState()
    val ready by vm.ready.collectAsState()
    val s = settings
    com.nsa.notes.data.ReminderCopy.userName = s?.userName.orEmpty()
    androidx.compose.runtime.LaunchedEffect(ready) { if (ready) perfAppReady() }
    NotesTheme(s?.themeMode ?: com.nsa.notes.data.ThemeMode.System) {
        if (s == null || !ready) { Box(Modifier.fillMaxSize().let { it }) { com.nsa.notes.ui.Backdrop() }; return@NotesTheme }
        AppRoot(vm, s, onStartOver)
    }
}

@Composable
private fun AppRoot(vm: AppViewModel, s: com.nsa.notes.data.AppSettings, onStartOver: () -> Unit) {
    val start = "intro"
    val nav = rememberNav(start)
    // Entrance micro-animations play once per screen per app session; closing and reopening the app replays them.
    val notes by vm.notes.collectAsState()
    val trash by vm.trash.collectAsState()
    val folders by vm.folders.collectAsState()
    val busy by vm.busy.collectAsState()
    val clearing by vm.clearing.collectAsState()
    val migrating by vm.migrating.collectAsState()
    val askSync by vm.askSync.collectAsState()
    val confirmName by vm.confirmName.collectAsState()
    var toast by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var newFolder by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var confirmSignOut by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var confirmClear by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val moved by MoveNotice.moved.collectAsState()
    LaunchedEffect(moved) {
        toast = when (moved) { true -> "Your notes are here"; false -> "Your notes couldn't be moved. Export them on your old phone and import them here"; null -> return@LaunchedEffect }
        delay(if (moved == true) 2400 else 5000)
        toast = null; MoveNotice.moved.value = null
    }
    val saveFile = com.nsa.notes.data.rememberFileExporter()
    val pickBackup = com.nsa.notes.data.rememberFileImporter { vm.importBackup(it) }
    val reminders = com.nsa.notes.data.rememberReminderController()
    val setNotif: (Boolean) -> Unit = { on ->
        if (on) reminders.enable(s.morningReminder, s.eveningReminder) { ok -> if (ok) vm.setNotifications(true) else { vm.setNotifications(false); vm.toast("Allow notifications in system settings to get reminders") } }
        else { reminders.disable(); vm.setNotifications(false) }
    }
    LaunchedEffect(s.notifications, s.morningReminder, s.eveningReminder, s.onboardingDone) {
        if (s.onboardingDone) {
            if (s.notifications) reminders.enable(s.morningReminder, s.eveningReminder) { ok -> if (!ok) vm.setNotifications(false) } else reminders.disable()
        }
    }
    var detail by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    /** On large screens, the page chosen beside Folders and beside Profile; empty until one is chosen. */
    var folderPane by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var settingPane by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    // A reminder switched on needs permission first; without it the switch stays off.
    val setReminders: (Boolean, Boolean) -> Unit = { m, e ->
        if (!m && !e) vm.setReminders(false, false)
        else reminders.enable(m, e) { ok -> if (ok) vm.setReminders(m, e) else vm.toast("Allow notifications in system settings to get reminders") }
    }

    // ---- locked notes ----
    val auth = com.nsa.notes.data.rememberDeviceAuth()
    val unlocked by vm.unlocked.collectAsState()
    /** The note waiting to be locked while its owner chooses how, or 0. */
    var lockNote by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0L) }
    /** What happens after the setup or unlock pages: "note", "list", "change", "export" or "readable". */
    var lockNext by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val leaveLockPages = { while (nav.top.startsWith("lock/") && nav.stack.size > 1) nav.pop() }
    val runExport: (String) -> Unit = { kind ->
        if (kind == "export") vm.exportBackup { b -> saveFile("notes-backup-${com.nsa.notes.data.dateStamp()}.zip", b) }
        else vm.exportReadable { b -> saveFile("my-notes-data-${com.nsa.notes.data.dateStamp()}.zip", b) }
    }
    val afterUnlock: () -> Unit = {
        leaveLockPages()
        when (lockNext) {
            "list" -> { vm.setUnlocked(true); nav.push("list/locked") }
            "change" -> nav.push(if (s.lockMethod == LockMethod.Password) "lock/password" else "lock/setup")
            "export", "readable" -> runExport(lockNext)
        }
    }
    /** The "Confirm it's you" card, while it is up. */
    var authAsk by remember { mutableStateOf<com.nsa.notes.ui.AuthRequest?>(null) }
    val askPhone: (() -> Unit) -> Unit = { then ->
        if (!auth.hasScreenLock()) vm.toast(if (s.lockMethod == LockMethod.Phone) "Turn your phone's screen lock back on to open locked notes" else "Set up a screen lock on your phone first, or create a password")
        else authAsk = com.nsa.notes.ui.AuthRequest(false, then)
    }
    val askBiometrics: (() -> Unit) -> Unit = { then -> authAsk = com.nsa.notes.ui.AuthRequest(true, then) }
    /** Confirms who is holding the phone, then goes on with [next]. */
    val confirmThen: (String) -> Unit = { next ->
        lockNext = next
        when (s.lockMethod) {
            LockMethod.None -> afterUnlock()
            LockMethod.Phone -> askPhone(afterUnlock)
            LockMethod.Password -> nav.push("lock/unlock")
        }
    }
    val openLocked: () -> Unit = {
        // Notes locked before there was a lock (or on another device) need one chosen first.
        if (s.lockMethod == LockMethod.None && notes.any { it.locked }) { lockNote = 0; lockNext = "list"; nav.push("lock/setup") } else confirmThen("list")
    }
    val lockSetupDone: () -> Unit = {
        leaveLockPages()
        when (lockNext) {
            "note" -> {
                val id = lockNote; lockNote = 0
                if (detail == id.toString()) detail = null
                if (nav.top.startsWith("editor/")) nav.pop()
                vm.lockQuietly(id); nav.push("lock/done")
            }
            "list" -> { vm.setUnlocked(true); nav.push("list/locked") }
            else -> vm.toast("Your lock was updated")
        }
    }
    val setLock: (Long, Boolean) -> Unit = { id, lock ->
        if (lock && s.lockMethod == LockMethod.None) { lockNote = id; lockNext = "note"; nav.push("lock/setup") }
        else {
            if (lock) { if (detail == id.toString()) detail = null; if (nav.top.startsWith("editor/")) nav.pop() }
            vm.setLocked(id, lock)
        }
    }
    val doExport: () -> Unit = { if (notes.any { it.locked }) confirmThen("export") else runExport("export") }
    val doImport: () -> Unit = { pickBackup() }
    var prev by remember { mutableStateOf(nav.top) }


    var picture by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }   // a note's picture, shown over the whole window

    LaunchedEffect(Unit) { vm.messages.collect { toast = it; delay(2400); if (toast == it) toast = null } }
    PlatformBackHandler(enabled = nav.stack.size > 1) { nav.pop() }

    val top = nav.top
    // Every page is as it was left (scroll position, search, what is typed) when coming back to it from a page above it. The three tabs
    // keep theirs for as long as the app runs, the others until they are closed.
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val keptPages = remember { HashSet<String>() }
    LaunchedEffect(nav.stack.toList()) {
        (keptPages - nav.stack.toSet() - Tabs).forEach { pages.removeState(it); keptPages.remove(it) }
        keptPages.addAll(nav.stack)
    }
    val openTerms = { platformOpenUrl("https://narendraanjana09.github.io/Notes/terms.html") }
    val openPrivacy = { platformOpenUrl("https://narendraanjana09.github.io/Notes/privacy.html") }
    /** Whether Home is being opened for the first time, from the welcome page, and not by going back to it after signing in from the profile. */
    var firstEntry by remember { mutableStateOf(false) }
    val enterHome = { firstEntry = nav.stack.none { it in Tabs }; vm.finishOnboarding(); nav.reset("home") }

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
            if (wasWide && !wideNav) when (nav.top) {
                "home" -> detail?.let { nav.push("editor/$it") }
                "folders" -> if (folderPane.isNotEmpty()) { nav.push(folderPane); folderPane = "" }
                "profile" -> if (settingPane.isNotEmpty()) { if (settingPane == "whatsnew") nav.push("about"); nav.push(settingPane); settingPane = "" }
            }
            // The other way round, an open page moves beside its list. A half-edited profile stays where it is.
            if (!wasWide && wideNav) {
                val open = nav.top; val under = nav.stack.dropLast(1).lastOrNull { it != "about" }
                if (under == "folders" && (open.startsWith("folder/") || open in FolderLists)) { folderPane = open; nav.pop() }
                else if (under == "profile" && open in SettingPages) { settingPane = open; while (nav.top != "profile") nav.pop() }
            }
            wasWide = wideNav
        }
        val barAtStart = (sideBar || stripRail) && rawL > rawR + 20.dp
        val barW = 60.dp
        // Where the navigation is the icon-only rail, the add button sits right under it, 12dp apart. Too short a window has no room there.
        val railFab = sideBar || (wideNav && maxHeight >= 340.dp)
        var homeFolder by remember { mutableStateOf<Long?>(null) }
        val noteActions = androidx.compose.runtime.remember(vm) {
            com.nsa.notes.ui.screens.NoteActions(
                pin = { vm.setPinned(it.id, !it.pinned) }, lock = { setLock(it.id, !it.locked) }, duplicate = { vm.duplicate(it.id) },
                share = { n ->
                    if (n.title.isBlank() && n.body.isBlank()) vm.toast("Write something first")
                    else { platformShareText((n.title.ifBlank { "Note" }) + "\n\n" + com.nsa.notes.data.NoteBody.plain(n.body)); vm.markShared(n.id) }
                },
                delete = { n -> vm.trashNote(n.id); if (detail == n.id.toString()) detail = null },
            )
        }
        androidx.compose.runtime.CompositionLocalProvider(com.nsa.notes.ui.LocalBottomNav provides !(sideBar || wideNav), com.nsa.notes.ui.LocalAdaptive provides ad, com.nsa.notes.ui.screens.LocalNoteActions provides noteActions) {
        /** The pages under Folders and Profile: full pages on phones, beside their list on large screens. */
        val subPage: @Composable (String, () -> Unit, (String) -> Unit) -> Unit = { route, back, open ->
            when {
                route == "editprofile" -> EditProfileScreen(s, { back() }, { name, photo -> vm.setUserName(name); vm.setUserPhoto(photo); vm.toast("Profile updated"); back() })
                route == "reminders" -> com.nsa.notes.ui.screens.RemindersScreen(s, { back() }, setReminders, { reminders.test { ok -> vm.toast(if (ok) "Notification Sent" else "Allow notifications in system settings to get reminders") } })
                route == "whatsnew" -> com.nsa.notes.ui.screens.WhatsNewScreen(com.nsa.notes.data.platformAppVersion) { back() }
                route == "data" -> DataTransferScreen({ back() }, doExport, doImport, { if (notes.any { it.locked }) confirmThen("readable") else runExport("readable") })
                route == "cleardata" -> com.nsa.notes.ui.screens.ClearDataScreen(s.signedIn, { back() }, { confirmClear = true })
                route == "about" -> AboutScreen({ back() }, { open("whatsnew") }, openTerms, openPrivacy)
                route.startsWith("folder/") -> {
                    val fid = route.removePrefix("folder/").toLongOrNull()
                    if (fid == null) NotesListScreen(com.nsa.notes.data.ALL_NOTES, notes.filter { !it.locked }, folders, s, "No notes yet.", { back() }, { nav.push("editor/$it") })
                    else {
                        val seen = remember { arrayOfNulls<com.nsa.notes.data.FolderEntity>(1) }   // the title stays while the page of a deleted folder slides away
                        folders.firstOrNull { it.id == fid }?.let { seen[0] = it }
                        com.nsa.notes.ui.screens.FolderScreen(
                            seen[0], folders, notes.filter { it.folderId == fid }, s, { back() }, { nav.push("editor/$it") },
                            { n, st -> vm.editFolder(fid, n, st) }, { back(); vm.deleteFolder(fid) },
                        )
                    }
                }
                route == "list/pinned" -> NotesListScreen("Pinned notes", notes.filter { it.pinned && !it.locked }, folders, s, "Pin a note to see it here.", { back() }, { nav.push("editor/$it") })
                route == "list/shared" -> NotesListScreen("Shared notes", notes.filter { it.sharedAt != null && !it.locked }, folders, s, "Notes you share show up here.", { back() }, { nav.push("editor/$it") })
                route == "list/deleted" -> TrashScreen(trash, folders, s, { back() }, vm::recoverNotes, vm::deleteForever, vm::emptyTrash, { vm.purgeTrash() })
            }
        }
        /** [list] on the left and the page [route] on the right, as on Home. */
        val twoPanes: @Composable (@Composable () -> Unit, String, Boolean, () -> Unit, (String) -> Unit) -> Unit = { list, route, root, back, open ->
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(0.45f).fillMaxHeight()) {
                    androidx.compose.runtime.CompositionLocalProvider(com.nsa.notes.ui.screens.LocalListPane provides true) { list() }
                }
                Box(Modifier.weight(0.55f).fillMaxHeight()) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.nsa.notes.ui.LocalPane provides true, com.nsa.notes.ui.LocalPaneRoot provides root, com.nsa.notes.ui.LocalEntrance provides false,
                        com.nsa.notes.ui.LocalAdaptive provides com.nsa.notes.ui.Adaptive.of(390f),   // a phone-sized page
                    ) { androidx.compose.runtime.key(route) { subPage(route, back, open) } }
                }
            }
        }
        AnimatedContent(
            targetState = top, label = "nav", modifier = Modifier.fillMaxSize().background(N.c.bg),
            transitionSpec = {
                val from = initialState; val to = targetState
                val ease = com.nsa.notes.ui.Out5
                val slide = tween<androidx.compose.ui.unit.IntOffset>(420, easing = ease)
                val forward = depth(to) > depth(from) || nav.stack.getOrNull(nav.stack.lastIndex - 1) == from || (from.startsWith("lock/") && (to == "lock/done" || to == "list/locked")) || to == "welcome" || to == "onboarding" || from == "splash" || (from == "welcome" && to == "home" && firstEntry)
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
        ) { route -> pages.SaveableStateProvider(route) {
            val type = N.t
            val bump = route == "splash" || route == "onboarding" || route == "welcome" || route == "home" || route == "folders"
            androidx.compose.runtime.CompositionLocalProvider(com.nsa.notes.ui.LocalType provides (if (bump) com.nsa.notes.ui.NotesType(type.jakartaMid, type.poppins, type.jakartaMid) else type)) {
            val playHere = remember(route) { com.nsa.notes.ui.EntrancePlayed.claim(route.substringBefore('/')) }
            androidx.compose.runtime.CompositionLocalProvider(com.nsa.notes.ui.LocalEntrance provides playHere) {
            val fullBleed = route == "intro" || route == "splash" || route == "onboarding" || route == "welcome"
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            if (!fullBleed) com.nsa.notes.ui.Backdrop()
            androidx.compose.runtime.CompositionLocalProvider(com.nsa.notes.ui.LocalSkipBackdrop provides !fullBleed) {
            Box(if (fullBleed) Modifier.fillMaxSize() else (if ((sideBar || stripRail) && route in Tabs) Modifier.padding(start = if (barAtStart) maxOf(rawL, barW + 20.dp) else rawL, end = if (barAtStart) rawR else maxOf(rawR, barW + 20.dp)) else (if (wideNav) Modifier.padding(start = rawL, end = rawR) else Modifier.safeSides()).padding(end = if (wideNav && route in Tabs) 76.dp else 0.dp)).widthIn(max = if (route.startsWith("editor/")) androidx.compose.ui.unit.Dp.Infinity else if (route in Tabs && wideNav) 1400.dp else if (route == "home" || route == "folders" || route.startsWith("folder/") || route.startsWith("list/")) ad.listWidth else ad.formWidth).fillMaxSize()) {
                val home = if (route == "home") com.nsa.notes.ui.screens.rememberHomeState() else null
                when {
                    route == "intro" -> IntroScreen { if (s.onboardingDone) nav.reset("home") else nav.reset("splash") }
                    route == "splash" -> SplashScreen({ nav.push("onboarding") }, { nav.reset("welcome") })
                    route == "onboarding" -> OrganiseScreen { nav.push("welcome") }
                    route == "welcome" -> WelcomeScreen(busy, { if (!nav.pop()) nav.reset("splash") }, { vm.googleSignIn(enterHome) }, { vm.appleSignIn(enterHome) }, { enterHome() }, openTerms, openPrivacy, showSkip = !s.onboardingDone)
                    route == "home" && wideNav -> {
                        // Large windows: notes list on the left, the open note on the right (list-detail).
                        val firstId = notes.firstOrNull { !it.locked }?.id
                        val sel = detail?.takeIf { d -> notes.none { it.locked && it.id.toString() == d } } ?: firstId?.toString()
                                                Row(Modifier.fillMaxSize()) {
                            Box(Modifier.weight(0.45f).fillMaxHeight()) {
                                androidx.compose.runtime.CompositionLocalProvider(com.nsa.notes.ui.screens.LocalListPane provides true) { HomeScreen(notes, folders, s, { detail = it.toString() }, { f -> nav.push(if (f != null) "editor/new/$f" else "editor/new") }, showFab = !railFab, onFolderFilter = { homeFolder = it }, state = home!!) }
                            }
                            Box(Modifier.weight(0.55f).fillMaxHeight()) {
                                if (sel == null) androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { com.nsa.notes.ui.T("Select a note to read it here", 15f, androidx.compose.ui.text.font.FontWeight.SemiBold, N.c.ink2) }
                                else androidx.compose.runtime.CompositionLocalProvider(com.nsa.notes.ui.screens.LocalEditorEmbedded provides true, com.nsa.notes.ui.LocalPane provides true, com.nsa.notes.ui.LocalEntrance provides false) {
                                    // View only: the pencil opens the note on its own page to edit it. The key makes the pane follow every edit and sync.
                                    val shown = notes.firstOrNull { it.id.toString() == sel }
                                    androidx.compose.runtime.key(sel, shown?.title, shown?.body, shown?.folderId, shown?.color) {
                                        EditorScreen(
                                            sel.toLongOrNull(), null, folders, { detail = null }, vm::loadNote, vm::saveNote,
                                            { vm.trashNote(it); detail = null }, vm::duplicate, vm::markShared, { vm.toast(it) }, { nid -> vm.exportBackup(nid) { b -> saveFile("note-$nid-${com.nsa.notes.data.dateStamp()}.zip", b) } },
                                            { n, st, cb -> vm.addFolder(n, st, cb) }, notes, onEdit = { detail = sel; nav.push("editor/$sel") }, onViewImage = { names, at -> picture = names to at }, onLock = setLock,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    route == "home" -> HomeScreen(notes, folders, s, { detail = it.toString(); nav.push("editor/$it") }, { f -> nav.push(if (f != null) "editor/new/$f" else "editor/new") }, showFab = !railFab, onFolderFilter = { homeFolder = it }, state = home!!)
                    route == "folders" && wideNav -> {
                        val gone = folderPane.startsWith("folder/") && folderPane != "folder/all" && folders.none { "folder/${it.id}" == folderPane }
                        twoPanes(
                            { FoldersScreen(folders, notes, trash.size, { folderPane = it }, { newFolder = true }, vm::arrangeFolders, showFab = !railFab) },
                            if (folderPane.isEmpty() || gone) "folder/all" else folderPane, true, { folderPane = "" }, {},
                        )
                    }
                    route == "folders" -> FoldersScreen(folders, notes, trash.size, { nav.push(it) }, { newFolder = true }, vm::arrangeFolders, showFab = !railFab)
                    route == "profile" && wideNav -> {
                        val shown = settingPane.takeIf { it.isNotEmpty() && (it != "editprofile" || s.signedIn) } ?: if (s.signedIn) "editprofile" else "reminders"
                        PlatformBackHandler(shown == "whatsnew") { settingPane = "about" }
                        twoPanes(
                            { ProfileScreen(
                                s, { settingPane = "editprofile" }, vm::setViewMode, { settingPane = "about" }, { nav.push("welcome") }, { confirmSignOut = true },
                                vm::setTheme, setNotif, vm::setAutoSync, { settingPane = "cleardata" }, { settingPane = "data" },
                                { settingPane = "reminders" }, openLocked,
                                // New users have no lock to change. Once one is set up this stays, whether or not any note is locked.
                                if (s.lockMethod != LockMethod.None) ({ lockNote = 0; confirmThen("change") }) else null,
                                { with(com.nsa.notes.data.SUPPORT_EMAIL) { com.nsa.notes.data.platformEmail(this) { vm.toast("Email us at $this") } } }, { com.nsa.notes.data.platformRateApp(vm::toast) }, { platformShareText("Check out Notes \u2014 a calm, private notes app.\nhttps://play.google.com/store/apps/details?id=com.nsa.notes") },
                                open = shown,
                            ) },
                            shown, shown != "whatsnew", { if (shown == "whatsnew") settingPane = "about" }, { settingPane = it },
                        )
                    }
                    route == "profile" -> ProfileScreen(
                        s, { nav.push("editprofile") }, vm::setViewMode, { nav.push("about") }, { nav.push("welcome") }, { confirmSignOut = true },
                        vm::setTheme, setNotif, vm::setAutoSync, { nav.push("cleardata") }, { nav.push("data") },
                        { nav.push("reminders") }, openLocked,
                        // New users have no lock to change. Once one is set up this stays, whether or not any note is locked.
                        if (s.lockMethod != LockMethod.None) ({ lockNote = 0; confirmThen("change") }) else null,
                        { with(com.nsa.notes.data.SUPPORT_EMAIL) { com.nsa.notes.data.platformEmail(this) { vm.toast("Email us at $this") } } }, { com.nsa.notes.data.platformRateApp(vm::toast) }, { platformShareText("Check out Notes \u2014 a calm, private notes app.\nhttps://play.google.com/store/apps/details?id=com.nsa.notes") },
                    )
                    route == "lock/setup" -> com.nsa.notes.ui.screens.LockSetupScreen(lockNext == "note", { nav.pop() }, { askPhone { vm.usePhoneLock(lockSetupDone) } }, { nav.push("lock/password") })
                    route == "lock/password" -> com.nsa.notes.ui.screens.SetPasswordScreen(
                        lockNext == "change" && s.lockMethod == LockMethod.Password, { nav.pop() },
                        { pw, hint -> vm.usePassword(pw, hint, lockSetupDone) }, { askPhone { vm.usePhoneLock(lockSetupDone) } },
                    )
                    route == "lock/unlock" -> com.nsa.notes.ui.screens.UnlockScreen(
                        true, s.lockHint, when (lockNext) { "change" -> "Enter your current password first."; "list" -> "Enter your password to view your locked notes."; else -> "Your locked notes are part of this copy. Enter your password to go on." },
                        remember { if (lockNext != "change" && auth.hasBiometrics()) auth.kind() else null }, { nav.pop() }, { pw, r -> vm.checkPassword(pw, r) }, { askBiometrics(afterUnlock) }, {}, afterUnlock,
                    )
                    route == "lock/done" -> com.nsa.notes.ui.screens.NoteLockedScreen({ nav.pop() }, { nav.pop(); openLocked() })
                    route.startsWith("editor/") -> {
                        val parts = route.removePrefix("editor/").split("/")
                        val id = parts[0].toLongOrNull()
                        val folder = parts.getOrNull(1)?.toLongOrNull()
                        EditorScreen(
                            id, folder, folders, { nav.pop() }, vm::loadNote, { n -> vm.saveNote(n).also { if (id == null) detail = it.toString() } },   // a new note is the one shown beside the list afterwards
                            { if (detail == it.toString()) detail = null; vm.trashNote(it) }, vm::duplicate, vm::markShared, { vm.toast(it) }, { nid -> vm.exportBackup(nid) { b -> saveFile("note-$nid-${com.nsa.notes.data.dateStamp()}.zip", b) } },
                            { n, st, cb -> vm.addFolder(n, st, cb) }, notes, onViewImage = { names, at -> picture = names to at }, onLock = setLock,
                            onEmptied = { if (detail == it.toString()) detail = null; vm.dropEmptyNote(it) },
                        )
                    }
                    route == "list/locked" -> com.nsa.notes.ui.screens.LockedNotesScreen(notes.filter { it.locked }, folders, { nav.pop() }, { nav.push("editor/$it") })
                    else -> subPage(route, { nav.pop() }, { nav.push(it) })
                }
            }
            }
            }
            }
            }
        } }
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
        // ---- locked notes: closed again as soon as they are left, and covered until their owner is back ----
        val inLocked = nav.stack.any { r -> r == "list/locked" || (r.startsWith("editor/") && notes.any { it.locked && r == "editor/${it.id}" }) }
        LaunchedEffect(inLocked) { if (!inLocked) vm.setUnlocked(false) }
        val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        var inactive by remember { mutableStateOf(false) }
        androidx.compose.runtime.DisposableEffect(owner) {
            val o = androidx.lifecycle.LifecycleEventObserver { _, e ->
                when (e) {
                    androidx.lifecycle.Lifecycle.Event.ON_STOP -> if (!com.nsa.notes.data.LockSession.takeTrip()) vm.setUnlocked(false)
                    androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> inactive = true
                    androidx.lifecycle.Lifecycle.Event.ON_RESUME -> inactive = false
                    else -> {}
                }
            }
            owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
        }
        androidx.compose.runtime.DisposableEffect(inLocked) {
            com.nsa.notes.data.platformHideInRecents(inLocked); onDispose { com.nsa.notes.data.platformHideInRecents(false) }
        }
        if (inLocked && !unlocked) {
            val leave: () -> Unit = {
                picture = null
                val at = nav.stack.indexOfFirst { r -> r == "list/locked" || r.startsWith("editor/") }
                while (nav.stack.size > maxOf(at, 1)) nav.pop()
            }
            val focus = androidx.compose.ui.platform.LocalFocusManager.current
            LaunchedEffect(Unit) { focus.clearFocus() }
            PlatformBackHandler(true) { leave() }
            // Asks once by itself when the app is back in front; after a cancel there is the button.
            LaunchedEffect(Unit) { if (s.lockMethod == LockMethod.Phone) { androidx.compose.runtime.snapshotFlow { inactive }.first { !it }; delay(250); if (auth.hasScreenLock() && authAsk == null) askPhone { vm.setUnlocked(true) } } }
            Box(Modifier.fillMaxSize().background(N.c.bg).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }.safeSides()) {
                com.nsa.notes.ui.screens.UnlockScreen(
                    s.lockMethod == LockMethod.Password, s.lockHint, "Enter your password to view your locked notes.", remember { if (auth.hasBiometrics()) auth.kind() else null }, leave,
                    { pw, r -> vm.checkPassword(pw, r) }, { askBiometrics { vm.setUnlocked(true) } }, { askPhone { vm.setUnlocked(true) } }, { vm.setUnlocked(true) },
                )
            }
        } else if (inLocked && inactive && !com.nsa.notes.data.platformIsAndroid) Box(Modifier.fillMaxSize().background(N.c.bg)) { com.nsa.notes.ui.Backdrop() }   // what the app switcher shows
        com.nsa.notes.ui.AuthPrompt(authAsk, auth) { authAsk = null }
        Toast(toast, Modifier.align(Alignment.BottomCenter).padding(bottom = (if (top in Tabs) 180.dp else 110.dp) + navBottom()))   // clear of the + button
        com.nsa.notes.ui.ConfirmNameSheet(confirmName, busy, vm::completeSignIn, vm::cancelSignIn)
        com.nsa.notes.ui.MigrationDialog(migrating)
        com.nsa.notes.ui.AutoSyncSheet(askSync && !migrating, { vm.answerSync(true) }, { vm.answerSync(false) })
        FolderDialog(newFolder, folders, { n, st -> vm.addFolder(n, st); newFolder = false }, { newFolder = false })
        ConfirmDialog(confirmSignOut, "Sign out of your account? Your notes stay on this device.", "Sign out", { confirmSignOut = false; vm.signOut { vm.toast("Signed out") } }, { confirmSignOut = false })
        ConfirmDialog(
            confirmClear, if (s.signedIn) "Clear all data? Your notes, pictures and settings will be erased from this device and the cloud, and your account will be deleted. This can't be undone." else "Clear all data? Your notes, pictures and settings will be erased from this device. This can't be undone.",
            "Clear Data", { confirmClear = false; vm.clearAllData { reminders.disable(); onStartOver() } }, { confirmClear = false },
        )
        com.nsa.notes.ui.screens.ClearingScreen(clearing)
        }
    }
}

