package com.nsa.notes.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.util.Calendar

private const val CHANNEL = "daily_reminders"
private fun prefs(ctx: Context) = ctx.getSharedPreferences("reminders", Context.MODE_PRIVATE)

private fun hasPermission(ctx: Context) =
    Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun pending(ctx: Context, slot: Int): PendingIntent =
    PendingIntent.getBroadcast(ctx, 7100 + slot, Intent(ctx, ReminderReceiver::class.java).putExtra("slot", slot), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

/** Arms the next reminder of [slot] at a random time in its window (today if still ahead, else tomorrow). */
internal fun scheduleSlot(ctx: Context, slot: Int) {
    val now = System.currentTimeMillis()
    val cal = Calendar.getInstance().apply { set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
    fun at(dayOffset: Int): Long {
        val m = ReminderCopy.randomMinute(slot)
        return (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, dayOffset); set(Calendar.HOUR_OF_DAY, m / 60); set(Calendar.MINUTE, m % 60) }.timeInMillis
    }
    var t = at(0); if (t <= now + 60_000) t = at(1)
    val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pending(ctx, slot))
}

private fun slotOn(ctx: Context, slot: Int) = prefs(ctx).getBoolean("on", false) && prefs(ctx).getBoolean("slot$slot", true)

internal fun scheduleAll(ctx: Context) {
    val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    for (slot in 0..1) if (slotOn(ctx, slot)) scheduleSlot(ctx, slot) else am.cancel(pending(ctx, slot))
}

internal fun cancelAll(ctx: Context) {
    val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    am.cancel(pending(ctx, 0)); am.cancel(pending(ctx, 1))
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) { if (prefs(ctx).getBoolean("on", false)) scheduleAll(ctx); return }
        val slot = intent.getIntExtra("slot", 0)
        if (!slotOn(ctx, slot)) return
        scheduleSlot(ctx, slot) // always line up tomorrow's, at a new random time
        showReminder(ctx, slot)
    }
}

private const val TEST_SLOT = 2

private fun showReminder(ctx: Context, slot: Int) {
    if (!hasPermission(ctx)) return
    val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CHANNEL, "Daily reminders", NotificationManager.IMPORTANCE_DEFAULT))
    val (title, text) = if (slot == TEST_SLOT) ReminderCopy.test else ReminderCopy.pick(slot)
    val open = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
    val content = PendingIntent.getActivity(ctx, 7200 + slot, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    val n = NotificationCompat.Builder(ctx, CHANNEL)
        .setSmallIcon(ctx.resources.getIdentifier("ic_stat_notes", "drawable", ctx.packageName).takeIf { it != 0 } ?: ctx.applicationInfo.icon).setContentTitle(title).setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(content).build()
    nm.notify(7300 + slot, n)
}

@Composable
actual fun rememberReminderController(): ReminderController {
    val ctx = AndroidContext.app
    val pendingResult = remember { arrayOfNulls<(Boolean) -> Unit>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val cb = pendingResult[0]; pendingResult[0] = null
        cb?.invoke(granted)
    }
    return remember {
        object : ReminderController {
            private fun withPermission(then: (Boolean) -> Unit) {
                if (hasPermission(ctx)) then(true) else { pendingResult[0] = then; launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            }
            override fun enable(morning: Boolean, evening: Boolean, onResult: (Boolean) -> Unit) = withPermission { ok ->
                if (ok) { prefs(ctx).edit().putBoolean("on", true).putBoolean("slot0", morning).putBoolean("slot1", evening).apply(); scheduleAll(ctx) }
                onResult(ok)
            }
            override fun disable() { prefs(ctx).edit().putBoolean("on", false).apply(); cancelAll(ctx) }
            override fun test(onResult: (Boolean) -> Unit) = withPermission { ok ->
                if (ok) showReminder(ctx, TEST_SLOT)
                onResult(ok)
            }
        }
    }
}
