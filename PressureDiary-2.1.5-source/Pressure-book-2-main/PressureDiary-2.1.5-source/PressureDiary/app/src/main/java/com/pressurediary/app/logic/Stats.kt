package com.pressurediary.app.logic

import com.pressurediary.app.HeadacheEntry
import com.pressurediary.app.PressureEntry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

enum class Period(val title: String, val days: Long) {
    WEEK("Неделя", 7), MONTH("Месяц", 30), YEAR("Год", 365), ALL("Всё", 0), CUSTOM("Даты", 0)
}

data class Summary(val count: Int, val average: Int, val min: Int, val max: Int)

object Stats {
    fun day(time: Long, zone: ZoneId): Long = Instant.ofEpochMilli(time).atZone(zone).toLocalDate().toEpochDay()

    private fun startOfDay(day: Long, zone: ZoneId): Long = LocalDate.ofEpochDay(day).atStartOfDay(zone).toInstant().toEpochMilli()

    /** Границы периода включительно. fromDay и toDay нужны только для CUSTOM и могут идти в любом порядке. */
    fun range(period: Period, now: Long, zone: ZoneId, fromDay: Long, toDay: Long): LongRange {
        val today = day(now, zone)
        return when (period) {
            Period.ALL -> Long.MIN_VALUE..Long.MAX_VALUE
            Period.CUSTOM -> startOfDay(minOf(fromDay, toDay), zone)..(startOfDay(maxOf(fromDay, toDay) + 1, zone) - 1)
            else -> startOfDay(today - period.days + 1, zone)..(startOfDay(today + 1, zone) - 1)
        }
    }

    fun summary(values: List<Int>): Summary? =
        if (values.isEmpty()) null else Summary(values.size, values.average().roundToInt(), values.minOf { it }, values.maxOf { it })

    fun nearest(time: Long, pressures: List<PressureEntry>, maxDistance: Long): PressureEntry? =
        pressures.filter { abs(it.time - time) <= maxDistance }.minByOrNull { abs(it.time - time) }

    /** Явно связанное измерение, а если связи нет — ближайшее в пределах шести часов. */
    fun related(headache: HeadacheEntry, pressures: List<PressureEntry>): PressureEntry? =
        pressures.firstOrNull { it.id == headache.pressureId } ?: nearest(headache.time, pressures, 6 * 3_600_000L)

    /** Измерения в дни с головной болью (first) и в остальные дни (second). */
    fun splitByHeadacheDays(pressures: List<PressureEntry>, headaches: List<HeadacheEntry>, zone: ZoneId): Pair<List<PressureEntry>, List<PressureEntry>> {
        val days = headaches.map { day(it.time, zone) }.toSet()
        return pressures.partition { day(it.time, zone) in days }
    }
}
