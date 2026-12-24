package com.nsa.notes.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nsa.notes.data.Block
import com.nsa.notes.data.FolderEntity
import com.nsa.notes.data.FolderStyle
import com.nsa.notes.data.MIN_PASSWORD
import com.nsa.notes.data.NoteBody
import com.nsa.notes.data.NoteEntity
import com.nsa.notes.data.friendlyDate
import com.nsa.notes.ui.Backdrop
import com.nsa.notes.ui.Display
import com.nsa.notes.ui.Divider
import com.nsa.notes.ui.EditorBar
import com.nsa.notes.ui.Ico
import com.nsa.notes.ui.N
import com.nsa.notes.ui.SvgIcon
import com.nsa.notes.ui.SvgImage
import com.nsa.notes.ui.T
import com.nsa.notes.ui.barTop
import com.nsa.notes.ui.fadeUp
import com.nsa.notes.ui.navBottom
import com.nsa.notes.ui.pressable
import com.nsa.notes.ui.softShadow
import com.nsa.notes.ui.style
import com.nsa.notes.ui.tone
import com.nsa.notes.ui.toneAccent
import kotlinx.coroutines.delay

// ---------- shared pieces ----------

/** Back chevron, centred title and an optional button on the right; the bar of every page in Settings. */
@Composable
internal fun CenterBar(title: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    val c = N.c
    Box(Modifier.padding(start = 24.dp, end = 24.dp, top = barTop()).height(EditorBar).fillMaxWidth().fadeUp(50), contentAlignment = Alignment.Center) {
        Box(Modifier.align(Alignment.CenterStart).offset((-8).dp).size(44.dp).pressable(onClick = onBack).semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) { SvgIcon(Ico.ChevronLeft, size = 24.dp, tint = c.ink, strokeWidth = 2.2f) }
        Display(title, 22f, c.ink, lineHeight = 1.27f, letterSpacing = -0.5f)
        if (trailing != null) Box(Modifier.align(Alignment.CenterEnd).offset(4.dp)) { trailing() }
    }
}

/** A page with a [CenterBar] and scrolling content no wider than a phone. */
@Composable
internal fun BarPage(title: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null, bottom: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Backdrop()
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().imePadding()) {
            CenterBar(title, onBack, trailing)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 32.dp + navBottom())) { content() }
            if (bottom != null) Box(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 36.dp + navBottom())) { bottom() }
        }
    }
}

@Composable
private fun CheckButton(label: String, busy: Boolean, onClick: () -> Unit) {
    val c = N.c
    Box(Modifier.size(44.dp).clip(CircleShape).background(c.accent.copy(alpha = if (busy) .5f else 1f)).pressable(enabled = !busy, scaleDown = .92f, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        SvgIcon(Ico.Check, size = 22.dp, tint = Color.White, strokeWidth = 2.6f)
    }
}

/** Peach note with an icon on the left. */
@Composable
internal fun InfoCard(icon: String, text: String, tint: Color = N.c.accentDark, modifier: Modifier = Modifier) {
    val c = N.c
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.peach).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SvgIcon(icon, size = 24.dp, tint = tint, strokeWidth = 2.2f)
        T(text, 13.5f, FontWeight.Normal, c.ink, Modifier.weight(1f), lineHeight = 1.5f)
    }
}

/** Orange-outlined pill. */
@Composable
internal fun AccentOutline(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: String? = null, height: Dp = 52.dp, size: Float = 16.5f, weight: FontWeight = FontWeight.Medium) {
    val c = N.c
    Row(
        modifier.height(height).clip(CircleShape).border(1.5.dp, c.accent, CircleShape).pressable(scaleDown = .97f, onClick = onClick).padding(horizontal = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) SvgIcon(icon, size = 22.dp, tint = c.accentDark, strokeWidth = 2f)
        T(text, size, weight, c.accentDark, maxLines = 1)
    }
}

@Composable
private fun RowLabel(text: String) = T(text, 16f, FontWeight.Medium, N.c.ink, Modifier.width(96.dp))

