package com.pressurediary.app.logic

object Relative {
    /** «только что», «5 мин назад», «3 ч назад», «2 дн. назад». Будущее время (сбитые часы) считается «только что». */
    fun ago(thenMs: Long, nowMs: Long): String {
        val minutes = (nowMs - thenMs) / 60_000
        return when {
            minutes < 1 -> "только что"
            minutes < 60 -> "$minutes мин назад"
            minutes < 24 * 60 -> "${minutes / 60} ч назад"
            else -> "${minutes / (24 * 60)} дн. назад"
        }
    }
}
