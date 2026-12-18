package com.pressurediary.app.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.pressurediary.app.MedicineEntry
import com.pressurediary.app.Reminder
import com.pressurediary.app.data.DiaryStore
import com.pressurediary.app.data.PreferencesKeyValue
import com.pressurediary.app.data.SettingsStore
import com.pressurediary.app.logic.DateTimes
import java.time.ZoneId

class ReminderScheduler(context: Context) {
    private val app = context.applicationContext
    private val alarms = app.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

    fun apply(reminder: Reminder, after: Long = System.currentTimeMillis()) {
        if (!reminder.enabled) {
            cancel(reminder.id)
            return
        }
        set(DateTimes.nextTrigger(reminder.hour, reminder.minute, after, ZoneId.systemDefault()), measurementIntent(reminder.id))
    }

    fun cancel(id: Int) = alarms.cancel(measurementIntent(id))

    fun apply(medicine: MedicineEntry, minute: Int, after: Long = System.currentTimeMillis()) {
        if (!medicine.remind) return
        set(DateTimes.nextTrigger(minute / 60, minute % 60, after, ZoneId.systemDefault()), medicineIntent(medicine.id, minute))
    }

    /** Снимает будильники старой версии препарата и ставит новые. */
    fun replace(old: MedicineEntry?, new: MedicineEntry?) {
        old?.times?.forEach { alarms.cancel(medicineIntent(old.id, it)) }
        new?.times?.forEach { apply(new, it) }
    }

    fun rescheduleAll() {
        SettingsStore(PreferencesKeyValue(app, SettingsStore.NAME)).reminders().forEach { apply(it) }
        DiaryStore(PreferencesKeyValue(app, DiaryStore.NAME)).medicines().forEach { replace(it, it) }
    }

    fun cancelAll() {
        SettingsStore(PreferencesKeyValue(app, SettingsStore.NAME)).reminders().forEach { cancel(it.id) }
        DiaryStore(PreferencesKeyValue(app, DiaryStore.NAME)).medicines().forEach { replace(it, null) }
    }

    private fun set(at: Long, intent: PendingIntent) {
        if (canScheduleExact()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
                return
            } catch (e: SecurityException) {
                // Разрешение отозвано: ставим неточный будильник.
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }

    private fun measurementIntent(id: Int): PendingIntent = PendingIntent.getBroadcast(
        app, id,
        Intent(app, ReminderReceiver::class.java).putExtra(EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun medicineIntent(medicineId: Long, minute: Int): PendingIntent = PendingIntent.getBroadcast(
        app, 0,
        Intent(app, ReminderReceiver::class.java)
            .setData(Uri.parse("pressurediary://medicine/$medicineId/$minute"))
            .putExtra(EXTRA_MEDICINE, medicineId)
            .putExtra(EXTRA_MINUTE, minute),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val EXTRA_ID = "reminder_id"
        const val EXTRA_MEDICINE = "medicine_id"
        const val EXTRA_MINUTE = "minute"
        const val EXTRA_DAY = "day"
    }
}
