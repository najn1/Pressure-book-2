package com.pressurediary.app.logic

/**
 * Шкала самочувствия. В хранилище по-прежнему лежит число 1–5 (ключ "wb"),
 * меняется только то, как оно показывается. Значения вне шкалы (повреждённые
 * или импортированные записи) показываются как ближайшее допустимое.
 */
object WellbeingScale {
    const val MIN = 1
    const val MAX = 5

    private val emoji = listOf("😞", "🙁", "😐", "🙂", "😄")
    private val labels = listOf("Очень плохое", "Плохое", "Нормальное", "Хорошее", "Отличное")

    fun clamp(score: Int): Int = score.coerceIn(MIN, MAX)
    fun emoji(score: Int): String = emoji[clamp(score) - 1]
    fun label(score: Int): String = labels[clamp(score) - 1]
}
