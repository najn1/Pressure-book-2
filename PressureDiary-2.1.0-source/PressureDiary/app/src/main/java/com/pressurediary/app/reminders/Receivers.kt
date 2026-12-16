package com.pressurediary.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.pressurediary.app.Intake
import com.pressurediary.app.data.DiaryStore
import com.pressurediary.app.data.PreferencesKeyValue
import com.pressurediary.app.data.SettingsStore
import com.pressurediary.app.logic.Doses
import java.time.ZoneId

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scheduler = ReminderScheduler(context)
        // Запас в минуту не даёт поставить повтор на ту же самую минуту.
        val after = System.currentTimeMillis() + 60_000
        val medicineId = intent.getLongExtra(ReminderScheduler.EXTRA_MEDICINE, 0)
        if (medicineId != 0L) {
            val minute = intent.getIntExtra(ReminderScheduler.EXTRA_MINUTE, -1)
            val diary = DiaryStore(PreferencesKeyValue(context, DiaryStore.NAME))
            val medicine = diary.medicines().firstOrNull { it.id == medicineId && it.remind && minute in it.times } ?: return
            val day = Doses.dayOfAlarm(minute, System.currentTimeMillis(), ZoneId.systemDefault())
            if (Doses.find(diary.intakes(), medicine.id, day, minute) == null) {
                Notifications.showMedicine(context, medicine, minute, day)
            }
            scheduler.apply(medicine, minute, after)
        } else {
            val id = intent.getIntExtra(ReminderScheduler.EXTRA_ID, -1)
            val settings = SettingsStore(PreferencesKeyValue(context, SettingsStore.NAME))
            val reminder = settings.reminders().firstOrNull { it.id == id && it.enabled } ?: return
            Notifications.showMeasurement(context, reminder.id, "Пора измерить давление и записать результат")
            scheduler.apply(reminder, after)
        }
    }
}

/** Кнопка «Принял(а)» в уведомлении. */
class IntakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val medicineId = intent.getLongExtra(ReminderScheduler.EXTRA_MEDICINE, 0)
        val minute = intent.getIntExtra(ReminderScheduler.EXTRA_MINUTE, -1)
        val day = intent.getLongExtra(ReminderScheduler.EXTRA_DAY, 0)
        val diary = DiaryStore(PreferencesKeyValue(context, DiaryStore.NAME))
        val medicine = diary.medicines().firstOrNull { it.id == medicineId }
        if (medicine != null && Doses.find(diary.intakes(), medicineId, day, minute) == null) {
            val now = System.currentTimeMillis()
            diary.saveIntake(Intake(now, medicine.id, medicine.name, medicine.dose, now, day, minute, true))
        }
        Notifications.cancelMedicine(context, medicineId, minute)
    }
}

/** Восстанавливает будильники после перезагрузки, обновления и смены времени. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            -> ReminderScheduler(context).rescheduleAll()
        }
    }
}
