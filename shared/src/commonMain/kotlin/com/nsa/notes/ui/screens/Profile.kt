package com.nsa.notes.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nsa.notes.data.AppSettings
import com.nsa.notes.data.ThemeMode
import com.nsa.notes.data.ViewMode
import com.nsa.notes.ui.Backdrop
import com.nsa.notes.ui.Display
import com.nsa.notes.ui.Divider
import com.nsa.notes.ui.Ico
import com.nsa.notes.ui.LabeledField
import com.nsa.notes.ui.N
import com.nsa.notes.ui.PrimaryButton
import com.nsa.notes.ui.SpringyOut
import com.nsa.notes.ui.SvgIcon
import com.nsa.notes.ui.PageTitle
import com.nsa.notes.ui.T
import com.nsa.notes.ui.fadeUp
import com.nsa.notes.ui.enterIn
import com.nsa.notes.ui.navBottom
import com.nsa.notes.ui.pop
import com.nsa.notes.ui.hidesKeyboard
import com.nsa.notes.ui.pressable
import com.nsa.notes.ui.safeTop
import com.nsa.notes.ui.SvgImage

// ---------- building blocks ----------

@Composable
private fun SectionTitle(text: String) = T(text, 15f, FontWeight.Medium, N.c.ink2, Modifier.padding(start = 4.dp, bottom = 8.dp))

@Composable
private fun Card(delay: Int, content: @Composable () -> Unit) {
    val c = N.c
    Column(
        Modifier.fadeUp(delay).fillMaxWidth().shadow(3.dp, RoundedCornerShape(24.dp), ambientColor = c.shadow.copy(alpha = .06f), spotColor = c.shadow.copy(alpha = .06f))
            .background(c.surface, RoundedCornerShape(24.dp)),
    ) { content() }
}

@Composable
private fun IconBubble(icon: String, tint: Color = N.c.ink, filled: Boolean = false, bg: Color = N.c.cream) =
    Box(Modifier.size(40.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) { SvgIcon(icon, size = 22.dp, tint = tint, strokeWidth = 1.8f, filled = filled) }

/** One list row: bubble, label, optional subtitle/value and a trailing chevron or custom content. */
@Composable
fun SettingRow(
    icon: String, label: String, onClick: (() -> Unit)? = null, subtitle: String? = null, value: String? = null,
    chevron: Boolean = true, height: Dp = 56.dp, trailing: (@Composable () -> Unit)? = null,
    selected: Boolean = false,   // its page is open beside the list
) {
    val c = N.c
    Row(
        Modifier.fillMaxWidth().heightIn(min = height).background(if (selected) c.peach.copy(alpha = .55f) else c.peach.copy(alpha = 0f)).let { if (onClick != null) it.pressable(scaleDown = 0.985f, onClick = onClick) else it }.padding(start = 14.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconBubble(icon)
        Column(Modifier.weight(1f).padding(vertical = 9.dp)) {
            T(label, 16f, FontWeight.Normal, c.ink, maxLines = 2)
            if (subtitle != null) T(subtitle, 12f, FontWeight.Normal, c.ink2, Modifier.padding(top = 2.dp))
        }
        if (value != null) T(value, 14f, FontWeight.Normal, c.ink2, Modifier.padding(end = 2.dp))
        trailing?.invoke() ?: if (chevron) SvgIcon(Ico.ChevronRight, size = 18.dp, tint = c.ink, strokeWidth = 2.2f) else Unit
    }
}

@Composable
private fun RowDivider() = Divider(Modifier.padding(start = 68.dp, end = 18.dp))

@Composable
fun Switch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = N.c
    val bg by animateColorAsState(if (checked) c.accent else if (c.dark) Color(0xFF4A372B) else Color(0xFFE3D3C6), tween(220), label = "swbg")
    val x by animateDpAsState(if (checked) 25.dp else 3.dp, androidx.compose.animation.core.spring(0.6f, 600f), label = "swx")
    Box(Modifier.size(52.dp, 30.dp).clip(RoundedCornerShape(15.dp)).background(bg).pressable(scaleDown = 0.94f) { onChange(!checked) }
        .semantics { contentDescription = label; toggleableState = ToggleableState(checked) }) {
        Box(Modifier.offset(x, 3.dp).size(24.dp).shadow(2.dp, CircleShape).background(Color.White, CircleShape))
    }
}

@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = N.c
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(18.dp)).background(c.cream).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, o ->
            val bg by animateColorAsState(if (i == selected) c.accent else c.accent.copy(alpha = 0f), tween(220), label = "seg")
            val fg by animateColorAsState(if (i == selected) Color.White else c.ink, tween(220), label = "segfg")
            Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(14.dp)).background(bg).pressable(scaleDown = 0.97f) { onSelect(i) }, contentAlignment = Alignment.Center) { T(o, 15f, FontWeight.Normal, fg) }
        }
    }
}

