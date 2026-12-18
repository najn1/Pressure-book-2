package com.pressurediary.app

import com.pressurediary.app.logic.MeterParser
import com.pressurediary.app.logic.MeterReading
import com.pressurediary.app.logic.WellbeingScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeterParserTest {
    @Test fun readsThreeLinesInDisplayOrder() =
        assertEquals(MeterReading(128, 82, 71), MeterParser.parse("128\n82\n71"))

    @Test fun readsLabels() =
        assertEquals(MeterReading(135, 85, 64), MeterParser.parse("SYS 135\nDIA 85\nPULSE 64"))

    @Test fun labelsWinOverOrder() =
        assertEquals(MeterReading(140, 90, 70), MeterParser.parse("70\nSYS: 140\nDIA: 90\nPUL 70"))

    @Test fun ignoresDateAndYear() {
        val reading = MeterParser.parse("12.05.2026 08:30\n118\n76\n68")
        assertEquals(118, reading.systolic)
        assertEquals(76, reading.diastolic)
        assertEquals(68, reading.pulse)
    }

    @Test fun emptyTextGivesEmptyReading() = assertTrue(MeterParser.parse("нет цифр").isEmpty)

    @Test fun diastolicNeverReachesSystolic() = assertNull(MeterParser.parse("SYS 90 DIA 120").diastolic)

    @Test fun encodeRoundTrip() {
        val reading = MeterReading(120, null, 70)
        assertEquals(reading, MeterReading.decode(reading.encode()))
    }

    @Test fun wellbeingScaleKeepsOldValuesReadable() {
        assertEquals("😞", WellbeingScale.emoji(1))
        assertEquals("😄", WellbeingScale.emoji(5))
        assertEquals("😄", WellbeingScale.emoji(9))
        assertEquals(1, WellbeingScale.clamp(0))
        assertEquals("Нормальное", WellbeingScale.label(3))
    }
}
