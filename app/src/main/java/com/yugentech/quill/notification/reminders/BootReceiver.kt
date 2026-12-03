package com.yugentech.quill.notification.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * A restart clears every alarm (and an app update can too); this books the daily reminders again
 * from [ReminderStore]. NudgeWorker needs nothing here: WorkManager keeps its own jobs.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val dailies = ReminderStore.allDaily(context)
        if (dailies.isEmpty()) return
        val scheduler = NotificationScheduler(context)
        dailies.forEach { daily ->
            scheduler.scheduleDailyReminder(daily.id, daily.hour, daily.minute, daily.title, daily.message)
        }
    }
}
