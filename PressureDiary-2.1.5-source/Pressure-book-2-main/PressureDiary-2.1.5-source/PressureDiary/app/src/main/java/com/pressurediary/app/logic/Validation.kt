package com.pressurediary.app.logic

/** Проверка ввода: отсекает только опечатки, медицинской оценки не даёт. */
object Validation {
    val SYSTOLIC = 40..300
    val DIASTOLIC = 20..200
    val PULSE = 20..300
    private const val CLOCK_TOLERANCE_MS = 5 * 60_000L

    /** Возвращает текст ошибки или null, если запись можно сохранить. */
    fun pressureError(systolic: String, diastolic: String, pulse: String, time: Long, now: Long): String? {
        val s = systolic.trim().toIntOrNull() ?: return "Введите систолическое давление"
        val d = diastolic.trim().toIntOrNull() ?: return "Введите диастолическое давление"
        val p = pulse.trim().toIntOrNull() ?: return "Введите пульс"
        if (s !in SYSTOLIC) return "SYS: допустимо ${SYSTOLIC.first}–${SYSTOLIC.last}"
        if (d !in DIASTOLIC) return "DIA: допустимо ${DIASTOLIC.first}–${DIASTOLIC.last}"
        if (p !in PULSE) return "Пульс: допустимо ${PULSE.first}–${PULSE.last}"
        if (s <= d) return "SYS должно быть больше DIA — проверьте значения"
        if (time > now + CLOCK_TOLERANCE_MS) return "Дата измерения не может быть в будущем"
        return null
    }

    /** Пустое поле допустимо; заполненное должно быть числом в диапазоне. */
    fun optionalNumberError(label: String, text: String, range: ClosedFloatingPointRange<Double>): String? {
        if (text.isBlank()) return null
        val value = parseNumber(text) ?: return "$label: введите число"
        return if (value in range) null else "$label: допустимо ${range.start.toInt()}…${range.endInclusive.toInt()}"
    }

    fun parseNumber(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()
}