@Composable
fun Avatar(initial: String, size: Dp, fontSize: Float, border: Dp, photo: String = "") {
    val c = N.c
    val img by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, photo) { value = if (photo.isEmpty()) null else com.nsa.notes.data.ImageCache.load(photo, 480) }
    Box(Modifier.size(size).clip(CircleShape).background(c.peach).border(border, if (c.dark) c.bg else Color.White, CircleShape), contentAlignment = Alignment.Center) {
        val p = img
        if (p != null) androidx.compose.foundation.Image(p, "Profile photo", Modifier.fillMaxSize().padding(border).clip(CircleShape), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else T(initial, fontSize, FontWeight.Medium, if (c.dark) c.accentDark else Color(0xFF8A3E0E), family = N.t.poppins)
    }
}

// ---------- profile ----------

@Composable
fun ProfileScreen(
    settings: AppSettings, onEditProfile: () -> Unit, onView: (ViewMode) -> Unit, onAbout: () -> Unit, onSignIn: () -> Unit, onSignOut: () -> Unit,
    onTheme: (ThemeMode) -> Unit, onNotifications: (Boolean) -> Unit, onAutoSync: (Boolean) -> Unit, onClearData: () -> Unit, onData: () -> Unit,
    onReminders: () -> Unit, onLocked: () -> Unit, onChangePassword: (() -> Unit)?,
    onHelp: () -> Unit, onRate: () -> Unit, onShareApp: () -> Unit,
    open: String? = null,   // the page shown beside this one on large screens
) {
    val c = N.c
    val pane = LocalListPane.current
    val name = settings.userName.ifBlank { "Guest" }
    Box(Modifier.fillMaxSize()) {
        Backdrop()
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val scroll = rememberScrollState()
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize().fadeEdges(com.nsa.notes.ui.statusTop() + 8.dp, 0.dp, 30.dp) { scroll.value }.verticalScroll(scroll).padding(start = if (pane) com.nsa.notes.ui.LocalAdaptive.current.margin else 24.dp, end = if (pane) 16.dp else 24.dp).padding(top = safeTop(36.dp), bottom = (if (com.nsa.notes.ui.LocalBottomNav.current) 130.dp else 40.dp) + navBottom())) {
                PageTitle(
                    Modifier.enterIn(0),
                    label = { T("Your Account", 15f, FontWeight.Normal, c.ink2, lineHeight = 1.33f) },
                    title = { Display("Profile", 38f, c.ink, lineHeight = 1.1f) },
                )
                Row(Modifier.padding(top = 12.dp).enterIn(80), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Avatar(name.take(1).uppercase(), 80.dp, 32f, 4.dp, settings.userPhoto)
                    Column(Modifier.weight(1f)) {
                        T(name, 16f, FontWeight.Medium, c.ink, family = N.t.poppins, letterSpacing = -0.5f, lineHeight = 1.2f, maxLines = 1)
                        T(if (settings.signedIn) settings.userEmail else "Not signed in", 14f, FontWeight.Normal, c.ink2, Modifier.padding(top = 4.dp), maxLines = 1)
                    }
                }
                Column(Modifier.padding(top = 20.dp).enterIn(160)) {
                    SectionTitle("Account")
                    Card(0) {
                        if (settings.signedIn) SettingRow(Ico.User, "Edit profile", onEditProfile, selected = open == "editprofile") else SettingRow(Ico.User, "Sign in or create account", onSignIn)
                    }
                }
                Column(Modifier.padding(top = 20.dp).enterIn(240)) {
                    SectionTitle("App Preferences")
                    Card(0) {
                        if (com.nsa.notes.ui.DarkModeEnabled) Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp)) {
                            Row(Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) { IconBubble(Ico.Moon); T("Appearance", 16f, FontWeight.Normal, c.ink) }
                            Segmented(listOf("Light", "Dark", "System"), settings.themeMode.ordinal) { onTheme(ThemeMode.entries[it]) }
                        }
                        if (com.nsa.notes.ui.DarkModeEnabled) RowDivider()
                        SettingRow(Ico.Bell, "Notifications", trailing = { Switch("Notifications", settings.notifications, onNotifications) })
                        RowDivider()
                        SettingRow(Ico.Alarm, "Daily reminders", onReminders, selected = open == "reminders")
                        RowDivider()
                        SettingRow(Ico.GridView, "Default view", { onView(if (settings.viewMode == ViewMode.Grid) ViewMode.List else ViewMode.Grid) }, value = settings.viewMode.name)
                    }
                }
                Column(Modifier.padding(top = 20.dp).enterIn(280)) {
                    SectionTitle("Privacy")
                    Card(0) {
                        SettingRow(Ico.LockPlain, "Locked notes", onLocked, height = 64.dp)
                        if (onChangePassword != null) {
                            RowDivider()
                            SettingRow(Ico.Key, "Change password", onChangePassword, value = if (settings.lockMethod == com.nsa.notes.data.LockMethod.Phone) "Phone lock" else null)
                        }
                    }
                }
                Column(Modifier.padding(top = 20.dp).enterIn(320)) {
                    SectionTitle("Data")
                    Card(0) {
                        SettingRow(Ico.Sync, "Auto Sync", subtitle = "Sync your notes across devices", height = 64.dp, trailing = { Switch("Auto Sync", settings.autoSync, onAutoSync) })
                        RowDivider()
                        SettingRow(Ico.Upload, "Import & export data", onData, selected = open == "data")
                        RowDivider()
                        SettingRow(Ico.Trash, "Clear Data", onClearData, selected = open == "cleardata")
                    }
                }
                Column(Modifier.padding(top = 20.dp).enterIn(400)) {
                    SectionTitle("About")
                    Card(0) {
                        SettingRow(Ico.Info, "About App", onAbout, selected = open == "about" || open == "whatsnew"); RowDivider()
                        SettingRow(Ico.Headset, "Help & Support", onHelp); RowDivider()
                        SettingRow(Ico.Star, "Rate Notes App", onRate); RowDivider()
                        SettingRow(Ico.ShareNodes, "Share Notes App", onShareApp)
                    }
                }
                Row(
                    Modifier.padding(top = 20.dp).enterIn(480).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(c.peach).pressable(onClick = if (settings.signedIn) onSignOut else onSignIn),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    SvgIcon(Ico.SignOut, size = 22.dp, tint = c.accent, strokeWidth = 2f)
                    T(if (settings.signedIn) "Sign Out" else "Sign In", 17f, FontWeight.Medium, c.accent, Modifier.padding(start = 10.dp))
                }
            }
            if (com.nsa.notes.ui.LocalBottomNav.current) Box(Modifier.align(Alignment.BottomCenter)) { BottomFade(110) }
        }
    }
}

