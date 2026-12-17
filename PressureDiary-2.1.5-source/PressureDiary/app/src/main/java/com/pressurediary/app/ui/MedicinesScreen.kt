package com.pressurediary.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.pressurediary.app.DiaryState
import com.pressurediary.app.DiaryViewModel
import com.pressurediary.app.Intake
import com.pressurediary.app.MedicineEntry
import com.pressurediary.app.export.formatDateTime
import com.pressurediary.app.logic.Doses
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicinesScreen(model: DiaryViewModel, state: DiaryState, actions: Actions, access: NotificationAccess) {
    var today by remember { mutableStateOf(LocalDate.now().toEpochDay()) }
    var historyLimit by rememberSaveable { mutableStateOf(30) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now().toEpochDay()
        onPauseOrDispose { }
    }

    fun mark(medicine: MedicineEntry, minute: Int, taken: Boolean) {
        val now = System.currentTimeMillis()
        model.saveIntake(Intake(now, medicine.id, medicine.name, medicine.dose, now, today, minute, taken))
    }

    ScreenList {
        item { ScreenTitle("Лекарства") }
        item { AddButton("Добавить препарат") { actions.edit(EntryKind.MEDICINE, 0) } }
        if (state.medicines.any { it.remind } && (!access.allowed || !access.exact)) item {
            GlassCard(Modifier.fillMaxWidth()) { NotificationWarnings(access) }
        }
        if (state.medicines.isEmpty()) item { EmptyCard("Список пуст", "Добавьте название, дозировку и расписание, назначенные вам.") }
        else item { SectionTitle("Сегодня") }
        items(state.medicines, key = { "medicine-${it.id}" }) { medicine ->
            GlassCard(Modifier.fillMaxWidth()) {
                Text(medicine.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                val details = listOf(medicine.dose, medicine.schedule, medicine.note).filter { it.isNotBlank() }.joinToString(" · ")
                if (details.isNotBlank()) Text(details, color = muted, fontSize = 13.sp)
                medicine.times.forEach { minute ->
                    val intake = Doses.find(state.intakes, medicine.id, today, minute)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(Doses.format(minute), fontSize = 18.sp, modifier = Modifier.weight(1f))
                        if (intake == null) {
                            Button(onClick = { mark(medicine, minute, true) }) { Text("Принято") }
                            OutlinedButton(onClick = { mark(medicine, minute, false) }) { Text("Пропуск") }
                        } else {
                            Text(if (intake.taken) "✓ принято" else "пропущено", color = if (intake.taken) Teal else muted)
                            TextButton(onClick = { model.deleteIntake(intake.id) }) { Text("Отменить") }
                        }
                    }
                }
                if (medicine.remind && medicine.times.isNotEmpty()) Text("Напоминания включены", color = muted, fontSize = 12.sp)
                FlowRow {
                    TextButton(onClick = { mark(medicine, -1, true) }) { Text("Разовый приём") }
                    TextButton(onClick = { actions.edit(EntryKind.MEDICINE, medicine.id) }) { Text("Изменить") }
                    TextButton(onClick = { actions.delete(EntryKind.MEDICINE, medicine.id) }) { Text("Удалить") }
                }
            }
        }
        if (state.intakes.isNotEmpty()) item { SectionTitle("История отметок") }
        items(state.intakes.take(historyLimit), key = { "intake-${it.id}" }) {
            val planned = if (it.plannedMinute >= 0) "на ${formatDay(it.day)} ${Doses.format(it.plannedMinute)}" else "вне расписания"
            EventRow(
                "${it.name} ${it.dose}".trim(),
                "${if (it.taken) "Принято" else "Пропущено"} · $planned\nОтмечено ${formatDateTime(it.time)}",
                if (it.taken) Icons.Default.Check else Icons.Default.Close,
                if (it.taken) Teal else Blue,
                onDelete = { actions.delete(EntryKind.INTAKE, it.id) },
            )
        }
        if (state.intakes.size > historyLimit) item { TextButton(onClick = { historyLimit += 50 }) { Text("Показать ещё") } }
        item { Text("Приложение не даёт рекомендаций по препаратам и дозировкам. Следуйте назначению врача.", color = muted, fontSize = 11.sp) }
    }
}
