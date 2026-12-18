package com.pressurediary.app.logic

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

object DateTimes {
    /** Material DatePicker работает с полуночью по UTC, записи хранятся в местном времени. */
    fun toPickerMillis(time: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(time).atZone(zone).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    fun withPickedDate(time: Long, pickerMillis: Long, zone: ZoneId): Long {
        val date: LocalDate = Instant.ofEpochMilli(pickerMillis).atZone(ZoneOffset.UTC).toLocalDate()
        val clock = Instant.ofEpochMilli(time).atZone(zone).toLocalTime()
        return ZonedDateTime.of(date, clock, zone).toInstant().toEpochMilli()
    }

    fun withPickedTime(time: Long, hour: Int, minute: Int, zone: ZoneId): Long {
        val date = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
        return ZonedDateTime.of(date, LocalTime.of(hour, minute), zone).toInstant().toEpochMilli()
    }

    /** Ближайшее срабатывание hour:minute строго после now. Переходы на летнее время разрешает java.time. */
    fun nextTrigger(hour: Int, minute: Int, now: Long, zone: ZoneId): Long {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val clock = LocalTime.of(hour, minute)
        val candidate = ZonedDateTime.of(today, clock, zone).toInstant().toEpochMilli()
        return if (candidate > now) candidate
        else ZonedDateTime.of(today.plusDays(1), clock, zone).toInstant().toEpochMilli()
    }
}
