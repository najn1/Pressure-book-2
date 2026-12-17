package com.pressurediary.app.logic

/** Быстрые варианты поверх свободного текста: «Лоб, Виски». */
object Tags {
    private fun split(text: String) = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    fun contains(text: String, tag: String) = split(text).any { it.equals(tag, ignoreCase = true) }

    fun toggle(text: String, tag: String): String {
        val items = split(text)
        val result = if (contains(text, tag)) items.filterNot { it.equals(tag, ignoreCase = true) } else items + tag
        return result.joinToString(", ")
    }
}
