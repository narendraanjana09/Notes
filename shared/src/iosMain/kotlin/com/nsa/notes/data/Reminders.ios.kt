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
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptionSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** iOS can't re-randomise a repeating trigger, so the next two weeks are scheduled up front and refreshed on every launch. */
private fun scheduleFortnight(slots: List<Int>) {
    val center = UNUserNotificationCenter.currentNotificationCenter()
    center.removeAllPendingNotificationRequests()
    val cal = NSCalendar.currentCalendar
    val now = NSDate()
    for (day in 0 until 14) for (slot in slots) {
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

/** Without this iOS keeps a notification silent while the app itself is open, and a test reminder would show nothing. */
private class ShowWhileOpen : NSObject(), UNUserNotificationCenterDelegateProtocol {
    override fun userNotificationCenter(center: UNUserNotificationCenter, willPresentNotification: UNNotification, withCompletionHandler: (ULong) -> Unit) =
        withCompletionHandler(UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList or UNNotificationPresentationOptionSound)
}

private val showWhileOpen = ShowWhileOpen()   // the center keeps no strong reference

private fun onMain(block: () -> Unit) = dispatch_async(dispatch_get_main_queue(), block)

@Composable
actual fun rememberReminderController(): ReminderController = remember {
    val center = UNUserNotificationCenter.currentNotificationCenter()
    center.delegate = showWhileOpen
    object : ReminderController {
        private fun withPermission(then: (Boolean) -> Unit) = center.getNotificationSettingsWithCompletionHandler { settings ->
            val st = settings?.authorizationStatus
            if (st == UNAuthorizationStatusAuthorized || st == UNAuthorizationStatusProvisional) onMain { then(true) }
            else center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge) { granted, _ -> onMain { then(granted) } }
        }
        override fun enable(morning: Boolean, evening: Boolean, onResult: (Boolean) -> Unit) = withPermission { ok ->
            if (ok) scheduleFortnight(listOfNotNull(0.takeIf { morning }, 1.takeIf { evening }))
            onResult(ok)
        }
        override fun disable() { center.removeAllPendingNotificationRequests() }
        override fun test(onResult: (Boolean) -> Unit) = withPermission { ok ->
            if (ok) {
                val (title, body) = ReminderCopy.test
                val content = UNMutableNotificationContent().apply { setTitle(title); setBody(body); setSound(UNNotificationSound.defaultSound) }
                center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier("reminder-test", content, UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(1.0, repeats = false)), withCompletionHandler = null)
            }
            onResult(ok)
        }
    }
}
