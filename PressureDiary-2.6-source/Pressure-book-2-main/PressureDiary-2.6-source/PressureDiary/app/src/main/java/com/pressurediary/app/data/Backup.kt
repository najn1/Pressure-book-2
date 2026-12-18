package com.pressurediary.app.data

import org.json.JSONObject

class BackupContent(val diary: Map<String, String>, val settings: Map<String, String>)

/** Резервная копия — один JSON-файл со всеми записями и настройками. */
object Backup {
    private const val APP = "PressureDiary"
    private const val VERSION = 1

    fun create(diary: KeyValue, settings: KeyValue, now: Long): String {
        fun section(storage: KeyValue, keys: List<String>): JSONObject {
            val o = JSONObject()
            keys.forEach { key -> storage.get(key)?.let { o.put(key, it) } }
            return o
        }
        return JSONObject().put("app", APP).put("version", VERSION).put("created", now)
            .put("diary", section(diary, DiaryStore.KEYS))
            .put("settings", section(settings, SettingsStore.KEYS))
            .toString()
    }

    /** Полностью проверяет файл до того, как что-либо будет заменено. */
    fun parse(text: String): BackupContent {
        val root = try {
            JSONObject(text.removePrefix("﻿"))
        } catch (e: Exception) {
            throw IllegalArgumentException("Это не файл резервной копии")
        }
        require(root.optString("app") == APP && root.has("diary") && root.has("settings")) { "Это не файл резервной копии Pressure Diary" }
        require(root.getInt("version") <= VERSION) { "Копия создана более новой версией приложения" }
        fun section(name: String, keys: List<String>): Map<String, String> {
            val o = root.getJSONObject(name)
            return keys.filter { o.has(it) }.associateWith { o.getString(it) }
        }
        val content = BackupContent(section("diary", DiaryStore.KEYS), section("settings", SettingsStore.KEYS))

        val diary = DiaryStore(MapStorage(content.diary))
        diary.pressures(); diary.headaches(); diary.medicines(); diary.intakes(); diary.weather()
        val settings = SettingsStore(MapStorage(content.settings))
        settings.reminders()
        require(!diary.damaged && !settings.damaged) { "Файл повреждён, восстановление отменено" }
        return content
    }

    /** Заменяет все данные содержимым копии. */
    fun apply(content: BackupContent, diary: KeyValue, settings: KeyValue) {
        DiaryStore.KEYS.forEach { diary.put(it, content.diary[it] ?: "[]") }
        settings.put("reminders", content.settings["reminders"] ?: "[]")
        settings.put("theme", content.settings["theme"] ?: "SYSTEM")
    }

    private class MapStorage(source: Map<String, String>) : KeyValue {
        private val values = source.toMutableMap()
        override fun get(key: String) = values[key]
        override fun put(key: String, value: String) {
            values[key] = value
        }
    }
}