/** One 64dp line of the password card. */
@Composable
private fun FieldRow(
    label: String, value: String, onChange: (String) -> Unit, placeholder: String, hidden: Boolean, action: ImeAction, onAction: () -> Unit,
    focus: FocusRequester = remember { FocusRequester() }, secret: Boolean = true, trailing: (@Composable () -> Unit)? = null,
) {
    val c = N.c
    Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        RowLabel(label)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) T(placeholder, 16f, FontWeight.Normal, Color(0xFFB5A396))
            BasicTextField(
                value, onChange, singleLine = true, textStyle = style(N.t.jakarta, 16f, FontWeight.Medium, c.ink), cursorBrush = SolidColor(c.accent),
                visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(capitalization = if (secret) KeyboardCapitalization.None else KeyboardCapitalization.Sentences, autoCorrectEnabled = !secret, keyboardType = if (secret) KeyboardType.Password else KeyboardType.Text, imeAction = action),
                keyboardActions = KeyboardActions(onNext = { onAction() }, onDone = { onAction() }, onGo = { onAction() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = label },
            )
        }
        trailing?.invoke()
    }
}

@Composable
private fun EyeButton(shown: Boolean, onClick: () -> Unit) =
    Box(Modifier.offset(12.dp).size(44.dp).pressable(onClick = onClick).semantics { contentDescription = if (shown) "Hide password" else "Show password" }, contentAlignment = Alignment.Center) {
        SvgIcon(if (shown) Ico.EyeOff else Ico.Eye, size = 20.dp, tint = N.c.muted, strokeWidth = 2f)
    }

private val RowLine = Color(0xFFF5E6D8)

@Composable
private fun WhiteCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Column(modifier.fillMaxWidth().softShadow(shape, .06f, 3.dp).clip(shape).background(N.c.surface)) { content() }
}

// ---------- choose how to lock ----------

/** First lock, or changing the way locked notes are opened. */
@Composable
fun LockSetupScreen(forNote: Boolean, onBack: () -> Unit, onPhone: () -> Unit, onPassword: () -> Unit) {
    val c = N.c
    BarPage("Lock note".takeIf { forNote } ?: "Locked notes", onBack) {
        Column(Modifier.fadeUp(100)) {
            Display(if (forNote) "How do you want to lock it?" else "How do you want to lock notes?", 24f, c.ink, lineHeight = 1.25f, letterSpacing = -0.6f)
            T(if (forNote) "This note will be hidden from Home and search." else "Locked notes are hidden from Home and search.", 14f, FontWeight.Normal, c.ink2, Modifier.padding(top = 6.dp), lineHeight = 1.5f)
        }
        Column(Modifier.padding(top = 28.dp).fadeUp(180).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.peach).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(c.surface), contentAlignment = Alignment.Center) { SvgIcon(Ico.Phone, size = 24.dp, tint = c.accent, strokeWidth = 2.2f) }
                Display("Use your phone lock", 19f, c.ink, Modifier.weight(1f), 1.2f, -0.4f)
                Box(Modifier.height(24.dp).clip(RoundedCornerShape(12.dp)).background(c.accent).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) { T("Recommended", 11.5f, FontWeight.SemiBold, Color.White, maxLines = 1) }
            }
            T("Open locked notes with your phone's screen lock, fingerprint or face. Nothing extra to remember, so you are less likely to lose access.", 14.5f, FontWeight.Normal, c.ink2, Modifier.padding(top = 12.dp), lineHeight = 1.55f)
            GlowButton("Use phone lock", onPhone, Modifier.padding(top = 16.dp))
        }
        WhiteCard(Modifier.padding(top = 16.dp).fadeUp(260)) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(c.cream), contentAlignment = Alignment.Center) { SvgIcon(Ico.PasswordDots, size = 24.dp, tint = c.accentDark, strokeWidth = 1.9f) }
                    Display("Create a separate password", 19f, c.ink, Modifier.weight(1f), 1.2f, -0.4f)
                }
                T("Adds extra security, but if you forget this password there is no way to recover your locked notes.", 14.5f, FontWeight.Normal, c.ink2, Modifier.padding(top = 12.dp), lineHeight = 1.55f)
                AccentOutline("Create password", onPassword, Modifier.padding(top = 16.dp).fillMaxWidth())
            }
        }
    }
}

