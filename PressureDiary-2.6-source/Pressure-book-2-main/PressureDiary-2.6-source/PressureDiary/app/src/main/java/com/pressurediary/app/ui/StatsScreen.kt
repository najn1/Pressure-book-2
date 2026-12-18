package com.pressurediary.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pressurediary.app.logic.WellbeingScale
import com.pressurediary.app.DiaryState
import com.pressurediary.app.PressureEntry
import com.pressurediary.app.export.formatDateTime
import com.pressurediary.app.logic.Period
import com.pressurediary.app.logic.Stats
import java.time.ZoneId
import java.util.Locale

private val Violet = androidx.compose.ui.graphics.Color(0xFFA77BEA)

@Composable
fun StatsScreen(state: DiaryState, actions: Actions) {
    val filter = rememberPeriodFilter(Period.MONTH)
    var selected by rememberSaveable { mutableStateOf(0L) }
    var limit by rememberSaveable { mutableStateOf(20) }
    val range = filter.range()
    val zone = ZoneId.systemDefault()
    val pressures = state.pressures.filter { it.time in range }
    val headaches = state.headaches.filter { it.time in range }
    val ascending = pressures.sortedBy { it.time }
    val markers = headaches.map { it.time }
    val split = Stats.splitByHeadacheDays(pressures, headaches, zone)

    ScreenList {
        item { ScreenTitle("Статистика") }
        item { PeriodSelector(filter) }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Измерений: ${pressures.size}", fontWeight = FontWeight.Bold)
                if (pressures.isNotEmpty()) {
                    TableRow("", "среднее", "мин.", "макс.")
                    listOf<Pair<String, (PressureEntry) -> Int>>("SYS" to { it.systolic }, "DIA" to { it.diastolic }, "Пульс" to { it.pulse }).forEach { (name, value) ->
                        Stats.summary(pressures.map(value))?.let { TableRow(name, "${it.average}", "${it.min}", "${it.max}") }
                    }
                }
            }
        }
        val wellbeingEntries = pressures.mapNotNull { it.wellbeing }
        if (wellbeingEntries.isNotEmpty()) item {
            GlassCard(Modifier.fillMaxWidth()) {
                val average = wellbeingEntries.average()
                Text("Самочувствие", fontWeight = FontWeight.Bold)
                Text(String.format(Locale.getDefault(), "Средняя оценка: %.1f/5", average))
                Text("Оценок: ${wellbeingEntries.size}", color = muted, fontSize = 12.sp)
                val counts = wellbeingEntries.groupingBy { WellbeingScale.clamp(it) }.eachCount()
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    (WellbeingScale.MIN..WellbeingScale.MAX).forEach { score ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            WellbeingBadge(score, 34.dp)
                            Text("${counts[score] ?: 0}", style = NumericStyle, color = muted)
                        }
                    }
                }
                val tags = pressures.flatMap { it.wellbeingTags }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(6)
                if (tags.isNotEmpty()) Text("Частые отметки: " + tags.joinToString(" · ") { "${it.key} (${it.value})" }, fontSize = 12.sp)
            }
        }
        if (ascending.size >= 2) {
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text("Давление", fontWeight = FontWeight.Bold)
                    TimeChart(ascending, listOf(Series("SYS", Blue) { it.systolic }, Series("DIA", Teal) { it.diastolic }), markers, selected, "мм рт. ст.") { selected = it }
                }
            }
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text("Пульс", fontWeight = FontWeight.Bold)
                    TimeChart(ascending, listOf(Series("уд/мин", Violet) { it.pulse }), markers, selected, "уд/мин") { selected = it }
                }
            }
            val chosen = pressures.firstOrNull { it.id == selected }
            item {
                if (chosen == null) Text("Нажмите на график, чтобы посмотреть отдельное измерение.", color = muted, fontSize = 12.sp)
                else EventRow(
                    "${chosen.systolic}/${chosen.diastolic}, пульс ${chosen.pulse}",
                    "${formatDateTime(chosen.time)}\n${chosen.note}".trim() + "\nНажмите, чтобы открыть запись",
                    Icons.Default.FavoriteBorder, Blue,
                    onClick = { actions.edit(EntryKind.PRESSURE, chosen.id) },
                )
            }
        } else {
            item { EmptyCard("Нет графика", "Нужно хотя бы два измерения за период.") }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Головная боль", fontWeight = FontWeight.Bold)
                val days = headaches.map { Stats.day(it.time, zone) }.distinct().size
                val mean = if (headaches.isEmpty()) "—" else String.format(Locale.getDefault(), "%.1f/10", headaches.map { it.intensity }.average())
                Text("Эпизодов: ${headaches.size}, дней с болью: $days")
                Text("Средняя интенсивность: $mean", color = muted)
            }
        }
        if (split.first.isNotEmpty() && split.second.isNotEmpty()) item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Давление по дням", fontWeight = FontWeight.Bold)
                TableRow("Дни", "SYS", "DIA", "замеров")
                listOf("с болью" to split.first, "без боли" to split.second).forEach { (name, list) ->
                    TableRow(name, "${Stats.summary(list.map { it.systolic })?.average}", "${Stats.summary(list.map { it.diastolic })?.average}", "${list.size}")
                }
                Text("Это сравнение средних по внесённым записям; оно не показывает причину боли.", color = muted, fontSize = 11.sp)
            }
        }
        if (headaches.isNotEmpty()) item { SectionTitle("Эпизоды и давление") }
        items(headaches.take(limit), key = { it.id }) {
            val p = Stats.related(it, state.pressures)
            EventRow(
                "Боль ${it.intensity}/10 · " + (p?.let { e -> "${e.systolic}/${e.diastolic}" } ?: "нет замера рядом"),
                formatDateTime(it.time) + (p?.let { e -> "\nЗамер: ${formatDateTime(e.time)}, пульс ${e.pulse}" } ?: ""),
                Icons.Default.Bolt, Teal,
                onClick = { actions.edit(EntryKind.HEADACHE, it.id) },
            )
        }
        if (headaches.size > limit) item { androidx.compose.material3.TextButton(onClick = { limit += 50 }) { Text("Показать ещё") } }
        item { Text("Статистика описывает только внесённые записи и не является диагнозом или оценкой риска.", color = muted, fontSize = 11.sp) }
    }
}

@Composable
private fun TableRow(a: String, b: String, c: String, d: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(a, modifier = Modifier.weight(1.3f), color = muted)
        listOf(b, c, d).forEach { Text(it, modifier = Modifier.weight(1f)) }
    }
}
