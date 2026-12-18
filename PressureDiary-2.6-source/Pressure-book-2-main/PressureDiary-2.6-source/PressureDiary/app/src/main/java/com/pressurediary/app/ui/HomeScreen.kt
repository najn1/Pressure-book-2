package com.pressurediary.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pressurediary.app.DiaryState
import com.pressurediary.app.HeadacheEntry
import com.pressurediary.app.PressureEntry
import com.pressurediary.app.export.formatDateTime
import com.pressurediary.app.export.weatherText
import com.pressurediary.app.logic.Doses
import com.pressurediary.app.logic.Relative
import java.time.LocalDate

@Composable
fun HomeScreen(state: DiaryState, actions: Actions, openTab: (Int) -> Unit, openWeather: () -> Unit) {
    val latest = state.pressures.firstOrNull()
    val events: List<Any> = buildList<Any> {
        addAll(state.pressures.take(5))
        addAll(state.headaches.take(5))
    }.sortedByDescending { if (it is PressureEntry) it.time else (it as HeadacheEntry).time }.take(5)
    val today = LocalDate.now().toEpochDay()
    val planned = state.medicines.flatMap { m -> m.times.map { m.id to it } }
    val taken = planned.count { (id, minute) -> Doses.find(state.intakes, id, today, minute)?.taken == true }

    ScreenList {
        item {
            Column {
                Text("PRESSURE DIARY", color = muted, style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp)
                ScreenTitle("Моё здоровье")
            }
        }
        if (state.damaged) item {
            EmptyCard("Часть данных не прочиталась", "Исходная копия сохранена на устройстве. Не удаляйте приложение, чтобы её можно было восстановить.")
        }
        item {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF243C65), Color(0xFF5279B9))))
                    .clickable { if (latest != null) openTab(TAB_PRESSURE) else actions.edit(EntryKind.PRESSURE, 0) }
                    .padding(20.dp),
            ) {
                if (latest == null) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("ПОСЛЕДНЕЕ ИЗМЕРЕНИЕ", color = Color.White.copy(alpha = .72f), style = MaterialTheme.typography.labelSmall, letterSpacing = 1.4.sp)
                        Text("Пока нет записей", color = Color.White, style = MaterialTheme.typography.headlineSmall)
                        Text("Добавьте первое измерение — сюда попадут давление, пульс, дата и время.", color = Color.White.copy(alpha = .8f), style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("ПОСЛЕДНЕЕ ИЗМЕРЕНИЕ", color = Color.White.copy(alpha = .72f), style = MaterialTheme.typography.labelSmall, letterSpacing = 1.4.sp, modifier = Modifier.weight(1f))
                            latest.wellbeing?.let { WellbeingBadge(it, 34.dp) }
                        }
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("${latest.systolic}/${latest.diastolic}", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold, style = NumericStyle.copy(fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold))
                            Spacer(Modifier.width(8.dp))
                            Text("мм рт. ст.", color = Color.White.copy(alpha = .8f), modifier = Modifier.padding(bottom = 8.dp))
                        }
                        Text("Пульс ${latest.pulse} уд/мин", color = Color.White.copy(alpha = .92f), style = NumericStyle)
                        Text("${formatDateTime(latest.time)} · ${Relative.ago(latest.time, System.currentTimeMillis())}", color = Color.White.copy(alpha = .78f), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item { AddButton(if (latest == null) "Добавить первое измерение" else "Новое измерение") { actions.edit(EntryKind.PRESSURE, 0) } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionTile("История", Icons.Default.FavoriteBorder, Blue, Modifier.weight(1f)) { openTab(TAB_PRESSURE) }
                ActionTile("Головная боль", Icons.Default.Bolt, Teal, Modifier.weight(1f)) { actions.edit(EntryKind.HEADACHE, 0) }
            }
        }
        if (planned.isNotEmpty()) item {
            EventRow("Приёмы сегодня: $taken из ${planned.size}", "Открыть расписание", Icons.Default.Medication, Blue, onClick = { openTab(TAB_MEDICINES) })
        }
        item {
            val weather = state.weather.firstOrNull()
            EventRow(
                "Погода",
                weather?.let { "${weatherText(it)}\n${formatDateTime(it.time)}" } ?: "Записать вручную или получить автоматически",
                Icons.Default.Cloud, Teal, onClick = openWeather,
            )
        }
        item { SectionTitle("Последние события") }
        if (events.isEmpty()) item { EmptyCard("Здесь появятся ваши записи", "Добавьте первое измерение давления или эпизод головной боли.") }
        items(events) { e ->
            if (e is PressureEntry) {
                EventRow("Давление ${e.systolic}/${e.diastolic}", "Пульс ${e.pulse} · ${formatDateTime(e.time)}", Icons.Default.FavoriteBorder, Blue, onClick = { actions.edit(EntryKind.PRESSURE, e.id) })
            } else if (e is HeadacheEntry) {
                EventRow("Головная боль · ${e.intensity}/10", "${e.location.ifBlank { "Область не указана" }} · ${formatDateTime(e.time)}", Icons.Default.Bolt, Teal, onClick = { actions.edit(EntryKind.HEADACHE, e.id) })
            }
        }
        item { Text("Дневник не даёт медицинской оценки. Вносите фактические измерения.", color = muted, fontSize = 11.sp) }
    }
}