// ---------- edit profile ----------

@Composable
fun EditProfileScreen(settings: AppSettings, onBack: () -> Unit, onSave: (String, String) -> Unit) {
    val c = N.c
    var name by rememberSaveable { mutableStateOf(settings.userName) }
    var photo by rememberSaveable { mutableStateOf(settings.userPhoto) }
    val pick = com.nsa.notes.data.rememberImagePicker { picked ->
        // Only the first picture is used; anything chosen earlier but not saved is cleaned up.
        (picked.drop(1) + listOf(photo).filter { it.isNotEmpty() && it != settings.userPhoto }).forEach { com.nsa.notes.data.deleteStoredImage(it) }
        picked.firstOrNull()?.let { photo = it }
    }
    val onPhoto: () -> Unit = { pick() }
    val changed = name.trim() != settings.userName.trim() || photo != settings.userPhoto
    val keys = androidx.compose.ui.platform.LocalFocusManager.current
    Box(Modifier.fillMaxSize()) {
        Backdrop()
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize().hidesKeyboard().imePadding()) {
                TopBar("Edit profile", onBack)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.padding(top = 30.dp).fadeUp(150), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(104.dp)) {
                            Avatar((name.ifBlank { settings.userName.ifBlank { "G" } }).take(1).uppercase(), 104.dp, 40f, 4.dp, photo)
                            Box(Modifier.align(Alignment.BottomEnd).offset(2.dp, 2.dp).pop(500).size(38.dp).clip(CircleShape).background(c.accent).border(3.dp, c.bg, CircleShape).pressable(onClick = onPhoto), contentAlignment = Alignment.Center) {
                                SvgIcon(Ico.Camera, size = 18.dp, tint = Color.White, strokeWidth = 2.2f)
                            }
                        }
                        T("Change photo", 15f, FontWeight.Medium, c.accentDark, Modifier.padding(top = 14.dp).pressable(onClick = onPhoto))
                    }
                    Column(Modifier.padding(top = 36.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        LabeledField("Full name", name, { name = it }, "Your name", Modifier.fadeUp(250), boldLabel = false, onDone = { if (changed) onSave(name, photo) else keys.clearFocus() })
                        Column(Modifier.fadeUp(350)) {
                            LabeledField("Email", settings.userEmail, {}, "—", enabled = false, boldLabel = false,
                                trailing = { SvgIcon(Ico.LockSmall, size = 18.dp, tint = c.muted, strokeWidth = 2.2f) })
                            Row(Modifier.padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SvgIcon(Ico.Google, size = 14.dp, strokeWidth = 0f); T("Email comes from your Google account", 12f, FontWeight.Normal, c.muted)
                            }
                        }
                    }
                }
                Box(Modifier.padding(start = 24.dp, end = 24.dp, bottom = com.nsa.notes.ui.bottomGap(40.dp)).fadeUp(450)) { PrimaryButton("Save changes", { onSave(name, photo) }, weight = FontWeight.Medium, enabled = changed) }
            }
        }
    }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    val c = N.c
    Row(Modifier.padding(start = 24.dp, end = 24.dp, top = com.nsa.notes.ui.titleBarTop()).height(56.dp).fadeUp(50), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!com.nsa.notes.ui.LocalPaneRoot.current) Box(Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(c.peach).pressable(onClick = onBack).semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) { SvgIcon(Ico.ChevronLeft, size = 24.dp, tint = c.ink, strokeWidth = 2.2f) }
        Display(title, 24f, c.ink, Modifier.weight(1f).padding(start = 8.dp), 1.1f, -1f)
        trailing?.invoke()
    }
}

