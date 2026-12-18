package com.pressurediary.app

import com.pressurediary.app.logic.Csv
import com.pressurediary.app.logic.DateTimes
import com.pressurediary.app.logic.Validation
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LogicTest {
    private val zone = ZoneId.of("Asia/Yekaterinburg")
    private fun at(text: String, z: ZoneId = zone) = LocalDateTime.parse(text).atZone(z).toInstant().toEpochMilli()

    @Test fun reminderLaterTodayStaysToday() =
        assertEquals(at("2026-12-12T21:00"), DateTimes.nextTrigger(21, 0, at("2026-12-12T14:00"), zone))

    @Test fun reminderAtThisVeryMomentMovesToTomorrow() =
        assertEquals(at("2026-12-13T14:00"), DateTimes.nextTrigger(14, 0, at("2026-12-12T14:00"), zone))

    @Test fun reminderCrossesYear() =
        assertEquals(at("2027-01-01T08:30"), DateTimes.nextTrigger(8, 30, at("2026-12-31T09:00"), zone))

    @Test fun reminderInDaylightSavingGapStillFires() {
        val berlin = ZoneId.of("Europe/Berlin")
        assertEquals(at("2026-03-29T03:30", berlin), DateTimes.nextTrigger(2, 30, at("2026-03-29T01:00", berlin), berlin))
    }

    @Test fun pickedDateKeepsLocalClock() {
        val original = at("2026-12-12T00:30")
        val picker = DateTimes.toPickerMillis(at("2026-12-01T23:00"), zone)
        assertEquals(at("2026-12-01T00:30"), DateTimes.withPickedDate(original, picker, zone))
    }

    @Test fun pickedDateKeepsClockWestOfUtc() {
        val west = ZoneId.of("America/Los_Angeles")
        val picker = DateTimes.toPickerMillis(at("2026-12-01T23:00", west), west)
        assertEquals(at("2026-12-01T22:15", west), DateTimes.withPickedDate(at("2026-12-12T22:15", west), picker, west))
    }

    @Test fun pickedTimeKeepsDate() =
        assertEquals(at("2026-12-12T07:05"), DateTimes.withPickedTime(at("2026-12-12T14:00"), 7, 5, zone))

    @Test fun validation() {
        val now = at("2026-12-12T14:00")
        assertNull(Validation.pressureError("120", "80", "70", now, now))
        assertNotNull(Validation.pressureError("", "80", "70", now, now))
        assertNotNull(Validation.pressureError("999", "80", "70", now, now))
        assertNotNull(Validation.pressureError("80", "120", "70", now, now))
        assertNotNull(Validation.pressureError("120", "80", "5", now, now))
        assertNotNull(Validation.pressureError("120", "80", "70", now + 3_600_000, now))
    }

    @Test fun csvEscaping() {
        assertEquals("plain", Csv.cell("plain"))
        assertEquals("\"a;b\"", Csv.cell("a;b"))
        assertEquals("\"say \"\"hi\"\"\"", Csv.cell("say \"hi\""))
        assertEquals("\"two\nlines\"", Csv.cell("two\nlines"))
        assertEquals("'=1+1", Csv.cell("=1+1"))
        assertEquals("a;;b\r\n", Csv.row("a", "", "b"))
    }
}
