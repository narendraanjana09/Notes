package com.nsa.notes.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** "Moving your old notes" card: a turning sync icon inside a pulsing ring, with travelling dots. Shown only while old data is being imported. */
@Composable
fun MigrationDialog(visible: Boolean) {
    val c = N.c
    Scrim(visible, alpha = 0.45f, onDismiss = {})
    AnimatedVisibility(
        visible, Modifier.fillMaxSize(),
        enter = fadeIn(tween(250)) + scaleIn(tween(350, easing = SpringyOut), initialScale = 0.9f),
        exit = fadeOut(tween(200)) + scaleOut(tween(200), targetScale = 0.95f),
    ) {
        Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) {}.padding(horizontal = 40.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 340.dp).fillMaxWidth().shadow(24.dp, RoundedCornerShape(28.dp), ambientColor = c.shadow.copy(alpha = .25f), spotColor = c.shadow.copy(alpha = .25f))
                    .background(c.surface, RoundedCornerShape(28.dp)).padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val inf = rememberInfiniteTransition(label = "mig")
                val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "spin")
                val pulse by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "pulse")
                Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(96.dp).scale(0.7f + 0.3f * pulse).alpha(0.35f * (1f - pulse)).background(c.accent, CircleShape))
                    Box(Modifier.size(68.dp).background(c.peach, CircleShape), contentAlignment = Alignment.Center) {
                        SvgIcon(Ico.Sync, Modifier.graphicsLayer { rotationZ = spin }, size = 32.dp, tint = c.accent, strokeWidth = 2.2f)
                    }
                }
                T("Moving your old notes", 20f, FontWeight.Medium, c.ink, Modifier.padding(top = 22.dp), family = N.t.poppins, letterSpacing = -0.4f, align = TextAlign.Center)
                T("We're bringing your notes into the new app. Please keep the app open.", 14f, FontWeight.Normal, c.ink2, Modifier.padding(top = 8.dp), align = TextAlign.Center)
                Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) { i ->
                        val a by inf.animateFloat(0.25f, 1f, infiniteRepeatable(tween(600, delayMillis = i * 180), RepeatMode.Reverse), label = "dot$i")
                        Box(Modifier.size(8.dp).alpha(a).background(c.accent, CircleShape))
                    }
                }
            }
        }
    }
}

/** Bottom sheet asked once after signing in: back notes up to the cloud with Auto Sync? */
@Composable
fun AutoSyncSheet(visible: Boolean, onTurnOn: () -> Unit, onNotNow: () -> Unit) {
    val c = N.c
    Scrim(visible, alpha = 0.38f, onDismiss = onNotNow)
    AnimatedVisibility(
        visible, Modifier.fillMaxSize(),
        enter = slideInVertically(tween(380, easing = SpringyOut)) { it } + fadeIn(tween(200)),
        exit = slideOutVertically(tween(240)) { it } + fadeOut(tween(200)),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().shadow(24.dp, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .background(c.surface, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {}
                    .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 24.dp + navBottom()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(width = 40.dp, height = 4.dp).clip(CircleShape).background(c.outline))
                Box(Modifier.padding(top = 22.dp).size(64.dp).background(c.peach, CircleShape), contentAlignment = Alignment.Center) {
                    SvgIcon(Ico.Sync, size = 30.dp, tint = c.accent, strokeWidth = 2.2f)
                }
                T("Back up your notes to the cloud?", 20f, FontWeight.Medium, c.ink, Modifier.padding(top = 18.dp), family = N.t.poppins, letterSpacing = -0.4f, align = TextAlign.Center)
                T(
                    "Turn on Auto Sync to keep your notes safe and see them on all your devices. Without it, your notes stay only on this phone. You can change this anytime in Profile.",
                    14f, FontWeight.Normal, c.ink2, Modifier.padding(top = 10.dp), align = TextAlign.Center,
                )
                Box(
                    Modifier.padding(top = 24.dp).fillMaxWidth().height(54.dp).clip(CircleShape).background(c.accent).pressable(onClick = onTurnOn),
                    contentAlignment = Alignment.Center,
                ) { T("Turn on Auto Sync", 16f, FontWeight.Bold, Color.White) }
                Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(48.dp).clip(CircleShape).pressable(onClick = onNotNow), contentAlignment = Alignment.Center) {
                    T("Not now", 15f, FontWeight.Medium, c.ink2)
                }
            }
        }
    }
}