// ---------- about ----------

@Composable
fun AboutScreen(onBack: () -> Unit, onWhatsNew: () -> Unit, onTerms: () -> Unit, onPrivacy: () -> Unit) {
    val c = N.c
    Box(Modifier.fillMaxSize()) {
        Backdrop()
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
                // Above the scrolling page, which fills the screen and would otherwise take the taps meant for the back button.
                Box(Modifier.zIndex(1f).padding(start = 24.dp, end = 24.dp, top = com.nsa.notes.ui.barTop()).height(com.nsa.notes.ui.EditorBar).fillMaxWidth().fadeUp(50), contentAlignment = Alignment.Center) {
                    if (!com.nsa.notes.ui.LocalPaneRoot.current) Box(Modifier.align(Alignment.CenterStart).offset((-8).dp).size(44.dp).pressable(onClick = onBack).semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) { SvgIcon(Ico.ChevronLeft, size = 24.dp, tint = c.ink, strokeWidth = 2.2f) }
                    Display("About Us", 22f, c.ink, lineHeight = 1.1f, letterSpacing = -0.5f)
                }
                val scroll = rememberScrollState()
                Column(Modifier.fillMaxSize().fadeEdges(com.nsa.notes.ui.barTop() + com.nsa.notes.ui.EditorBar, 0.dp) { scroll.value }.verticalScroll(scroll).padding(top = com.nsa.notes.ui.barTop() + com.nsa.notes.ui.EditorBar + 28.dp, bottom = 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.fadeUp(150), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.pop(300, 600, 1.08f).size(96.dp)) { SvgImage(Ico.AppLogo, Modifier.fillMaxSize()) }
                        Display("Notes", 26f, c.ink, Modifier.padding(top = 16.dp), 1.1f, -0.6f)
                        T("Version ${com.nsa.notes.data.platformAppVersion}", 14f, FontWeight.Normal, c.ink2, Modifier.padding(top = 6.dp))
                        T("Capture ideas fast, pin what matters and keep every note safe and synced.", 14f, FontWeight.Normal, c.ink2, Modifier.padding(top = 12.dp).widthIn(max = 270.dp), align = TextAlign.Center, lineHeight = 1.5f)
                    }
                    Column(Modifier.padding(horizontal = 24.dp).padding(top = 40.dp)) {
                        Card(300) {
                            SettingRow(Ico.Sparkle, "What's new", onWhatsNew); RowDivider()
                            SettingRow(Ico.Document, "Terms of Service", onTerms); RowDivider()
                            SettingRow(Ico.Shield, "Privacy Policy", onPrivacy)
                        }
                    }
                }
                T("© 2026 Notes. All rights reserved.", 12f, FontWeight.Normal, c.muted, Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp + navBottom()).fadeUp(500))
            }
        }
    }
}

