package com.nsa.notes.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nsa.notes.ui.Display
import com.nsa.notes.ui.N
import com.nsa.notes.ui.T
import com.nsa.notes.ui.fadeUp

/** Heading + paragraph pages opened from About. */
@Composable
private fun ArticlePage(title: String, intro: String, sections: List<Pair<String, String>>, onBack: () -> Unit) {
    val c = N.c
    BarPage(title, onBack) {
        T(intro, 14.5f, FontWeight.Normal, c.ink2, Modifier.fadeUp(100), lineHeight = 1.55f)
        sections.forEachIndexed { i, (h, body) ->
            Column(Modifier.padding(top = 24.dp).fadeUp(180 + i.coerceAtMost(6) * 60)) {
                Display(h, 18f, c.ink, lineHeight = 1.3f, letterSpacing = -0.3f)
                T(body, 14.5f, FontWeight.Normal, c.ink2, Modifier.padding(top = 6.dp), lineHeight = 1.55f)
            }
        }
    }
}

@Composable
fun WhatsNewScreen(version: String, onBack: () -> Unit) = ArticlePage(
    "What's new", "Version $version. Notes has been rebuilt from the ground up. Notes from the old app move over by themselves.",
    listOf(
        "Locked notes" to "Keep private notes behind your phone's lock or a password of their own. They stay out of Home and search.",
        "Pictures and drawings" to "Add photos to a note, or sketch right inside it.",
        "Checklists" to "Turn any line into a task and tick it off.",
        "Folders with colors" to "Sort notes into folders you can recognize at a glance.",
        "Made for every screen" to "On tablets and foldables your list and the open note sit side by side.",
        "Auto Sync" to "Sign in and your notes follow you to your other devices.",
        "Daily reminders" to "A gentle nudge in the morning and evening. Choose either one, both or none.",
    ), onBack,
)

@Composable
fun TermsScreen(onBack: () -> Unit) = ArticlePage(
    "Terms of Service", "By using Notes you agree to these terms. They are short on purpose.",
    listOf(
        "Your notes are yours" to "You own everything you write, draw or add. We only store and sync it so the app can work for you.",
        "Your account" to "You can use Notes without an account. If you sign in, keep access to that Google or Apple account safe, since it opens your synced notes.",
        "Locked notes" to "If you choose a separate password for locked notes, we never receive it and can't reset it. If you forget it, those notes can't be recovered.",
        "Fair use" to "Don't use Notes to break the law, or to disrupt or get around the security of the service.",
        "Backups" to "We work to keep Notes reliable, but no app is free of faults. Export a backup from time to time if your notes matter to you.",
        "No warranty" to "Notes is provided as it is. As far as the law allows, we aren't responsible for lost data or other losses that come from using it.",
        "Ending things" to "You can stop at any time and delete your account and data in the app. We may update these terms, and will show the new ones here.",
    ), onBack,
)
