package com.pressurediary.app.logic

/** Чистая логика обновлений: сравнение версий, расписание проверок, отсрочка. Без Android. */
object UpdateLogic {
    const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000
    const val POSTPONE_MS = 3L * 24 * 60 * 60 * 1000

    /** Доступна ли версия новее установленной. Главный критерий — versionCode (его же сравняет система). */
    fun isNewer(remoteCode: Long, installedCode: Long): Boolean = remoteCode > installedCode

    /** «2.6» → [2, 6, 0]; нечисловые части отбрасываются. Нужна только для показа и ничьих проверок не заменяет. */
    fun parseName(name: String): List<Int> {
        val parts = name.trim().removePrefix("v").removePrefix("V").split('.', '-', '+')
            .map { it.takeWhile(Char::isDigit) }
            .filter { it.isNotEmpty() }
            .map { it.toIntOrNull() ?: 0 }
        return (parts + listOf(0, 0, 0)).take(maxOf(3, parts.size))
    }

    fun compareNames(a: String, b: String): Int {
        val x = parseName(a)
        val y = parseName(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    fun shouldAutoCheck(lastCheckMs: Long, nowMs: Long): Boolean = lastCheckMs <= 0L || nowMs - lastCheckMs >= CHECK_INTERVAL_MS || nowMs < lastCheckMs

    /** Отложена ли именно эта версия. Более новая версия снова предлагается сразу. */
    fun isPostponed(postponedCode: Long, untilMs: Long, offeredCode: Long, nowMs: Long): Boolean = postponedCode == offeredCode && nowMs < untilMs

    fun isSha256(text: String): Boolean = text.length == 64 && text.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }

    fun formatSize(bytes: Long): String = when {
        bytes <= 0 -> "размер неизвестен"
        bytes < 1024 * 1024 -> "${(bytes + 1023) / 1024} КБ"
        else -> String.format(java.util.Locale.US, "%.1f МБ", bytes / 1024.0 / 1024.0)
    }
}