// ---------- daily reminders ----------

@Composable
fun RemindersScreen(settings: AppSettings, onBack: () -> Unit, onChange: (morning: Boolean, evening: Boolean) -> Unit, onTest: () -> Unit) {
    val c = N.c
    val morning = settings.notifications && settings.morningReminder
    val evening = settings.notifications && settings.eveningReminder
    BarPage("Reminders", onBack, bottom = {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            InfoCard(Ico.InfoCircle, "Reminders come at a different time with a different message every day, so they never feel like an alarm.", modifier = Modifier.fadeUp(300))
            AccentOutline("Send a test reminder", onTest, Modifier.fillMaxWidth().fadeUp(350), Ico.Bell, 56.dp, 16f, FontWeight.SemiBold)
        }
    }) {
        T("A gentle nudge to jot something down, once in the morning and once in the evening.", 14.5f, FontWeight.Normal, c.ink2, Modifier.fadeUp(100), lineHeight = 1.5f)
        Column(Modifier.padding(top = 16.dp)) {
            Card(150) {
                SettingRow(Ico.Sun, "Morning", trailing = { Switch("Morning", morning) { onChange(it, evening) } })
                RowDivider()
                SettingRow(Ico.EveningMoon, "Evening", trailing = { Switch("Evening", evening) { onChange(morning, it) } })
            }
        }
    }
}

// ---------- import & export ----------

@Composable
fun DataTransferScreen(onBack: () -> Unit, onExport: () -> Unit, onImport: () -> Unit, onDownload: () -> Unit) {
    val c = N.c
    Box(Modifier.fillMaxSize()) {
        Backdrop()
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
                Row(Modifier.padding(start = 24.dp, end = 24.dp, top = com.nsa.notes.ui.titleBarTop()).height(56.dp).fadeUp(50), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (!com.nsa.notes.ui.LocalPaneRoot.current) Box(Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(c.peach).pressable(onClick = onBack).semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) { SvgIcon(Ico.ChevronLeftBold, size = 24.dp, tint = c.ink, strokeWidth = 2.2f) }
                    Display("Import & export", 28f, c.ink, Modifier.weight(1f), 1.2f, -0.8f)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 40.dp + navBottom())) {
                    SectionTitle("Backup")
                    Card(300) {
                        SettingRow(Ico.Upload, "Export backup", onExport, subtitle = "ZIP file with notes, pictures and settings", height = 64.dp); RowDivider()
                        SettingRow(Ico.Database, "Import backup", onImport, subtitle = "Restore from a Notes ZIP file", height = 64.dp)
                    }
                    Column(Modifier.padding(top = 20.dp)) {
                        SectionTitle("Your data")
                        Card(400) { SettingRow(Ico.Document, "Download all my data", onDownload, subtitle = "Readable copy, can't be restored", height = 64.dp) }
                    }
                }
            }
        }
    }
}
