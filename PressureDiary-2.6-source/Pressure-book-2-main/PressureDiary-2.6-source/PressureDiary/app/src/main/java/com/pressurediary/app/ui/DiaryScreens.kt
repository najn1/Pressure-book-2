package com.pressurediary.app.ui

import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pressurediary.app.logic.WellbeingScale
import com.pressurediary.app.DiaryState
import com.pressurediary.app.export.formatDateTime
import com.pressurediary.app.logic.Period
import com.pressurediary.app.logic.Stats

@Composable
fun PressureScreen(state: DiaryState, actions: Actions) {
    val filter = rememberPeriodFilter(Period.ALL)
    val range = filter.range()
    var newestFirst by rememberSaveable { mutableStateOf(true) }
    val shown = state.pressures.filter { it.time in range }.let { list -> if (newestFirst) list.sortedByDescending { it.time } else list.sortedBy { it.time } }
    ScreenList {
        item { ScreenTitle("Давление и пульс") }
        item { AddButton("Добавить измерение") { actions.edit(EntryKind.PRESSURE, 0) } }
        item { PeriodSelector(filter) }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Записей: ${shown.size} · ${filter.title()}", color = muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                FilterChip(selected = false, onClick = { newestFirst = !newestFirst }, label = { Text(if (newestFirst) "Сначала новые" else "Сначала старые") })
            }
        }
        if (shown.isEmpty()) item { EmptyCard("Нет измерений", "За выбранный период записей нет. Нажмите «Добавить измерение» или смените период.") }
        else item { Text("Нажмите на запись, чтобы изменить её; корзина удаляет запись после подтверждения.", color = muted, fontSize = 12.sp) }
        items(shown, key = { it.id }) {
            val note = buildList {
                if (it.note.isNotBlank()) add(it.note)
                it.wellbeing?.let { score -> add("Самочувствие ${WellbeingScale.label(score)} ($score/5)") }
                if (it.wellbeingTags.isNotEmpty()) add(it.wellbeingTags.joinToString())
            }.joinToString(" · ").let { value -> if (value.isNotBlank()) "\n$value" else "" }
            EventRow(
                "${it.systolic}/${it.diastolic} мм рт. ст.",
                "Пульс ${it.pulse} · ${formatDateTime(it.time)}$note",
                Icons.Default.FavoriteBorder, Blue,
                onClick = { actions.edit(EntryKind.PRESSURE, it.id) },
                onDelete = { actions.delete(EntryKind.PRESSURE, it.id) },
                trailing = it.wellbeing?.let { score -> @Composable { WellbeingBadge(score, 32.dp) } },
            )
        }
    }
}

@Composable
fun HeadacheScreen(state: DiaryState, actions: Actions) {
    val filter = rememberPeriodFilter(Period.ALL)
    val range = filter.range()
    val shown = state.headaches.filter { it.time in range }
    ScreenList {
        item { ScreenTitle("Головная боль") }
        item { AddButton("Добавить эпизод") { actions.edit(EntryKind.HEADACHE, 0) } }
        item { PeriodSelector(filter) }
        if (shown.isEmpty()) item { EmptyCard("Нет эпизодов", "За выбранный период записей нет.") }
        items(shown, key = { it.id }) {
            val pressure = Stats.related(it, state.pressures)
            val details = listOf(
                formatDateTime(it.time), it.duration, it.location, it.symptoms,
                if (it.triggers.isBlank()) "" else "Факторы: ${it.triggers}",
                if (it.weather.isBlank()) "" else "Погода: ${it.weather}",
                pressure?.let { p -> "Давление рядом: ${p.systolic}/${p.diastolic}" } ?: "",
                it.note,
            ).filter { s -> s.isNotBlank() }.joinToString(" · ")
            EventRow(
                "Интенсивность ${it.intensity}/10", details, Icons.Default.Bolt, Teal,
                onClick = { actions.edit(EntryKind.HEADACHE, it.id) },
                onDelete = { actions.delete(EntryKind.HEADACHE, it.id) },
            )
        }
    }
}
