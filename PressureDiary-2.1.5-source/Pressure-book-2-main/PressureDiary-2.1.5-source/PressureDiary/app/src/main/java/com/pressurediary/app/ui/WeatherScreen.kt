package com.pressurediary.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.pressurediary.app.DiaryState
import com.pressurediary.app.DiaryViewModel
import com.pressurediary.app.export.formatDateTime
import com.pressurediary.app.export.weatherText

@Composable
fun WeatherScreen(model: DiaryViewModel, state: DiaryState, actions: Actions, onBack: () -> Unit) {
    val context = LocalContext.current
    val loading by model.loadingWeather.collectAsState()
    var explain by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) model.fetchWeather() else model.showMessage("Без доступа к местоположению погоду можно ввести вручную")
    }

    ScreenList {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад") }
                ScreenTitle("Погода")
            }
        }
        item { AddButton("Записать вручную") { actions.edit(EntryKind.WEATHER, 0) } }
        item {
            OutlinedButton(
                enabled = !loading,
                onClick = {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    if (granted) model.fetchWeather() else explain = true
                },
            ) { Text(if (loading) "Получаю…" else "Получить автоматически") }
        }
        item { Text("Автоматические данные: Open-Meteo.com (CC BY 4.0). Давление — на уровне местности.", color = muted, fontSize = 11.sp) }
        if (state.weather.isEmpty()) item { EmptyCard("Нет записей о погоде", "Добавьте температуру, давление, влажность и условия.") }
        items(state.weather, key = { it.id }) {
            val note = if (it.note.isBlank()) "" else "\n${it.note}"
            EventRow(
                formatDateTime(it.time) + if (it.automatic) " · авто" else "",
                weatherText(it) + note,
                Icons.Default.Cloud, Teal,
                onClick = { actions.edit(EntryKind.WEATHER, it.id) },
                onDelete = { actions.delete(EntryKind.WEATHER, it.id) },
            )
        }
    }

    if (explain) {
        ConfirmDialog(
            title = "Получить погоду из интернета?",
            text = "Приложение определит примерное местоположение и отправит округлённые координаты (точность около 10 км) сервису open-meteo.com. Записи дневника никуда не отправляются.",
            confirm = "Продолжить",
            onConfirm = {
                explain = false
                launcher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            },
            onDismiss = { explain = false },
        )
    }
}
