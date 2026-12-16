package com.pressurediary.app.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.pressurediary.app.MainActivity
import com.pressurediary.app.MedicineEntry
import com.pressurediary.app.R
import com.pressurediary.app.logic.Doses

object Notifications {
    private const val CHANNEL = "diary_reminders"
    private const val MEDICINE_CHANNEL = "medicine_reminders"

    fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val measure = NotificationChannel(CHANNEL, "Напоминания об измерении", NotificationManager.IMPORTANCE_DEFAULT)
        val medicine = NotificationChannel(MEDICINE_CHANNEL, "Напоминания о лекарствах", NotificationManager.IMPORTANCE_HIGH)
        manager.createNotificationChannel(measure)
        manager.createNotificationChannel(medicine)
    }

    /** false, если уведомления выключены для приложения или для одного из каналов. */
    fun enabled(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            listOf(CHANNEL, MEDICINE_CHANNEL).none { manager.getNotificationChannel(it)?.importance == NotificationManager.IMPORTANCE_NONE }
    }

    private fun builder(context: Context, channel: String, text: String): NotificationCompat.Builder {
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Pressure Diary")
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
    }

    private fun post(context: Context, tag: String, id: Int, builder: NotificationCompat.Builder) {
        try {
            context.getSystemService(NotificationManager::class.java).notify(tag, id, builder.build())
        } catch (e: SecurityException) {
            // Разрешение отозвали между проверкой и показом.
        }
    }

    fun showMeasurement(context: Context, id: Int, text: String) {
        createChannel(context)
        post(context, "measure", id, builder(context, CHANNEL, text))
    }

    private fun medicineTag(medicineId: Long, minute: Int) = "medicine-$medicineId-$minute"

    fun showMedicine(context: Context, medicine: MedicineEntry, minute: Int, day: Long) {
        createChannel(context)
        val taken = Intent(context, IntakeReceiver::class.java)
            .setData(Uri.parse("pressurediary://intake/${medicine.id}/$day/$minute"))
            .putExtra(ReminderScheduler.EXTRA_MEDICINE, medicine.id)
            .putExtra(ReminderScheduler.EXTRA_MINUTE, minute)
            .putExtra(ReminderScheduler.EXTRA_DAY, day)
        val action = PendingIntent.getBroadcast(context, 0, taken, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val text = listOf("${Doses.format(minute)} — ${medicine.name}", medicine.dose).filter { it.isNotBlank() }.joinToString(", ")
        post(
            context, medicineTag(medicine.id, minute), 1,
            builder(context, MEDICINE_CHANNEL, text)
                // На заблокированном экране название лекарства скрыто.
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .addAction(R.drawable.ic_notification, "Принял(а)", action),
        )
    }

    fun cancelMedicine(context: Context, medicineId: Long, minute: Int) =
        context.getSystemService(NotificationManager::class.java).cancel(medicineTag(medicineId, minute), 1)
}
