package com.pressurediary.app.data

import com.pressurediary.app.HeadacheEntry
import com.pressurediary.app.Intake
import com.pressurediary.app.MedicineEntry
import com.pressurediary.app.PressureEntry
import com.pressurediary.app.WeatherEntry
import org.json.JSONArray
import org.json.JSONObject

private fun JSONObject.optNumber(key: String): Double? = if (has(key)) getDouble(key) else null

/** Ключи и поля JSON первой версии сохранены: старые записи читаются как есть. */
class DiaryStore(storage: KeyValue) {
    private val pressureList = JsonList(storage, "pressures",
        decode = { PressureEntry(it.getLong("id"), it.getInt("s"), it.getInt("d"), it.getInt("p"), it.getLong("t"), it.optString("n"), if (it.has("wb") && !it.isNull("wb")) it.getInt("wb") else null,
            it.optJSONArray("wt")?.let { a -> (0 until a.length()).map { i -> a.optString(i) } } ?: emptyList()) },
        encode = { entry ->
            val o = JSONObject().put("id", entry.id).put("s", entry.systolic).put("d", entry.diastolic).put("p", entry.pulse).put("t", entry.time).put("n", entry.note)
            entry.wellbeing?.let { o.put("wb", it) }
            o.put("wt", JSONArray(entry.wellbeingTags))
        })

    private val headacheList = JsonList(storage, "headaches",
        decode = { HeadacheEntry(it.getLong("id"), it.getInt("i"), it.optString("du"), it.optString("lo"), it.optString("sy"), it.optString("tr"), it.optString("we"), it.optString("n"), it.getLong("t"), if (it.has("pid")) it.getLong("pid") else 0L) },
        encode = { JSONObject().put("id", it.id).put("i", it.intensity).put("du", it.duration).put("lo", it.location).put("sy", it.symptoms).put("tr", it.triggers).put("we", it.weather).put("n", it.note).put("t", it.time).put("pid", it.pressureId) })

    private val medicineList = JsonList(storage, "medicines",
        decode = {
            val times = if (it.has("times")) it.getJSONArray("times") else JSONArray()
            MedicineEntry(
                it.getLong("id"), it.optString("name"), it.optString("dose"), it.optString("schedule"), it.optString("note"),
                (0 until times.length()).map { i -> times.getInt(i) }.filter { m -> m in 0..1439 },
                it.has("remind") && it.getBoolean("remind"),
            )
        },
        encode = {
            val times = JSONArray()
            it.times.forEach { minute -> times.put(minute) }
            JSONObject().put("id", it.id).put("name", it.name).put("dose", it.dose).put("schedule", it.schedule).put("note", it.note).put("times", times).put("remind", it.remind)
        })

    private val intakeList = JsonList(storage, "intakes",
        decode = { Intake(it.getLong("id"), it.getLong("mid"), it.optString("name"), it.optString("dose"), it.getLong("t"), it.getLong("day"), it.getInt("min"), it.getBoolean("taken")) },
        encode = { JSONObject().put("id", it.id).put("mid", it.medicineId).put("name", it.name).put("dose", it.dose).put("t", it.time).put("day", it.day).put("min", it.plannedMinute).put("taken", it.taken) })

    private val weatherList = JsonList(storage, "weather",
        decode = {
            WeatherEntry(
                it.getLong("id"), it.getLong("t"), it.optNumber("temp"), it.optNumber("pr"), it.optNumber("hum")?.toInt(),
                it.optString("cond"), it.optString("chg"), it.optString("n"), it.has("auto") && it.getBoolean("auto"),
            )
        },
        encode = {
            val o = JSONObject().put("id", it.id).put("t", it.time).put("cond", it.condition).put("chg", it.change).put("n", it.note).put("auto", it.automatic)
            it.temperature?.let { v -> o.put("temp", v) }
            it.pressureMmHg?.let { v -> o.put("pr", v) }
            it.humidity?.let { v -> o.put("hum", v) }
            o
        })

    private val lists get() = listOf(pressureList, headacheList, medicineList, intakeList, weatherList)
    val damaged: Boolean get() = lists.any { it.damaged }

    fun pressures(): List<PressureEntry> = pressureList.load().sortedByDescending { it.time }
    fun headaches(): List<HeadacheEntry> = headacheList.load().sortedByDescending { it.time }
    fun medicines(): List<MedicineEntry> = medicineList.load()
    fun intakes(): List<Intake> = intakeList.load().sortedByDescending { it.time }
    fun weather(): List<WeatherEntry> = weatherList.load().sortedByDescending { it.time }

    /** save* добавляет запись или заменяет запись с тем же id. */
    fun savePressure(entry: PressureEntry) = pressureList.save(pressureList.load().filter { it.id != entry.id } + entry)
    fun deletePressure(id: Long) = pressureList.save(pressureList.load().filter { it.id != id })
    fun saveHeadache(entry: HeadacheEntry) = headacheList.save(headacheList.load().filter { it.id != entry.id } + entry)
    fun deleteHeadache(id: Long) = headacheList.save(headacheList.load().filter { it.id != id })
    fun saveMedicine(entry: MedicineEntry) {
        val all = medicineList.load()
        medicineList.save(if (all.any { it.id == entry.id }) all.map { if (it.id == entry.id) entry else it } else all + entry)
    }
    fun deleteMedicine(id: Long) = medicineList.save(medicineList.load().filter { it.id != id })
    fun saveIntake(entry: Intake) {
        // Для запланированного приёма остаётся только одна отметка за день.
        val others = intakeList.load().filter {
            it.id != entry.id && !(entry.plannedMinute >= 0 && it.medicineId == entry.medicineId && it.day == entry.day && it.plannedMinute == entry.plannedMinute)
        }
        intakeList.save(others + entry)
    }
    fun deleteIntake(id: Long) = intakeList.save(intakeList.load().filter { it.id != id })
    fun saveWeather(entry: WeatherEntry) = weatherList.save(weatherList.load().filter { it.id != entry.id } + entry)
    fun deleteWeather(id: Long) = weatherList.save(weatherList.load().filter { it.id != id })

    companion object {
        const val NAME = "pressure_diary_local"
        val KEYS = listOf("pressures", "headaches", "medicines", "intakes", "weather")
    }
}
