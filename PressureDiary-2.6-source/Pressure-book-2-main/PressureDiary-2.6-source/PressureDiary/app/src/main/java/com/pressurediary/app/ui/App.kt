package com.pressurediary.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pressurediary.app.DiaryState
import com.pressurediary.app.DiaryViewModel
import com.pressurediary.app.logic.Doses
import com.pressurediary.app.update.UpdateViewModel

enum class EntryKind { PRESSURE, HEADACHE, MEDICINE, WEATHER, INTAKE }

/** id = 0 означает новую запись. */
class Actions(val edit: (EntryKind, Long) -> Unit, val delete: (EntryKind, Long) -> Unit)

const val TAB_HOME = 0
const val TAB_PRESSURE = 1
const val TAB_HEADACHE = 2
const val TAB_MEDICINES = 3
const val TAB_STATS = 4
const val TAB_SETTINGS = 5
private const val SCREEN_WEATHER = 6

@Composable
fun PressureDiaryApp(model: DiaryViewModel = viewModel(), updates: UpdateViewModel = viewModel()) {
    val state by model.state.collectAsState()
    val message by model.message.collectAsState()
    val context = LocalContext.current
    val access = rememberNotificationAccess(model)
    var tab by rememberSaveable { mutableStateOf(TAB_HOME) }
    var weatherOpen by rememberSaveable { mutableStateOf(false) }
    var editKind by rememberSaveable { mutableStateOf<EntryKind?>(null) }
    var editId by rememberSaveable { mutableStateOf(0L) }
    var deleteKind by rememberSaveable { mutableStateOf<EntryKind?>(null) }
    var deleteId by rememberSaveable { mutableStateOf(0L) }
    val screens = rememberSaveableStateHolder()

    val actions = Actions(
        edit = { kind, id ->
            editId = id
            editKind = kind
        },
        delete = { kind, id ->
            deleteId = id
            deleteKind = kind
        },
    )

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            model.clearMessage()
        }
    }

    LaunchedEffect(Unit) { updates.autoCheck() }

    BackHandler(enabled = weatherOpen || tab != TAB_HOME) {
        if (weatherOpen) weatherOpen = false else tab = TAB_HOME
    }

    DiaryTheme(state.themeMode) {
        Box(Modifier.fillMaxSize().glassBackground(state.themeMode)) {
            Scaffold(
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onBackground,
                bottomBar = {
                    GlassNavigation(tab) {
                        tab = it
                        weatherOpen = false
                    }
                },
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    Crossfade(targetState = if (weatherOpen) SCREEN_WEATHER else tab, animationSpec = tween(durationMillis = 280), label = "screen") { screen ->
                        screens.SaveableStateProvider(screen) {
                            when (screen) {
                                TAB_HOME -> HomeScreen(state, actions, openTab = { tab = it }, openWeather = { weatherOpen = true })
                                TAB_PRESSURE -> PressureScreen(state, actions)
                                TAB_HEADACHE -> HeadacheScreen(state, actions)
                                TAB_MEDICINES -> MedicinesScreen(model, state, actions, access)
                                TAB_STATS -> StatsScreen(state, actions)
                                TAB_SETTINGS -> SettingsScreen(model, state, access, openWeather = { weatherOpen = true })
                                else -> WeatherScreen(model, state, actions, onBack = { weatherOpen = false })
                            }
                        }
                    }
                }
            }
        }

        UpdatePromptDialog(updates)
        editKind?.let { kind ->
            Editor(model, state, access, kind, editId) { editKind = null }
        }
        deleteKind?.let { kind ->
            val description = describe(state, kind, deleteId)
            if (description != null) {
                ConfirmDialog(
                    title = "Удалить запись?",
                    text = "$description\nОтменить удаление будет нельзя.",
                    confirm = "Удалить",
                    onConfirm = {
                        when (kind) {
                            EntryKind.PRESSURE -> model.deletePressure(deleteId)
                            EntryKind.HEADACHE -> model.deleteHeadache(deleteId)
                            EntryKind.MEDICINE -> model.deleteMedicine(deleteId)
                            EntryKind.WEATHER -> model.deleteWeather(deleteId)
                            EntryKind.INTAKE -> model.deleteIntake(deleteId)
                        }
                        deleteKind = null
                    },
                    onDismiss = { deleteKind = null },
                )
            }
        }
    }
}

