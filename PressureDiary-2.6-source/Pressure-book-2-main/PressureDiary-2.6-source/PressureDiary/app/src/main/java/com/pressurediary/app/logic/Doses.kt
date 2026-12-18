package com.pressurediary.app.logic

import com.pressurediary.app.Intake
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

object Doses {
    fun format(minute: Int): String = String.format(Locale.ROOT, "%02d:%02d", minute / 60, minute % 60)

    fun find(intakes: List<Intake>, medicineId: Long, day: Long, plannedMinute: Int): Intake? =
        intakes.firstOrNull { it.medicineId == medicineId && it.day == day && it.plannedMinute == plannedMinute }

    /** Дата приёма для сработавшего будильника: задержка через полночь относит его ко вчерашнему дню. */
    fun dayOfAlarm(minute: Int, now: Long, zone: ZoneId): Long {
        val local = Instant.ofEpochMilli(now).atZone(zone)
        val today = local.toLocalDate().toEpochDay()
        return if (minute > local.hour * 60 + local.minute + 1) today - 1 else today
    }
}
