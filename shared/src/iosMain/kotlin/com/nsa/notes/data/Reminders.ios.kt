package com.nsa.notes.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
import platform.Foundation.dateByAddingTimeInterval
import platform.Foundation.timeIntervalSince1970
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** iOS can't re-randomise a repeating trigger, so the next two weeks are scheduled up front and refreshed on every launch. */
private fun scheduleFortnight() {
    val center = UNUserNotificationCenter.currentNotificationCenter()
    center.removeAllPendingNotificationRequests()
    val cal = NSCalendar.currentCalendar
    val now = NSDate()
    for (day in 0 until 14) for (slot in 0..1) {
        val minute = ReminderCopy.randomMinute(slot)
        val date = now.dateByAddingTimeInterval(day * 86400.0)
        val parts = cal.components(NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay, fromDate = date)
        val dc = NSDateComponents().apply { year = parts.year; month = parts.month; setDay(parts.day); hour = (minute / 60).toLong(); setMinute((minute % 60).toLong()) }
        val target = cal.dateFromComponents(dc) ?: continue
        if (target.timeIntervalSince1970 - now.timeIntervalSince1970 < 60) continue
        val (title, body) = ReminderCopy.pick(slot)
        val content = UNMutableNotificationContent().apply { setTitle(title); setBody(body); setSound(UNNotificationSound.defaultSound) }
        val trigger = UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(dc, repeats = false)
        center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier("reminder-$day-$slot", content, trigger), withCompletionHandler = null)
    }
}

@Composable
actual fun rememberReminderController(): ReminderController = remember {
    object : ReminderController {
        override fun enable(onResult: (Boolean) -> Unit) {
            val center = UNUserNotificationCenter.currentNotificationCenter()
            center.getNotificationSettingsWithCompletionHandler { settings ->
                val st = settings?.authorizationStatus
                if (st == UNAuthorizationStatusAuthorized || st == UNAuthorizationStatusProvisional) {
                    scheduleFortnight(); dispatch_async(dispatch_get_main_queue()) { onResult(true) }
                } else {
                    center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge) { granted, _ ->
                        if (granted) scheduleFortnight()
                        dispatch_async(dispatch_get_main_queue()) { onResult(granted) }
                    }
                }
            }
        }
        override fun disable() { UNUserNotificationCenter.currentNotificationCenter().removeAllPendingNotificationRequests() }
    }
}
