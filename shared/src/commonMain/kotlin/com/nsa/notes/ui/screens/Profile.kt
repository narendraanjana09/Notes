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
import androidx.compose.ui.unit.dp
import com.nsa.notes.data.AppSettings
import com.nsa.notes.data.SortMode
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
private fun IconBubble(icon: String, tint: Color = N.c.ink, filled: Boolean = false) =
    Box(Modifier.size(40.dp).clip(CircleShape).background(N.c.cream), contentAlignment = Alignment.Center) { SvgIcon(icon, size = 22.dp, tint = tint, strokeWidth = 1.8f, filled = filled) }

/** One list row: bubble, label, optional subtitle/value and a trailing chevron or custom content. */
@Composable
fun SettingRow(
    icon: String, label: String, onClick: (() -> Unit)? = null, subtitle: String? = null, value: String? = null,
    chevron: Boolean = true, height: Dp = 56.dp, trailing: (@Composable () -> Unit)? = null,
) {
    val c = N.c
    Row(
        Modifier.fillMaxWidth().height(height).let { if (onClick != null) it.pressable(scaleDown = 0.985f, onClick = onClick) else it }.padding(start = 14.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconBubble(icon)
        Column(Modifier.weight(1f)) {
            T(label, 16f, FontWeight.Normal, c.ink, maxLines = 1)
            if (subtitle != null) T(subtitle, 12f, FontWeight.Normal, c.ink2, Modifier.padding(top = 2.dp))
        }
        if (value != null) T(value, 14f, FontWeight.Normal, c.ink2, Modifier.padding(end = 2.dp))
        trailing?.invoke() ?: if (chevron) SvgIcon(Ico.ChevronRight, size = 18.dp, tint = c.ink, strokeWidth = 2.2f) else Unit
    }
}

@Composable
private fun RowDivider() = Divider(Modifier.padding(start = 68.dp, end = 18.dp))

@Composable
fun Switch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = N.c
    val bg by animateColorAsState(if (checked) c.accent else if (c.dark) Color(0xFF4A372B) else Color(0xFFE3D3C6), tween(220), label = "swbg")
    val x by animateDpAsState(if (checked) 25.dp else 3.dp, androidx.compose.animation.core.spring(0.6f, 600f), label = "swx")
    Box(Modifier.size(52.dp, 30.dp).clip(RoundedCornerShape(15.dp)).background(bg).pressable(scaleDown = 0.94f) { onChange(!checked) }) {
        Box(Modifier.offset(x, 3.dp).size(24.dp).shadow(2.dp, CircleShape).background(Color.White, CircleShape))
    }
}

@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = N.c
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(18.dp)).background(c.cream).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, o ->
            val bg by animateColorAsState(if (i == selected) c.accent else Color.Transparent, tween(220), label = "seg")
            val fg by animateColorAsState(if (i == selected) Color.White else c.ink, tween(220), label = "segfg")
            Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(14.dp)).background(bg).pressable(scaleDown = 0.97f) { onSelect(i) }, contentAlignment = Alignment.Center) { T(o, 15f, FontWeight.Normal, fg) }
        }
    }
}

@Composable
fun Avatar(initial: String, size: Dp, fontSize: Float, border: Dp) {
    val c = N.c
    Box(Modifier.size(size).clip(CircleShape).background(c.peach).border(border, if (c.dark) c.bg else Color.White, CircleShape), contentAlignment = Alignment.Center) {
        T(initial, fontSize, FontWeight.Medium, if (c.dark) c.accentDark else Color(0xFF8A3E0E), family = N.t.poppins)
    }
}

// ---------- profile ----------

