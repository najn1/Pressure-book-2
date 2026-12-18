package com.pressurediary.app.data

import com.pressurediary.app.Reminder
import com.pressurediary.app.ThemeMode
import org.json.JSONObject

class SettingsStore(private val storage: KeyValue) {
    private val reminderList = JsonList(storage, "reminders",
        decode = { Reminder(it.getInt("id"), it.getInt("h"), it.getInt("m"), it.getBoolean("on")).also { r -> require(r.hour in 0..23 && r.minute in 0..59) } },
        encode = { JSONObject().put("id", it.id).put("h", it.hour).put("m", it.minute).put("on", it.enabled) })

    val damaged: Boolean get() = reminderList.damaged

    fun themeMode(): ThemeMode = ThemeMode.values().firstOrNull { it.name == storage.get("theme") } ?: ThemeMode.SYSTEM
    fun setThemeMode(mode: ThemeMode) = storage.put("theme", mode.name)

    fun reminders(): List<Reminder> = reminderList.load().sortedBy { it.hour * 60 + it.minute }
    fun saveReminder(reminder: Reminder) = reminderList.save(reminderList.load().filter { it.id != reminder.id } + reminder)
    fun deleteReminder(id: Int) = reminderList.save(reminderList.load().filter { it.id != id })
    fun nextReminderId(): Int = (reminderList.load().maxOfOrNull { it.id } ?: 0) + 1

    companion object {
        const val NAME = "pressure_diary_settings"
        val KEYS = listOf("reminders", "theme")
    }
}
