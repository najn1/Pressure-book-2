package com.pressurediary.app.ui

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pressurediary.app.logic.UpdateLogic
import com.pressurediary.app.update.UpdateInfo
import com.pressurediary.app.update.UpdateState
import com.pressurediary.app.update.UpdateViewModel
import java.io.File

/** Запускает системный установщик; если нужно разрешение «Установка из этого источника» — открывает его настройки. */
private fun install(context: android.content.Context, model: UpdateViewModel, file: File) {
    try {
        if (!model.canInstall()) {
            Toast.makeText(context, "Разрешите установку из Pressure Diary и нажмите «Установить» ещё раз. Скачанный файл сохранён.", Toast.LENGTH_LONG).show()
            context.startActivity(model.unknownSourcesIntent())
        } else {
            context.startActivity(model.installIntent(file))
        }
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "На устройстве нет системного установщика пакетов", Toast.LENGTH_LONG).show()
    }
}

@Composable
fun UpdatesCard(model: UpdateViewModel) {
    val state by model.state.collectAsState()
    val context = LocalContext.current
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Обновления приложения", style = MaterialTheme.typography.titleMedium)
        Text("Текущая версия: ${model.installedVersionName} (сборка ${model.installedVersionCode})", color = muted, style = MaterialTheme.typography.bodySmall)
        when (val s = state) {
            UpdateState.Idle -> Text("Проверка идёт только по вашей кнопке и раз в сутки при запуске. Дневник не передаётся.", color = muted, style = MaterialTheme.typography.bodySmall)
            UpdateState.Checking -> {
                Text("Проверяем…", color = MaterialTheme.colorScheme.primary)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            UpdateState.UpToDate -> Text("Установлена последняя версия.", color = MaterialTheme.colorScheme.primary)
            is UpdateState.Available -> AvailableInfo(s.info)
            is UpdateState.Downloading -> {
                val fraction = if (s.total > 0) (s.done.toFloat() / s.total).coerceIn(0f, 1f) else null
                AvailableInfo(s.info)
                if (fraction != null) LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Загрузка: ${UpdateLogic.formatSize(s.done)}" + if (s.total > 0) " из ${UpdateLogic.formatSize(s.total)}" else "", color = muted, style = MaterialTheme.typography.bodySmall)
            }
            is UpdateState.Ready -> {
                AvailableInfo(s.info)
                Text("Файл скачан, контрольная сумма и подпись проверены.", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
            }
            is UpdateState.Failed -> Text(s.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (val s = state) {
                is UpdateState.Available -> {
                    Button(onClick = { model.download(s.info) }) { Text("Скачать") }
                    TextButton(onClick = { model.postpone(s.info) }) { Text("Позже") }
                }
                is UpdateState.Downloading -> OutlinedButton(onClick = model::cancelDownload) { Text("Отменить") }
                is UpdateState.Ready -> {
                    Button(onClick = { install(context, model, s.file) }) { Text("Установить") }
                    TextButton(onClick = { model.postpone(s.info) }) { Text("Позже") }
                }
                is UpdateState.Failed -> {
                    s.info?.let { info -> Button(onClick = { model.download(info) }) { Text("Повторить загрузку") } }
                    OutlinedButton(onClick = model::checkNow) { Text("Проверить снова") }
                }
                UpdateState.Checking -> Unit
                else -> OutlinedButton(onClick = model::checkNow) { Text("Проверить обновления") }
            }
        }
        Text("Перед установкой можно сделать резервную копию (карточка ниже). Установка обновляет приложение, не удаляя записи и настройки.", color = muted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun AvailableInfo(info: UpdateInfo) {
    Text("Доступна версия ${info.versionName} · ${UpdateLogic.formatSize(info.size)}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    if (info.notes.isNotBlank()) {
        Text("Что нового", style = MaterialTheme.typography.labelMedium, color = muted)
        Column(Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState())) {
            Text(info.notes, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Автоматическое предложение при запуске: версия, размер, описание; «Позже» откладывает её на несколько дней. */
@Composable
fun UpdatePromptDialog(model: UpdateViewModel) {
    val info by model.prompt.collectAsState()
    val current = info ?: return
    AlertDialog(
        onDismissRequest = model::dismissPrompt,
        title = { Text("Доступно обновление ${current.versionName}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Размер: ${UpdateLogic.formatSize(current.size)}", style = MaterialTheme.typography.bodySmall)
                if (current.notes.isNotBlank()) Text(current.notes, style = MaterialTheme.typography.bodyMedium)
                Text("Записи и настройки сохранятся. Скачать и проверить файл можно в разделе «Настройки» → «Обновления приложения».", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { model.download(current) }) { Text("Скачать") } },
        dismissButton = { TextButton(onClick = { model.postpone(current) }) { Text("Позже") } },
    )
}