/** Orange pill with a soft ring that breathes in and out. */
@Composable
private fun GlowButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = N.c
    val glow by rememberInfiniteTransition(label = "glow").animateFloat(0f, 1f, infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "g")
    Box(
        modifier.fillMaxWidth().height(52.dp).drawBehind {
            val s = 7.dp.toPx() * glow
            drawRoundRect(c.accent.copy(alpha = .14f * glow), Offset(-s, -s), Size(size.width + 2 * s, size.height + 2 * s), CornerRadius(size.height / 2 + s))
        }.clip(CircleShape).background(c.accent).pressable(scaleDown = .97f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { T(text, 16.5f, FontWeight.Medium, Color.White) }
}

// ---------- set or change the password ----------

@Composable
fun SetPasswordScreen(changing: Boolean, onBack: () -> Unit, onSave: (password: String, hint: String) -> Unit, onPhoneInstead: () -> Unit) {
    val c = N.c
    // Not saveable on purpose: a password must not end up in the saved state on disk.
    var pw by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var hint by rememberSaveable { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val f1 = remember { FocusRequester() }; val f2 = remember { FocusRequester() }; val f3 = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(500); runCatching { f1.requestFocus() } }
    fun save() {
        if (busy) return
        error = when {
            pw.length < MIN_PASSWORD -> "Use at least $MIN_PASSWORD characters."
            again.isEmpty() -> "Type the password again to verify it."
            pw != again -> "The two passwords don't match."
            hint.contains(pw, ignoreCase = true) -> "Your hint gives the password away. Try another one."
            else -> null
        }
        if (error == null) { busy = true; onSave(pw, hint) }
    }
    BarPage(if (changing) "Change password" else "Set password", onBack, { CheckButton("Save password", busy, ::save) }) {
        T(if (changing) "Create a new password for all your locked notes." else "Create a password for all your locked notes.", 15f, FontWeight.Normal, c.ink2, Modifier.fillMaxWidth().fadeUp(100), align = TextAlign.Center, lineHeight = 1.5f)
        WhiteCard(Modifier.padding(top = 24.dp).fadeUp(180)) {
            FieldRow("Password", pw, { pw = it; error = null }, "Required", !shown, ImeAction.Next, { f2.requestFocus() }, f1) { EyeButton(shown) { shown = !shown } }
            Divider(color = RowLine)
            FieldRow("Verify", again, { again = it; error = null }, "Required", !shown, ImeAction.Next, { f3.requestFocus() }, f2)
            Divider(color = RowLine)
            FieldRow("Hint", hint, { hint = it.take(80); error = null }, "Recommended", false, ImeAction.Done, ::save, f3, secret = false)
        }
        T(error ?: "Use at least 6 characters. Mix letters and numbers to make it stronger.", 13f, if (error != null) FontWeight.SemiBold else FontWeight.Normal, if (error != null) c.danger else c.ink2, Modifier.padding(start = 4.dp, end = 4.dp, top = 16.dp).fadeUp(260), lineHeight = 1.5f)
        InfoCard(Ico.Warning, "If you forget this password, there is no way to recover your locked notes. A hint can help you remember it.", c.danger, Modifier.padding(top = 24.dp).fadeUp(340))
        if (changing) AccentOutline("Use phone lock instead", onPhoneInstead, Modifier.padding(top = 16.dp).fillMaxWidth().fadeUp(400), Ico.Phone)
    }
}

// ---------- unlock ----------

/** [usesPassword]: type the app's password (or a fingerprint / face); otherwise the phone's own lock. [check] answers null when the password is right. */
@Composable
fun UnlockScreen(
    usesPassword: Boolean, hint: String, message: String, biometrics: com.nsa.notes.data.AuthKind?, onBack: () -> Unit,
    check: (String, (String?) -> Unit) -> Unit, onBiometrics: () -> Unit, onPhone: () -> Unit, onUnlocked: () -> Unit,
) {
    val c = N.c
    if (!usesPassword) {
        BarPage("Unlock", onBack) {
            Column(Modifier.fillMaxWidth().padding(top = 72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fadeUp(100).size(112.dp).clip(CircleShape).background(c.peach), contentAlignment = Alignment.Center) { SvgIcon(Ico.LockPlain, size = 52.dp, tint = c.accent, strokeWidth = 2.2f) }
                Display("Locked notes", 28f, c.ink, Modifier.padding(top = 28.dp).fadeUp(180), 1.2f, -0.8f)
                T("Use your fingerprint, face or phone lock to continue.", 15f, FontWeight.Normal, c.ink2, Modifier.padding(top = 10.dp).widthIn(max = 280.dp).fadeUp(240), align = TextAlign.Center, lineHeight = 1.55f)
                AccentOutline("Unlock", onPhone, Modifier.padding(top = 28.dp).fadeUp(300), Ico.LockOpen, 56.dp, 17f)
            }
        }
        return
    }
    var pw by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    var showHint by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(error) { if (error != null) shake.animateTo(0f, keyframes { durationMillis = 360; 0f at 0; -9f at 60; 8f at 130; -6f at 200; 4f at 270; 0f at 360 }) }
    LaunchedEffect(Unit) { delay(500); runCatching { focus.requestFocus() } }
    fun go() {
        if (busy) return
        if (pw.isEmpty()) { error = "Enter your password."; return }
        busy = true; error = null
        check(pw) { e -> busy = false; error = e; if (e == null) onUnlocked() else pw = "" }
    }
    BarPage("Unlock", onBack, { CheckButton("Unlock", busy, ::go) }) {
        T(message, 15f, FontWeight.Normal, c.ink2, Modifier.fillMaxWidth().fadeUp(100), align = TextAlign.Center, lineHeight = 1.5f)
        WhiteCard(Modifier.padding(top = 24.dp).fadeUp(180).graphicsLayer { translationX = shake.value.dp.toPx() }) {
            FieldRow("Password", pw, { pw = it; error = null }, "Required", !shown, ImeAction.Go, ::go, focus) { EyeButton(shown) { shown = !shown } }
            Divider(color = RowLine)
            Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                RowLabel("Hint")
                when {
                    hint.isBlank() -> T("No hint was added", 16f, FontWeight.Normal, Color(0xFFB5A396), Modifier.weight(1f), maxLines = 1)
                    showHint -> T(hint, 16f, FontWeight.Medium, c.ink, Modifier.weight(1f), maxLines = 2)
                    else -> T("Show hint", 16f, FontWeight.Medium, c.accentDark, Modifier.pressable { showHint = true }.padding(vertical = 10.dp))
                }
            }
        }
        if (error != null) T(error!!, 13f, FontWeight.SemiBold, c.danger, Modifier.padding(start = 4.dp, end = 4.dp, top = 14.dp), lineHeight = 1.5f)
        if (biometrics != null) AccentOutline(com.nsa.notes.ui.biometricsLabel(biometrics), onBiometrics, Modifier.padding(top = 24.dp).fillMaxWidth().fadeUp(260), com.nsa.notes.ui.biometricsIcon(biometrics))
        InfoCard(Ico.LockPlain, "Locked notes stay hidden from Home and search until you unlock them.", modifier = Modifier.padding(top = 28.dp).fadeUp(340))
    }
}