@Composable
fun ProfileScreen(
    settings: AppSettings, onEditProfile: () -> Unit, onSettings: () -> Unit, onAbout: () -> Unit, onSignIn: () -> Unit, onSignOut: () -> Unit,
    onTheme: (ThemeMode) -> Unit, onNotifications: (Boolean) -> Unit, onAutoSync: (Boolean) -> Unit, onClearData: () -> Unit, onData: () -> Unit,
    onHelp: () -> Unit, onRate: () -> Unit, onShareApp: () -> Unit,
) {
    val c = N.c
    val name = settings.userName.ifBlank { "Guest" }
    Box(Modifier.fillMaxSize()) {
        Backdrop()
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val scroll = rememberScrollState()
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize().fadeEdges(com.nsa.notes.ui.statusTop() + 8.dp, 0.dp, 30.dp) { scroll.value }.verticalScroll(scroll).padding(horizontal = 24.dp).padding(top = safeTop(36.dp), bottom = (if (com.nsa.notes.ui.LocalBottomNav.current) 130.dp else 40.dp) + navBottom())) {
                PageTitle(
                    Modifier.enterIn(0),
                    label = { T("Your Account", 15f, FontWeight.Normal, c.ink2, lineHeight = 1.33f) },
                    title = { Display("Profile", 38f, c.ink, lineHeight = 1.1f) },
                )
                Row(Modifier.padding(top = 12.dp).enterIn(80), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Avatar(name.take(1).uppercase(), 80.dp, 32f, 4.dp)
                    Column(Modifier.weight(1f)) {
                        T(name, 16f, FontWeight.Medium, c.ink, family = N.t.poppins, letterSpacing = -0.5f, lineHeight = 1.2f, maxLines = 1)
                        T(if (settings.signedIn) settings.userEmail else "Not signed in", 14f, FontWeight.Normal, c.ink2, Modifier.padding(top = 4.dp), maxLines = 1)
                    }
                }
                Column(Modifier.padding(top = 20.dp).enterIn(160)) {
                    SectionTitle("Account")
                    Card(0) {
                        if (settings.signedIn) SettingRow(Ico.User, "Edit profile", onEditProfile) else SettingRow(Ico.User, "Sign in or create account", onSignIn)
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
                        SettingRow(Ico.Bell, "Notifications", trailing = { Switch(settings.notifications, onNotifications) })
                        RowDivider()
                        SettingRow(Ico.GridView, "Notes settings", onSettings)
                    }
                }
                Column(Modifier.padding(top = 20.dp).enterIn(320)) {
                    SectionTitle("Data")
                    Card(0) {
                        SettingRow(Ico.Sync, "Auto Sync", subtitle = "Sync your notes across devices", height = 64.dp, trailing = { Switch(settings.autoSync, onAutoSync) })
                        RowDivider()
                        SettingRow(Ico.Upload, "Import & export data", onData)
                        RowDivider()
                        SettingRow(Ico.Trash, "Delete account & data", onClearData)
                    }
                }
                Column(Modifier.padding(top = 20.dp).enterIn(400)) {
                    SectionTitle("About")
                    Card(0) {
                        SettingRow(Ico.Info, "About App", onAbout); RowDivider()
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
fun EditProfileScreen(settings: AppSettings, onBack: () -> Unit, onSave: (String) -> Unit, onPhoto: () -> Unit) {
    val c = N.c
    var name by rememberSaveable { mutableStateOf(settings.userName) }
    Box(Modifier.fillMaxSize()) {
        Backdrop()
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize().imePadding()) {
                TopBar("Edit profile", onBack)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.padding(top = 30.dp).fadeUp(150), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(104.dp)) {
                            Avatar((name.ifBlank { settings.userName.ifBlank { "G" } }).take(1).uppercase(), 104.dp, 40f, 4.dp)
                            Box(Modifier.align(Alignment.BottomEnd).offset(2.dp, 2.dp).pop(500).size(38.dp).clip(CircleShape).background(c.accent).border(3.dp, c.bg, CircleShape).pressable(onClick = onPhoto), contentAlignment = Alignment.Center) {
                                SvgIcon(Ico.Camera, size = 18.dp, tint = Color.White, strokeWidth = 2.2f)
                            }
                        }
                        T("Change photo", 15f, FontWeight.Medium, c.accentDark, Modifier.padding(top = 14.dp).pressable(onClick = onPhoto))
                    }
                    Column(Modifier.padding(top = 36.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        LabeledField("Full name", name, { name = it }, "Your name", Modifier.fadeUp(250), boldLabel = false, onDone = { onSave(name) })
                        Column(Modifier.fadeUp(350)) {
                            LabeledField("Email", settings.userEmail, {}, "—", enabled = false, boldLabel = false,
                                trailing = { SvgIcon(Ico.LockSmall, size = 18.dp, tint = c.muted, strokeWidth = 2.2f) })
                            Row(Modifier.padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SvgIcon(Ico.Google, size = 14.dp, strokeWidth = 0f); T("Email comes from your Google account", 12f, FontWeight.Normal, c.muted)
                            }
                        }
                    }
                }
                Box(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 40.dp + navBottom()).fadeUp(450)) { PrimaryButton("Save changes", { onSave(name) }, weight = FontWeight.Medium) }
            }
        }
    }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    val c = N.c
    Row(Modifier.padding(start = 24.dp, end = 24.dp, top = com.nsa.notes.ui.titleBarTop()).height(56.dp).fadeUp(50), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(c.peach).pressable(onClick = onBack), contentAlignment = Alignment.Center) { SvgIcon(Ico.ChevronLeft, size = 24.dp, tint = c.ink, strokeWidth = 2.2f) }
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
                Box(Modifier.padding(start = 24.dp, end = 24.dp, top = com.nsa.notes.ui.barTop()).height(com.nsa.notes.ui.EditorBar).fillMaxWidth().fadeUp(50), contentAlignment = Alignment.Center) {
                    Box(Modifier.align(Alignment.CenterStart).offset((-8).dp).size(44.dp).pressable(onClick = onBack), contentAlignment = Alignment.Center) { SvgIcon(Ico.ChevronLeft, size = 24.dp, tint = c.ink, strokeWidth = 2.2f) }
                    Display("About Us", 22f, c.ink, lineHeight = 1.1f, letterSpacing = -0.5f)
                }
                val scroll = rememberScrollState()
                Column(Modifier.fillMaxSize().fadeEdges(com.nsa.notes.ui.barTop() + com.nsa.notes.ui.EditorBar, 0.dp) { scroll.value }.verticalScroll(scroll).padding(top = com.nsa.notes.ui.barTop() + com.nsa.notes.ui.EditorBar + 28.dp, bottom = 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.fadeUp(150), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.pop(300, 600, 1.08f).size(96.dp)) { SvgImage(Ico.AppLogo, Modifier.fillMaxSize()) }
                        Display("Notes", 26f, c.ink, Modifier.padding(top = 16.dp), 1.1f, -0.6f)
                        T("Version 2.0.0", 14f, FontWeight.Normal, c.ink2, Modifier.padding(top = 6.dp))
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

// ---------- notes settings ----------

@Composable
fun NotesSettingsScreen(settings: AppSettings, onBack: () -> Unit, onView: (ViewMode) -> Unit, onSort: (SortMode) -> Unit, onPreviews: (Boolean) -> Unit, onData: () -> Unit, onClearCache: () -> Unit, onDangerZone: () -> Unit) {
    val c = N.c
    Box(Modifier.fillMaxSize()) {
        Backdrop()
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
                Row(Modifier.padding(start = 24.dp, end = 24.dp, top = com.nsa.notes.ui.titleBarTop()).height(56.dp).fadeUp(50), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(c.peach).pressable(onClick = onBack), contentAlignment = Alignment.Center) { SvgIcon(Ico.ChevronLeftBold, size = 24.dp, tint = c.ink, strokeWidth = 2.2f) }
                    Display("Settings", 32f, c.ink, lineHeight = 1.3f, letterSpacing = -1f)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 40.dp + navBottom())) {
                    SectionTitle("Appearance")
                    Card(300) {
                        SettingRow(Ico.GridView, "Default view", { onView(if (settings.viewMode == ViewMode.Grid) ViewMode.List else ViewMode.Grid) }, value = settings.viewMode.name, chevron = true); RowDivider()
                        SettingRow(Ico.Sort, "Sort notes by", { onSort(SortMode.entries[(settings.sortMode.ordinal + 1) % SortMode.entries.size]) }, value = settings.sortMode.label)
                    }
                    Column(Modifier.padding(top = 20.dp)) {
                        SectionTitle("Notes")
                        Card(400) { SettingRow(Ico.EyeOpen, "Show note previews", trailing = { Switch(settings.showPreviews, onPreviews) }) }
                    }
                    Column(Modifier.padding(top = 20.dp)) {
                        SectionTitle("Data")
                        Card(500) {
                            SettingRow(Ico.Upload, "Import & export data", onData); RowDivider()
                            SettingRow(Ico.Database, "Clear cache", onClearCache, value = "12 MB")
                        }
                    }
                    Column(Modifier.padding(top = 20.dp)) {
                        SectionTitle("Danger zone")
                        Card(600) { SettingRow(Ico.Trash, "Delete account & data", onDangerZone, subtitle = "Permanently remove your account and notes", height = 64.dp) }
                    }
                }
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
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(c.peach).pressable(onClick = onBack), contentAlignment = Alignment.Center) { SvgIcon(Ico.ChevronLeftBold, size = 24.dp, tint = c.ink, strokeWidth = 2.2f) }
                    Display("Import & export", 28f, c.ink, Modifier.weight(1f), 1.2f, -0.8f)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 40.dp + navBottom())) {
                    SectionTitle("Backup")
                    Card(300) {
                        SettingRow(Ico.Upload, "Export backup", onExport, subtitle = "Zip with notes, pictures and settings", height = 64.dp); RowDivider()
                        SettingRow(Ico.Database, "Import backup", onImport, subtitle = "Restore from a Notes zip", height = 64.dp)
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
