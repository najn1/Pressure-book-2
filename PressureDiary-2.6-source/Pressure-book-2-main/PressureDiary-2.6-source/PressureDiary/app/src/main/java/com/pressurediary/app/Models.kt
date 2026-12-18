package com.pressurediary.app

data class PressureEntry(val id: Long, val systolic: Int, val diastolic: Int, val pulse: Int, val time: Long, val note: String, val wellbeing: Int? = null, val wellbeingTags: List<String> = emptyList())

/** pressureId — связанное измерение давления, 0 — связи нет. */
data class HeadacheEntry(val id: Long, val intensity: Int, val duration: String, val location: String, val symptoms: String, val triggers: String, val weather: String, val note: String, val time: Long, val pressureId: Long = 0)

/** times — время приёма в минутах от начала суток. */
data class MedicineEntry(val id: Long, val name: String, val dose: String, val schedule: String, val note: String, val times: List<Int> = emptyList(), val remind: Boolean = false)

/**
 * Отметка о приёме. Название и дозировка копируются, чтобы история не менялась после правки препарата.
 * day — дата запланированного приёма (LocalDate.toEpochDay), plannedMinute = -1 для приёма вне расписания.
 */
data class Intake(val id: Long, val medicineId: Long, val name: String, val dose: String, val time: Long, val day: Long, val plannedMinute: Int, val taken: Boolean)

data class WeatherEntry(val id: Long, val time: Long, val temperature: Double?, val pressureMmHg: Double?, val humidity: Int?, val condition: String, val change: String, val note: String, val automatic: Boolean)

data class Reminder(val id: Int, val hour: Int, val minute: Int, val enabled: Boolean)

enum class ThemeMode { SYSTEM, LIGHT, DARK, MIDNIGHT_BLUE, WARM_BEIGE }