// ---------- note locked ----------

@Composable
fun NoteLockedScreen(onBack: () -> Unit, onView: () -> Unit) {
    val c = N.c
    val shackle = remember { Animatable(-7f) }
    val burst = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(300); shackle.animateTo(0f, keyframes { durationMillis = 1000; -7f at 0; 1.5f at 450; 0f at 600; 0f at 1000 }) }
    LaunchedEffect(Unit) { delay(500); repeat(2) { burst.snapTo(0f); burst.animateTo(1f, tween(1600, easing = LinearOutSlowInEasing)) } }
    val tw by rememberInfiniteTransition(label = "tw").animateFloat(1f, 0f, infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "t")
    Box(Modifier.fillMaxSize()) {
        Backdrop()
        CenterBar("", onBack)
        Column(Modifier.align(Alignment.Center).widthIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(horizontal = 36.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fadeUp(100).size(112.dp)) {
                Box(Modifier.fillMaxSize().graphicsLayer { val k = .7f + 1.2f * burst.value; scaleX = k; scaleY = k; alpha = .55f * (1f - burst.value) }.background(c.accent, CircleShape))
                Box(Modifier.fillMaxSize().background(c.peach, CircleShape), contentAlignment = Alignment.Center) {
                    SvgIcon(Ico.LockShackle, Modifier.graphicsLayer { translationY = shackle.value * 52f / 24f * density }, 52.dp, c.accent, 2.2f)
                    SvgIcon(Ico.LockBody, size = 52.dp, tint = c.accent, strokeWidth = 2.2f, filled = true)
                }
                SvgIcon(Ico.Twinkle, Modifier.align(Alignment.TopEnd).offset(18.dp, (-6).dp).graphicsLayer { alpha = .25f + .75f * tw; val k = .6f + .4f * tw; scaleX = k; scaleY = k }, 26.dp, c.accent, 3.2f)
                Box(Modifier.align(Alignment.BottomStart).offset((-16).dp, (-8).dp).size(10.dp).graphicsLayer { alpha = 1f - .75f * tw; val k = 1f - .4f * tw; scaleX = k; scaleY = k }.background(Color(0xFFFFB98A), CircleShape))
            }
            Display("Note locked", 28f, c.ink, Modifier.padding(top = 28.dp).fadeUp(250), 1.2f, -0.8f)
            T("Find it any time in Profile, under Locked notes.", 15f, FontWeight.Normal, c.ink2, Modifier.padding(top = 10.dp).fadeUp(320), align = TextAlign.Center, lineHeight = 1.55f)
            AccentOutline("View notes", onView, Modifier.padding(top = 28.dp).fadeUp(400), height = 56.dp, size = 17f)
        }
    }
}

