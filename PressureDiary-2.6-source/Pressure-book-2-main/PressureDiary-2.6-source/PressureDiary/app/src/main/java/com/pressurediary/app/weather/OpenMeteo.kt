package com.pressurediary.app.weather

import com.pressurediary.app.WeatherEntry
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import org.json.JSONObject

object OpenMeteo {
    private const val MMHG_PER_HPA = 0.750062

    /** Координаты округляются до 0,1° (порядка 10 км): точное место не передаётся. */
    fun url(latitude: Double, longitude: Double): String = String.format(
        Locale.ROOT,
        "https://api.open-meteo.com/v1/forecast?latitude=%.1f&longitude=%.1f" +
            "&current=temperature_2m,relative_humidity_2m,surface_pressure,weather_code" +
            "&hourly=surface_pressure&past_days=1&forecast_days=1&timeformat=unixtime",
        latitude, longitude,
    )

    fun parse(json: String, now: Long): WeatherEntry {
        val root = JSONObject(json)
        val current = root.getJSONObject("current")
        val pressure = current.getDouble("surface_pressure") * MMHG_PER_HPA
        val time = current.getLong("time")
        val hourly = root.getJSONObject("hourly")
        val times = hourly.getJSONArray("time")
        val values = hourly.getJSONArray("surface_pressure")

        fun change(hours: Int): Int? {
            val target = time - hours * 3600L
            val index = (0 until times.length()).filter { !values.isNull(it) }.minByOrNull { abs(times.getLong(it) - target) } ?: return null
            if (abs(times.getLong(index) - target) > 3600) return null
            return (pressure - values.getDouble(index) * MMHG_PER_HPA).roundToInt()
        }

        fun signed(value: Int) = if (value > 0) "+$value" else "$value"
        val changes = listOfNotNull(change(3)?.let { "за 3 ч ${signed(it)}" }, change(24)?.let { "за 24 ч ${signed(it)}" })
        return WeatherEntry(
            id = now,
            time = now,
            temperature = current.getDouble("temperature_2m"),
            pressureMmHg = (pressure * 10).roundToInt() / 10.0,
            humidity = current.getDouble("relative_humidity_2m").roundToInt(),
            condition = describe(current.getInt("weather_code")),
            change = if (changes.isEmpty()) "" else "Давление ${changes.joinToString(", ")} мм рт. ст.",
            note = "",
            automatic = true,
        )
    }

    /** Коды погоды WMO. */
    fun describe(code: Int): String = when (code) {
        0 -> "Ясно"
        1, 2 -> "Переменная облачность"
        3 -> "Пасмурно"
        45, 48 -> "Туман"
        51, 53, 55, 56, 57 -> "Морось"
        61, 63, 65, 66, 67 -> "Дождь"
        71, 73, 75, 77 -> "Снег"
        80, 81, 82 -> "Ливень"
        85, 86 -> "Снегопад"
        95, 96, 99 -> "Гроза"
        else -> "Код погоды $code"
    }
}
