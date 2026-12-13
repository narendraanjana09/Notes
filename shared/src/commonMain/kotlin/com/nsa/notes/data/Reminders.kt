package com.nsa.notes.data

import androidx.compose.runtime.Composable
import kotlin.random.Random

/** Two gentle nudges a day, each at a random minute inside its window. */
object ReminderCopy {
    /** Window start/end in minutes after midnight: morning 8:00-10:30, evening 18:30-21:00. */
    fun window(slot: Int): IntRange = if (slot == 0) 480..630 else 1110..1260
    fun randomMinute(slot: Int): Int = Random.nextInt(window(slot).first, window(slot).last + 1)

    private val morning = listOf(
        "Good morning" to "What's one thing you want to get done today? Jot it down.",
        "Fresh start" to "Capture today's top three tasks before the day gets busy.",
        "Morning thought" to "Write down an idea while it's fresh.",
        "Plan your day" to "A two-minute note now saves an hour later.",
        "Rise and write" to "Start a quick to-do list for today.",
    )
    private val evening = listOf(
        "How was your day?" to "Write a line or two about it before you forget.",
        "Wrap up" to "Note down what's left for tomorrow.",
        "Evening check-in" to "Anything on your mind? Drop it into a note.",
        "Don't forget" to "Save that thing you want to remember tomorrow.",
        "Quick note?" to "Capture a win from today, big or small.",
    )
    /** First name of the signed-in user, set by the app so reminders can greet them. */
    var userName: String = ""
    private fun first() = userName.trim().substringBefore(' ')
    fun pick(slot: Int): Pair<String, String> {
        val (title, body) = (if (slot == 0) morning else evening).random()
        val n = first()
        if (n.isEmpty()) return title to body
        return if (title.endsWith("?")) title.dropLast(1) + ", $n?" to body else "$title, $n" to body
    }
}

interface ReminderController {
    /** Asks for notification permission if needed, then schedules; [onResult] says whether reminders are on. */
    fun enable(onResult: (Boolean) -> Unit)
    fun disable()
}

@Composable
expect fun rememberReminderController(): ReminderController
