package com.pressurediary.app.logic

object Csv {
    /** UTF-8 BOM, чтобы Excel правильно открыл кириллицу. */
    const val BOM = "﻿"

    fun cell(value: String): String {
        // Текст, начинающийся с этих символов, таблицы могут выполнить как формулу.
        val safe = if (value.isNotEmpty() && value[0] in "=+-@\t\r") "'$value" else value
        return if (safe.any { it == ';' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun row(vararg values: String): String = values.joinToString(";") { cell(it) } + "\r\n"
}