// ---------- the locked notes ----------

@Composable
fun LockedNotesScreen(notes: List<NoteEntity>, folders: List<FolderEntity>, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val c = N.c
    val byId = remember(folders) { folders.associateBy { it.id } }
    val sorted = remember(notes) { notes.sortedByDescending { it.updatedAt } }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Backdrop()
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
            CenterBar("Locked notes", onBack)
            if (sorted.isEmpty()) Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp).fadeUp(150), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.padding(top = 40.dp).size(180.dp)) { SvgImage(Ico.EmptyIllustration, Modifier.fillMaxSize()) }
                T("No locked notes yet. Open a note and choose Lock note from its menu to keep it private.", 15f, FontWeight.Normal, c.ink2, Modifier.padding(top = 16.dp).widthIn(max = 280.dp), align = TextAlign.Center, lineHeight = 1.5f)
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(sorted, key = { it.id }) { n -> LockedCard(n, byId[n.folderId], sorted.indexOf(n)) { onOpen(n.id) } }
                }
                T("Open a note and use the menu to unlock it.", 13f, FontWeight.Normal, c.muted, Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 36.dp + navBottom()).fadeUp(600), align = TextAlign.Center, lineHeight = 1.5f)
            }
        }
    }
}

@Composable
private fun LockedCard(note: NoteEntity, folder: FolderEntity?, index: Int, onClick: () -> Unit) {
    val c = N.c
    val st = FolderStyle.of(note.color ?: folder?.style ?: "personal")
    val accent = c.toneAccent(st.accent)
    val preview = remember(note.body) {
        val raw = NoteBody.plain(note.body).lines().map { it.trim() }.filter { it.isNotEmpty() && it != "[Image]" && it != "[Drawing]" && it.any(Char::isLetterOrDigit) }
        val list = raw.any { it[0] in "\u2611\u2610\u2022" }   // tasks and bullets read as "Milk, Eggs, Bread"
        raw.joinToString(if (list) ", " else " ") { it.trimStart('\u2611', '\u2610', '\u2022', ' ') }.ifBlank {
            val b = NoteBody.parse(note.body)
            when { b.any { it is Block.Image } -> "Pictures"; b.any { it is Block.Drawing } -> "Drawing"; else -> "" }
        }
    }
    Box(
        Modifier.fadeUp(250 + index.coerceAtMost(6) * 100).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.tone(st.bg))
            .drawBehind { val r = 45.dp.toPx(); drawCircle(accent.copy(alpha = .10f), r, Offset(size.width + 24.dp.toPx() - r, r - 28.dp.toPx())) }
            .pressable(onClick = onClick),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                T(note.title.ifBlank { "Untitled" }, 18f, FontWeight.Medium, c.ink, Modifier.weight(1f), N.t.poppins, -0.3f, 1.25f, maxLines = 2)
                Box(Modifier.size(32.dp).clip(CircleShape).background(Color.White.copy(alpha = if (c.dark) .14f else .75f)), contentAlignment = Alignment.Center) { SvgIcon(Ico.LockPlain, size = 16.dp, tint = accent, strokeWidth = 2.4f) }
            }
            if (preview.isNotEmpty()) T(preview, 14f, FontWeight.Normal, c.ink2, Modifier.padding(top = 6.dp), lineHeight = 1.45f, maxLines = 2)
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.height(22.dp).clip(RoundedCornerShape(11.dp)).background(Color.White.copy(alpha = if (c.dark) .14f else .75f)).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) { T(folder?.name ?: "Notes", 12f, FontWeight.Medium, accent, maxLines = 1) }
                T(friendlyDate(note.updatedAt), 12f, FontWeight.Normal, c.ink2)
            }
        }
    }
}
