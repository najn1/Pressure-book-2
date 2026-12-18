package com.pressurediary.app

import com.pressurediary.app.data.Backup
import com.pressurediary.app.data.DiaryStore
import com.pressurediary.app.data.KeyValue
import com.pressurediary.app.data.SettingsStore
import com.pressurediary.app.logic.Doses
import com.pressurediary.app.logic.Period
import com.pressurediary.app.logic.Stats
import com.pressurediary.app.logic.Tags
import com.pressurediary.app.logic.Validation
import com.pressurediary.app.weather.OpenMeteo
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private class Memory : KeyValue {
    val values = mutableMapOf<String, String>()
    override fun get(key: String) = values[key]
    override fun put(key: String, value: String) {
        values[key] = value
    }
}

class FeatureTest {
    private val zone = ZoneId.of("Asia/Yekaterinburg")
    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
    private fun day(text: String) = LocalDate.parse(text).toEpochDay()
    private fun pressure(id: Long, time: Long) = PressureEntry(id, 120, 80, 70, time, "")

    @Test fun weekCoversSevenCalendarDays() {
        val range = Stats.range(Period.WEEK, at("2026-12-12T14:00"), zone, 0, 0)
        assertTrue(at("2026-12-06T00:00") in range)
        assertTrue(at("2026-12-12T23:59") in range)
        assertTrue(at("2026-12-05T23:59") !in range)
    }

    @Test fun customRangeAcceptsReversedDates() {
        val range = Stats.range(Period.CUSTOM, 0, zone, day("2026-12-10"), day("2026-12-01"))
        assertTrue(at("2026-12-01T00:00") in range)
        assertTrue(at("2026-12-10T23:59") in range)
        assertTrue(at("2026-12-11T00:00") !in range)
    }

    @Test fun summaryAndHeadacheSplit() {
        assertNull(Stats.summary(emptyList()))
        assertEquals(125, Stats.summary(listOf(120, 130))!!.average)
        val a = pressure(1, at("2026-12-01T09:00"))
        val b = pressure(2, at("2026-12-02T09:00"))
        val headache = HeadacheEntry(1, 5, "", "", "", "", "", "", at("2026-12-01T20:00"))
        val split = Stats.splitByHeadacheDays(listOf(a, b), listOf(headache), zone)
        assertEquals(listOf(a), split.first)
        assertEquals(listOf(b), split.second)
    }

    @Test fun relatedPrefersExplicitLink() {
        val near = pressure(1, at("2026-12-01T12:00"))
        val far = pressure(2, at("2026-11-01T12:00"))
        val headache = HeadacheEntry(1, 5, "", "", "", "", "", "", at("2026-12-01T13:00"))
        assertEquals(near, Stats.related(headache, listOf(near, far)))
        assertEquals(far, Stats.related(headache.copy(pressureId = 2), listOf(near, far)))
        assertNull(Stats.related(headache, listOf(far)))
    }

    @Test fun lateAlarmBelongsToPreviousDay() {
        assertEquals(day("2026-12-11"), Doses.dayOfAlarm(23 * 60 + 59, at("2026-12-12T00:10"), zone))
        assertEquals(day("2026-12-12"), Doses.dayOfAlarm(9 * 60, at("2026-12-12T09:00"), zone))
    }

    @Test fun oneMarkPerPlannedDose() {
        val store = DiaryStore(Memory())
        store.saveIntake(Intake(1, 7, "A", "", 10, 100, 480, true))
        store.saveIntake(Intake(2, 7, "A", "", 20, 100, 480, false))
        store.saveIntake(Intake(3, 7, "A", "", 30, 100, -1, true))
        store.saveIntake(Intake(4, 7, "A", "", 40, 100, -1, true))
        assertEquals(listOf(4L, 3L, 2L), store.intakes().map { it.id })
    }

    @Test fun headacheMedicineAndWeatherRoundTrip() {
        val store = DiaryStore(Memory())
        val headache = HeadacheEntry(1, 7, "2 ч", "Лоб", "s", "t", "w", "n", 5, 9)
        val medicine = MedicineEntry(2, "A", "1", "s", "n", listOf(480, 1200), true)
        val weather = WeatherEntry(3, 6, -12.5, 745.5, 80, "Снег", "c", "n", true)
        val empty = WeatherEntry(4, 5, null, null, null, "Ясно", "", "", false)
        store.saveHeadache(headache)
        store.saveMedicine(medicine)
        store.saveWeather(weather)
        store.saveWeather(empty)
        assertEquals(listOf(headache), store.headaches())
        assertEquals(listOf(medicine), store.medicines())
        assertEquals(listOf(weather, empty), store.weather())
    }

    @Test fun oldMedicineRecordHasNoSchedule() {
        val storage = Memory()
        storage.values["medicines"] = """[{"id":1,"name":"A","dose":"1","schedule":"утром","note":""}]"""
        assertEquals(MedicineEntry(1, "A", "1", "утром", ""), DiaryStore(storage).medicines().single())
    }

    @Test fun backupRestoresEverything() {
        val diary = Memory()
        val settings = Memory()
        DiaryStore(diary).savePressure(pressure(1, 10))
        SettingsStore(settings).saveReminder(Reminder(1, 9, 0, true))
        val text = Backup.create(diary, settings, 1)
        val newDiary = Memory()
        val newSettings = Memory()
        DiaryStore(newDiary).savePressure(pressure(2, 20))
        Backup.apply(Backup.parse(text), newDiary, newSettings)
        assertEquals(listOf(1L), DiaryStore(newDiary).pressures().map { it.id })
        assertEquals(listOf(Reminder(1, 9, 0, true)), SettingsStore(newSettings).reminders())
    }

    @Test fun badBackupIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { Backup.parse("hello") }
        assertThrows(IllegalArgumentException::class.java) { Backup.parse("""{"a":1}""") }
        val diary = Memory()
        diary.values["pressures"] = "broken"
        val text = Backup.create(diary, Memory(), 1)
        assertThrows(IllegalArgumentException::class.java) { Backup.parse(text) }
    }

    @Test fun tagsToggle() {
        assertEquals("Лоб, Виски", Tags.toggle("Лоб", "Виски"))
        assertEquals("Виски", Tags.toggle("Лоб, Виски", "Лоб"))
        assertEquals("своё, Лоб", Tags.toggle("своё", "Лоб"))
    }

    @Test fun optionalNumbers() {
        assertNull(Validation.optionalNumberError("t", "", -90.0..60.0))
        assertNull(Validation.optionalNumberError("t", "-12,5", -90.0..60.0))
        assertNotNull(Validation.optionalNumberError("t", "abc", -90.0..60.0))
        assertNotNull(Validation.optionalNumberError("h", "101", 0.0..100.0))
    }

    @Test fun weatherResponseIsConverted() {
        val json = """{"current":{"time":100000,"temperature_2m":-5.5,"relative_humidity_2m":81,"surface_pressure":1000.0,"weather_code":71},
            "hourly":{"time":[13600,89200],"surface_pressure":[996.0,1001.0]}}"""
        val entry = OpenMeteo.parse(json, 7)
        assertEquals(750.1, entry.pressureMmHg!!, 0.01)
        assertEquals("Снег", entry.condition)
        assertEquals("Давление за 3 ч -1, за 24 ч +3 мм рт. ст.", entry.change)
    }
}
