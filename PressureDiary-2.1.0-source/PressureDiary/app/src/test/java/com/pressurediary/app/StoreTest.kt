package com.pressurediary.app

import com.pressurediary.app.data.DiaryStore
import com.pressurediary.app.data.KeyValue
import com.pressurediary.app.data.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class MemoryKeyValue : KeyValue {
    val values = mutableMapOf<String, String>()
    override fun get(key: String) = values[key]
    override fun put(key: String, value: String) {
        values[key] = value
    }
}

class StoreTest {
    private val storage = MemoryKeyValue()
    private val store = DiaryStore(storage)

    @Test fun readsRecordsOfFirstVersion() {
        storage.values["pressures"] = """[{"id":1,"s":120,"d":80,"p":70,"t":1000,"n":"x"}]"""
        assertEquals(listOf(PressureEntry(1, 120, 80, 70, 1000, "x")), store.pressures())
        assertFalse(store.damaged)
    }

    @Test fun wellbeingFieldsRoundTripWithoutChangingLegacyRecords() {
        storage.values["pressures"] = """[{"id":7,"s":118,"d":76,"p":68,"t":2000,"n":"legacy"}]"""
        val legacy = store.pressures().single()
        assertEquals(null, legacy.wellbeing)
        assertEquals(emptyList<String>(), legacy.wellbeingTags)
        val updated = legacy.copy(wellbeing = 4, wellbeingTags = listOf("Усталость", "Стресс"))
        store.savePressure(updated)
        val reopened = DiaryStore(storage).pressures().single()
        assertEquals(4, reopened.wellbeing)
        assertEquals(listOf("Усталость", "Стресс"), reopened.wellbeingTags)
        assertEquals("legacy", reopened.note)
    }

    @Test fun editReplacesAndDeleteRemoves() {
        store.savePressure(PressureEntry(1, 120, 80, 70, 1000, ""))
        store.savePressure(PressureEntry(2, 130, 85, 75, 2000, ""))
        store.savePressure(PressureEntry(1, 121, 81, 71, 3000, "edited"))
        assertEquals(listOf(1L, 2L), store.pressures().map { it.id })
        assertEquals(121, store.pressures().first().systolic)
        store.deletePressure(1)
        assertEquals(listOf(2L), store.pressures().map { it.id })
    }

    @Test fun damagedDataIsCopiedBeforeOverwrite() {
        storage.values["pressures"] = "not json"
        store.savePressure(PressureEntry(1, 120, 80, 70, 1000, ""))
        assertTrue(store.damaged)
        assertEquals("not json", storage.values["pressures_damaged_0"])
        assertEquals(1, store.pressures().size)
    }

    @Test fun oneBadRecordDoesNotHideTheRest() {
        storage.values["pressures"] = """[{"id":1},{"id":2,"s":120,"d":80,"p":70,"t":1000}]"""
        assertEquals(listOf(2L), store.pressures().map { it.id })
        assertTrue(store.damaged)
    }

    @Test fun themeAndRemindersSurviveReopening() {
        val settings = SettingsStore(storage)
        assertEquals(ThemeMode.SYSTEM, settings.themeMode())
        settings.setThemeMode(ThemeMode.DARK)
        settings.saveReminder(Reminder(settings.nextReminderId(), 21, 0, true))
        settings.saveReminder(Reminder(settings.nextReminderId(), 8, 0, false))
        val reopened = SettingsStore(storage)
        assertEquals(ThemeMode.DARK, reopened.themeMode())
        assertEquals(listOf(Reminder(2, 8, 0, false), Reminder(1, 21, 0, true)), reopened.reminders())
        reopened.deleteReminder(1)
        assertEquals(listOf(2), reopened.reminders().map { it.id })
    }
}
