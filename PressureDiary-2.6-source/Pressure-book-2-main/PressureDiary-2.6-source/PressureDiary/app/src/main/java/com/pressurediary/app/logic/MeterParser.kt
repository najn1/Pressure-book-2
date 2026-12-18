package com.pressurediary.app.logic

/** Черновик показаний тонометра. Любое значение может быть null, если распознать его не удалось. */
data class MeterReading(val systolic: Int?, val diastolic: Int?, val pulse: Int?) {
    val isEmpty: Boolean get() = systolic == null && diastolic == null && pulse == null
    val isComplete: Boolean get() = systolic != null && diastolic != null && pulse != null

    /** Строка для rememberSaveable: переживает поворот экрана. */
    fun encode(): String = "${systolic ?: ""}/${diastolic ?: ""}/${pulse ?: ""}"

    companion object {
        fun decode(text: String): MeterReading? {
            val parts = text.split('/')
            if (parts.size != 3) return null
            return MeterReading(parts[0].toIntOrNull(), parts[1].toIntOrNull(), parts[2].toIntOrNull())
        }
    }
}

/**
 * Разбор текста, который ML Kit нашёл на фотографии тонометра.
 * Результат — только предложение пользователю: он обязан сверить цифры с дисплеем.
 */
object MeterParser {
    private val SYS = 70..260
    private val DIA = 35..160
    private val PULSE = 35..220

    private val numbers = Regex("(?<!\\d)\\d{2,3}(?!\\d)")
    private val sysLabel = Regex("(?i)(?:sys|syst|сис)[a-zа-я.]*\\s*[:=]?\\s*(\\d{2,3})(?!\\d)")
    private val diaLabel = Regex("(?i)(?:dia|диа)[a-zа-я.]*\\s*[:=]?\\s*(\\d{2,3})(?!\\d)")
    private val pulseLabel = Regex("(?i)(?:pulse|pul|пульс|bpm)[a-zа-я./]*\\s*[:=]?\\s*(\\d{2,3})(?!\\d)")

    fun parse(text: String): MeterReading {
        val labeledSys = labeled(sysLabel, text, SYS)
        val labeledDia = labeled(diaLabel, text, DIA)
        val labeledPulse = labeled(pulseLabel, text, PULSE)
        val sequence = bySequence(text)

        val sys = labeledSys ?: sequence.systolic
        var dia = labeledDia ?: sequence.diastolic
        val pulse = labeledPulse ?: sequence.pulse
        // Диастолическое всегда меньше систолического; иначе считаем, что значение прочитано неверно.
        if (sys != null && dia != null && dia >= sys) dia = null
        return MeterReading(sys, dia, pulse)
    }

    private fun labeled(regex: Regex, text: String, range: IntRange): Int? =
        regex.findAll(text).mapNotNull { it.groupValues[1].toIntOrNull() }.firstOrNull { it in range }

    /** На большинстве тонометров значения идут сверху вниз: SYS, DIA, пульс. */
    private fun bySequence(text: String): MeterReading {
        val values = numbers.findAll(text).mapNotNull { it.value.toIntOrNull() }.toList()
        for (i in 0 until values.size - 1) {
            val sys = values[i]
            val dia = values[i + 1]
            if (sys in SYS && dia in DIA && dia < sys) {
                val pulse = values.getOrNull(i + 2)?.takeIf { it in PULSE }
                return MeterReading(sys, dia, pulse)
            }
        }
        // Запасной вариант: порядок неизвестен, берём первые подходящие числа.
        val sys = values.firstOrNull { it in SYS }
        val dia = values.firstOrNull { it in DIA && (sys == null || it < sys) }
        val pulse = values.firstOrNull { it in PULSE && it != sys && it != dia }
        return MeterReading(sys, dia, pulse)
    }
}