private fun describe(state: DiaryState, kind: EntryKind, id: Long): String? = when (kind) {
    EntryKind.PRESSURE -> state.pressures.firstOrNull { it.id == id }?.let { "Давление ${it.systolic}/${it.diastolic}, пульс ${it.pulse}." }
    EntryKind.HEADACHE -> state.headaches.firstOrNull { it.id == id }?.let { "Эпизод головной боли, интенсивность ${it.intensity}/10." }
    EntryKind.MEDICINE -> state.medicines.firstOrNull { it.id == id }?.let { "${it.name}. История отметок сохранится." }
    EntryKind.WEATHER -> state.weather.firstOrNull { it.id == id }?.let { "Запись о погоде." }
    EntryKind.INTAKE -> state.intakes.firstOrNull { it.id == id }?.let { "Отметка: ${it.name}, ${it.plannedMinute.takeIf { m -> m >= 0 }?.let { m -> Doses.format(m) } ?: "вне расписания"}." }
}

@Composable
private fun Editor(model: DiaryViewModel, state: DiaryState, access: NotificationAccess, kind: EntryKind, id: Long, close: () -> Unit) {
    when (kind) {
        EntryKind.PRESSURE -> PressureEditorDialog(state.pressures.firstOrNull { it.id == id }, close) {
            model.savePressure(it)
            close()
        }
        EntryKind.HEADACHE -> HeadacheEditorDialog(state.headaches.firstOrNull { it.id == id }, state.pressures, state.weather, close) {
            model.saveHeadache(it)
            close()
        }
        EntryKind.MEDICINE -> MedicineEditorDialog(state.medicines.firstOrNull { it.id == id }, close) {
            model.saveMedicine(it)
            if (it.remind && !access.allowed) access.ask()
            close()
        }
        EntryKind.WEATHER -> WeatherEditorDialog(state.weather.firstOrNull { it.id == id }, close) {
            model.saveWeather(it)
            close()
        }
        EntryKind.INTAKE -> Unit
    }
}

@Composable
private fun GlassNavigation(selected: Int, onSelect: (Int) -> Unit) {
    val items = listOf(
        "Главная" to Icons.Default.Home,
        "Давление" to Icons.Default.FavoriteBorder,
        "Боль" to Icons.Default.Bolt,
        "Лекарства" to Icons.Default.Medication,
        "Графики" to Icons.AutoMirrored.Filled.ShowChart,
        "Настройки" to Icons.Default.Settings,
    )
    // На узком экране или с крупным шрифтом шесть подписей не помещаются.
    val showLabels = LocalConfiguration.current.screenWidthDp >= 360 && LocalDensity.current.fontScale <= 1.15f
    Surface(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = .78f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = glassBorder(),
    ) {
        Row(Modifier.padding(4.dp).selectableGroup()) {
            items.forEachIndexed { index, (label, icon) ->
                val active = selected == index
                val tint by animateColorAsState(if (active) MaterialTheme.colorScheme.primary else muted, label = "navTint")
                val highlight by animateColorAsState(if (active) MaterialTheme.colorScheme.primary.copy(alpha = .14f) else Color.Transparent, label = "navHighlight")
                Column(
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(26.dp))
                        .background(highlight)
                        .selectable(selected = active, role = Role.Tab, onClick = { onSelect(index) })
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(icon, contentDescription = if (showLabels) null else label, tint = tint)
                    if (showLabels) Text(label, fontSize = 10.sp, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
