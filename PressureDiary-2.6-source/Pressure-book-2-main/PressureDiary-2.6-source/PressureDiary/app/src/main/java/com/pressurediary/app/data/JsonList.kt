package com.pressurediary.app.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Список объектов в одной строке JSON. Если часть данных не читается, исходная строка
 * сначала копируется в отдельный ключ, поэтому следующее сохранение её не уничтожит.
 */
class JsonList<T>(
    private val storage: KeyValue,
    private val key: String,
    private val decode: (JSONObject) -> T,
    private val encode: (T) -> JSONObject,
) {
    var damaged = false
        private set

    fun load(): List<T> {
        val raw = storage.get(key) ?: return emptyList()
        var failed = false
        val result = mutableListOf<T>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                try {
                    result += decode(array.getJSONObject(i))
                } catch (e: Exception) {
                    failed = true
                }
            }
        } catch (e: Exception) {
            failed = true
        }
        if (failed) keepCopy(raw)
        return result
    }

    fun save(items: List<T>) {
        val array = JSONArray()
        items.forEach { array.put(encode(it)) }
        storage.put(key, array.toString())
    }

    private fun keepCopy(raw: String) {
        damaged = true
        var n = 0
        while (true) {
            val existing = storage.get("${key}_damaged_$n")
            if (existing == raw) return
            if (existing == null) break
            n++
        }
        storage.put("${key}_damaged_$n", raw)
    }
}
