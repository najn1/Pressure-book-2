package com.pressurediary.app.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pressurediary.app.DiaryState
import com.pressurediary.app.DiaryViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pressurediary.app.ThemeMode
import com.pressurediary.app.export.Report
import com.pressurediary.app.export.printPdf
import com.pressurediary.app.export.shareFile
import com.pressurediary.app.export.writeCsv
import com.pressurediary.app.export.writePdf
import com.pressurediary.app.logic.Doses
import com.pressurediary.app.logic.Period
import com.pressurediary.app.reminders.Notifications
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(model: DiaryViewModel, state: DiaryState, access: NotificationAccess, openWeather: () -> Unit) {
    ScreenList {
        item { ScreenTitle("Настройки") }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Тема", fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(ThemeMode.LIGHT to "Светлая", ThemeMode.DARK to "Тёмная", ThemeMode.MIDNIGHT_BLUE to "Midnight Blue", ThemeMode.WARM_BEIGE to "Warm Beige", ThemeMode.SYSTEM to "Система").forEach { (mode, label) ->
                        FilterChip(selected = state.themeMode == mode, onClick = { model.setThemeMode(mode) }, label = { Text(label) })
                    }
                }
            }
        }
        item { UpdatesCard(viewModel()) }
        item { RemindersCard(model, state, access) }
        item { EventRow("Погода", "Записи и автоматическое получение", Icons.Default.Cloud, Teal, onClick = openWeather) }
        item { ExportCard(model, state) }
        item { BackupCard(model) }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Конфиденциальность", fontWeight = FontWeight.Bold)
                Text(
                    "Записи хранятся на устройстве и не попадают в облачную резервную копию Android. Интернет используется только для погоды по вашей кнопке: передаются округлённые координаты, но не дневник.",
                    color = muted, fontSize = 13.sp,
                )
            }
        }
        item { Text("Pressure Diary 2.6 · Локальный дневник", color = muted, fontSize = 11.sp) }
    }
}

@Composable
private fun RemindersCard(model: DiaryViewModel, state: DiaryState, access: NotificationAccess) {
    val context = LocalContext.current
    // 0 — диалог закрыт, -1 — новое напоминание, иначе id изменяемого.
    var picker by rememberSaveable { mutableStateOf(0) }

    GlassCard(Modifier.fillMaxWidth()) {
        Text("Напоминания об измерении", fontWeight = FontWeight.Bold)
        Text("Ежедневно в выбранное время.", color = muted, fontSize = 13.sp)
        state.reminders.forEach { reminder ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Doses.format(reminder.hour * 60 + reminder.minute),
                    fontSize = 24.sp,
                    modifier = Modifier.weight(1f).clickable { picker = reminder.id },
                )
                Switch(checked = reminder.enabled, onCheckedChange = {
                    model.updateReminder(reminder.copy(enabled = it))
                    if (it && !access.allowed) access.ask()
                })
                IconButton(onClick = { model.deleteReminder(reminder.id) }) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Удалить напоминание", tint = muted)
                }
            }
        }
        Button(onClick = { picker = -1 }) { Text("Добавить время") }
        NotificationWarnings(access)
        if (access.allowed) {
            TextButton(onClick = { Notifications.showMeasurement(context, 0, "Это тестовое уведомление") }) { Text("Проверить уведомление") }
        }
    }

    if (picker != 0) {
        val current = state.reminders.firstOrNull { it.id == picker }
        TimeDialog(
            title = if (current == null) "Новое напоминание" else "Изменить время",
            hour = current?.hour ?: 9,
            minute = current?.minute ?: 0,
            onDismiss = { picker = 0 },
            onPick = { hour, minute ->
                if (current == null) model.addReminder(hour, minute)
                else model.updateReminder(current.copy(hour = hour, minute = minute))
                picker = 0
                if (!access.allowed) access.ask()
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExportCard(model: DiaryViewModel, state: DiaryState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val filter = rememberPeriodFilter(Period.ALL)

    fun report(): Report {
        val range = filter.range()
        return Report(
            periodTitle = filter.title(),
            pressures = state.pressures.filter { it.time in range },
            headaches = state.headaches.filter { it.time in range },
            medicines = state.medicines,
            intakes = state.intakes.filter { it.time in range },
            weather = state.weather.filter { it.time in range },
            allPressures = state.pressures,
        )
    }

    // Файл создаётся в фоне, системное окно открывается на главном потоке.
    fun export(write: (Report) -> File, open: (File) -> Unit) {
        val data = report()
        scope.launch {
            try {
                open(withContext(Dispatchers.IO) { write(data) })
            } catch (e: Exception) {
                Toast.makeText(context, "Не удалось экспортировать: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    GlassCard(Modifier.fillMaxWidth()) {
        Text("Экспорт и печать", fontWeight = FontWeight.Bold)
        PeriodSelector(filter)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { export({ writePdf(context, it) }, { shareFile(context, it, "application/pdf") }) }) { Text("PDF") }
            OutlinedButton(onClick = { export({ writeCsv(context, it) }, { shareFile(context, it, "text/csv") }) }) { Text("CSV") }
            OutlinedButton(onClick = { export({ writePdf(context, it) }, { printPdf(context, it) }) }) { Text("Печать") }
        }
    }
}

@Composable
private fun BackupCard(model: DiaryViewModel) {
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) model.exportBackup(uri)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pending = uri?.toString()
    }

    GlassCard(Modifier.fillMaxWidth()) {
        Text("Резервная копия", fontWeight = FontWeight.Bold)
        Text("Файл не зашифрован и содержит медицинские записи — храните его в надёжном месте.", color = muted, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { save.launch("pressure-diary-${LocalDate.now()}.json") }) { Text("Сохранить") }
            OutlinedButton(onClick = { open.launch(arrayOf("*/*")) }) { Text("Восстановить") }
        }
    }

    pending?.let { uri ->
        ConfirmDialog(
            title = "Восстановить из копии?",
            text = "Все текущие записи и настройки будут заменены содержимым файла.",
            confirm = "Заменить",
            onConfirm = {
                model.restoreBackup(Uri.parse(uri))
                pending = null
            },
            onDismiss = { pending = null },
        )
    }
}
