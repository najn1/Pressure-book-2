package com.pressurediary.app.ui

import android.text.format.DateFormat
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.pressurediary.app.data.DraftStore
import com.pressurediary.app.data.PressureDraft
import com.pressurediary.app.logic.MeterParser
import com.pressurediary.app.logic.MeterReading
import com.pressurediary.app.logic.ScanErrors
import com.pressurediary.app.logic.ScanFailure
import com.pressurediary.app.logic.ScanStage
import com.pressurediary.app.scan.CameraLog
import androidx.activity.result.PickVisualMediaRequest
import com.pressurediary.app.scan.MeterScanner
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pressurediary.app.PressureEntry
import com.pressurediary.app.logic.DateTimes
import com.pressurediary.app.logic.Validation
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import com.pressurediary.app.HeadacheEntry
import com.pressurediary.app.MedicineEntry
import com.pressurediary.app.WeatherEntry
import com.pressurediary.app.export.formatDateTime
import com.pressurediary.app.export.weatherText
import com.pressurediary.app.logic.Doses
import com.pressurediary.app.logic.Stats
import com.pressurediary.app.logic.Tags
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(title: String, hour: Int, minute: Int, onDismiss: () -> Unit, onPick: (Int, Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimeInput(state = state) },
        confirmButton = { TextButton(onClick = { onPick(state.hour, state.minute) }) { Text("Готово") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun EditorDialog(title: String, onDismiss: () -> Unit, onSave: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp), content = content) },
        confirmButton = { TextButton(onClick = onSave) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateTimeRow(time: Long, onChange: (Long) -> Unit) {
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { pickDate = true }) { Text(SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(time))) }
        OutlinedButton(onClick = { pickTime = true }) { Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(time))) }
    }
    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = DateTimes.toPickerMillis(time, zone))
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(DateTimes.withPickedDate(time, it, zone)) }
                    pickDate = false
                }) { Text("Готово") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Отмена") } },
        ) { DatePicker(state = state) }
    }
    if (pickTime) {
        val clock = Instant.ofEpochMilli(time).atZone(zone)
        TimeDialog("Время", clock.hour, clock.minute, { pickTime = false }) { hour, minute ->
            onChange(DateTimes.withPickedTime(time, hour, minute, zone))
            pickTime = false
        }
    }
}

@Composable
private fun ErrorText(error: String?) {
    if (error != null) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PressureEditorDialog(existing: PressureEntry?, onDismiss: () -> Unit, onSave: (PressureEntry) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Черновик нового измерения переживает временное закрытие формы; у существующей записи его нет.
    val drafts = remember { DraftStore(context) }
    val draft = remember { if (existing == null) drafts.load() else null }
    var draftRestored by rememberSaveable { mutableStateOf(draft != null) }
    var s by rememberSaveable { mutableStateOf(existing?.systolic?.toString() ?: draft?.systolic ?: "") }
    var d by rememberSaveable { mutableStateOf(existing?.diastolic?.toString() ?: draft?.diastolic ?: "") }
    var p by rememberSaveable { mutableStateOf(existing?.pulse?.toString() ?: draft?.pulse ?: "") }
    var note by rememberSaveable { mutableStateOf(existing?.note ?: draft?.note ?: "") }
    var time by rememberSaveable { mutableStateOf(existing?.time ?: System.currentTimeMillis()) }
    // Хранимое значение — по-прежнему число 1–5; у записей без оценки по умолчанию 3, как и раньше.
    var wellbeing by rememberSaveable { mutableStateOf(existing?.wellbeing ?: draft?.wellbeing ?: 3) }
    var tags by rememberSaveable { mutableStateOf(existing?.wellbeingTags ?: draft?.tags ?: emptyList()) }
    var saved by rememberSaveable { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    var scanning by rememberSaveable { mutableStateOf(false) }
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraOpen by rememberSaveable { mutableStateOf(false) }
    var scanError by rememberSaveable { mutableStateOf<String?>(null) }
    // Распознанные значения ждут подтверждения пользователя и в форму сами не попадают.
    var proposal by rememberSaveable { mutableStateOf<String?>(null) }
    val error = Validation.pressureError(s, d, p, time, System.currentTimeMillis())

    // Снимок нужен только для распознавания: после него (успешного или нет) файл удаляется.
    fun finishScan() {
        scanning = false
        cameraFile?.let { File(it).delete() }
        cameraFile = null
    }

    fun recognize(uri: Uri) {
        scanning = true
        scanError = null
        proposal = null
        scope.launch {
            try {
                val bitmap = MeterScanner.loadBitmap(context, uri)
                try {
                    val reading = MeterParser.parse(MeterScanner.recognizeText(bitmap))
                    CameraLog.d(ScanStage.RECOGNIZE, "parsed: empty=${reading.isEmpty} complete=${reading.isComplete}")
                    if (reading.isEmpty) scanError = "На фото не найдены цифры давления. Сфотографируйте дисплей ближе и без бликов или введите значения вручную."
                    else proposal = reading.encode()
                } finally {
                    bitmap.recycle()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ScanFailure) {
                scanError = e.userMessage
            } catch (e: Throwable) {
                CameraLog.e(ScanStage.FINISH, "unexpected scan error", e)
                scanError = ScanErrors.from(ScanStage.FINISH, e).userMessage
            } finally {
                finishScan()
                CameraLog.d(ScanStage.FINISH, "temp file removed")
            }
        }
    }

    LaunchedEffect(s, d, p, note, wellbeing, tags) {
        if (existing == null && !saved) drafts.save(PressureDraft(s, d, p, note, wellbeing, tags))
    }

    // Забытые снимки (например, после остановки приложения во время съёмки) удаляем при открытии формы.
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { MeterScanner.cleanStale(context, cameraFile) } }

    // Галерея — системный Photo Picker (без разрешений); работает независимо от камеры.
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        CameraLog.d(ScanStage.READ_IMAGE, "picker result: ${if (uri == null) "cancelled" else "uri received"}")
        uri?.let(::recognize)
    }

    if (cameraOpen) {
        CameraCaptureDialog(
            onCaptured = { file ->
                cameraOpen = false
                cameraFile = file.absolutePath
                recognize(Uri.fromFile(file))
            },
            onCancel = { cameraOpen = false; CameraLog.d(ScanStage.CAPTURE, "cancelled by user") },
            onFailure = { failure ->
                cameraOpen = false
                scanError = failure.userMessage
            },
        )
    }

    EditorDialog(if (existing == null) "Новое измерение" else "Изменить измерение", onDismiss, {
        submitted = true
        if (error == null) {
            saved = true
            drafts.clear()
        }
        if (error == null) onSave(PressureEntry(existing?.id ?: System.currentTimeMillis(), s.trim().toInt(), d.trim().toInt(), p.trim().toInt(), time, note.trim(), wellbeing, tags))
    }) {
        if (draftRestored) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Восстановлен черновик", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    s = ""; d = ""; p = ""; note = ""; wellbeing = 3; tags = emptyList()
                    drafts.clear(); draftRestored = false
                }) { Text("Очистить") }
            }
        }
        Text("Распознать с тонометра", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = !scanning, onClick = {
                scanError = null
                try {
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                } catch (e: ActivityNotFoundException) {
                    CameraLog.e(ScanStage.READ_IMAGE, "no picker available", e)
                    scanError = "На устройстве нет приложения для выбора фото."
                }
            }) { Text("Галерея") }
            OutlinedButton(enabled = !scanning, onClick = { scanError = null; proposal = null; cameraOpen = true }) { Text("Камера") }
        }
        if (scanning) Text("Распознавание…", color = MaterialTheme.colorScheme.primary)
        scanError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        proposal?.let { MeterReading.decode(it) }?.let { reading ->
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = .10f)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Распознано", style = MaterialTheme.typography.titleSmall)
                    Text("SYS ${reading.systolic ?: "—"} · DIA ${reading.diastolic ?: "—"} · Пульс ${reading.pulse ?: "—"}", style = NumericStyle)
                    Text("Сверьте с дисплеем тонометра: распознавание может ошибаться. Подставить можно и неполные данные.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = {
                            reading.systolic?.let { s = it.toString() }
                            reading.diastolic?.let { d = it.toString() }
                            reading.pulse?.let { p = it.toString() }
                            proposal = null
                        }) { Text("Подставить") }
                        TextButton(onClick = { proposal = null }) { Text("Отклонить") }
                    }
                }
            }
        }
        if (proposal == null) Text("Сверьте значения с дисплеем тонометра: распознавание может ошибаться.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        NumberField("Систолическое (SYS)", s, "верхнее, ${Validation.SYSTOLIC.first}–${Validation.SYSTOLIC.last}") { s = it }
        NumberField("Диастолическое (DIA)", d, "нижнее, ${Validation.DIASTOLIC.first}–${Validation.DIASTOLIC.last}") { d = it }
        NumberField("Пульс", p, "уд/мин, ${Validation.PULSE.first}–${Validation.PULSE.last}") { p = it }
        Text("Самочувствие", style = MaterialTheme.typography.titleSmall)
        WellbeingPicker(wellbeing) { wellbeing = it }
        Text("Состояния и симптомы", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("Головная боль", "Головокружение", "Слабость", "Тошнота", "Усталость", "Стресс", "Норма").forEach { tag ->
                FilterChip(selected = tag in tags, onClick = { tags = if (tag in tags) tags - tag else tags + tag }, label = { Text(tag, fontSize = 11.sp) })
            }
        }
        DateTimeRow(time) { time = it }
        Field("Заметка (необязательно)", note) { note = it }
        if (submitted) ErrorText(error)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagChips(value: String, tags: List<String>, onChange: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        tags.forEach { tag ->
            FilterChip(selected = Tags.contains(value, tag), onClick = { onChange(Tags.toggle(value, tag)) }, label = { Text(tag, fontSize = 12.sp) })
        }
    }
}

@Composable
fun HeadacheEditorDialog(
    existing: HeadacheEntry?,
    pressures: List<PressureEntry>,
    weatherEntries: List<WeatherEntry>,
    onDismiss: () -> Unit,
    onSave: (HeadacheEntry) -> Unit,
) {
    var time by rememberSaveable { mutableStateOf(existing?.time ?: System.currentTimeMillis()) }
    var intensity by rememberSaveable { mutableStateOf((existing?.intensity ?: 4).toFloat()) }
    var duration by rememberSaveable { mutableStateOf(existing?.duration ?: "") }
    var location by rememberSaveable { mutableStateOf(existing?.location ?: "") }
    var symptoms by rememberSaveable { mutableStateOf(existing?.symptoms ?: "") }
    var triggers by rememberSaveable { mutableStateOf(existing?.triggers ?: "") }
    var weather by rememberSaveable {
        // Для нового эпизода подставляется свежая запись о погоде.
        val recent = weatherEntries.firstOrNull { abs(System.currentTimeMillis() - it.time) <= 6 * 3_600_000L }
        mutableStateOf(existing?.weather ?: recent?.let { weatherText(it) } ?: "")
    }
    var note by rememberSaveable { mutableStateOf(existing?.note ?: "") }
    // null — пользователь ещё не выбирал, тогда предлагается ближайшее измерение.
    var chosen by rememberSaveable { mutableStateOf<Long?>(existing?.pressureId) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val link = chosen ?: Stats.nearest(time, pressures, 3 * 3_600_000L)?.id ?: 0L
    val candidates = pressures.filter { abs(it.time - time) <= 12 * 3_600_000L || it.id == link }.sortedBy { abs(it.time - time) }.take(6)
    val error = if (time > System.currentTimeMillis() + 5 * 60_000L) "Дата эпизода не может быть в будущем" else null

    EditorDialog(if (existing == null) "Эпизод головной боли" else "Изменить эпизод", onDismiss, {
        submitted = true
        if (error == null) {
            onSave(HeadacheEntry(existing?.id ?: System.currentTimeMillis(), intensity.roundToInt(), duration.trim(), location.trim(), symptoms.trim(), triggers.trim(), weather.trim(), note.trim(), time, link))
        }
    }) {
        DateTimeRow(time) { time = it }
        Text("Интенсивность: ${intensity.roundToInt()}/10")
        Slider(value = intensity, onValueChange = { intensity = it }, valueRange = 1f..10f, steps = 8)
        Field("Продолжительность", duration) { duration = it }
        Field("Область", location) { location = it }
        TagChips(location, listOf("Лоб", "Виски", "Темя", "Затылок", "Слева", "Справа", "Вся голова")) { location = it }
        Field("Симптомы", symptoms) { symptoms = it }
        TagChips(symptoms, listOf("Тошнота", "Светобоязнь", "Звукобоязнь", "Головокружение", "Нарушение зрения")) { symptoms = it }
        Field("Что было перед этим", triggers) { triggers = it }
        TagChips(triggers, listOf("Стресс", "Недосып", "Кофеин", "Пропуск еды", "Экран", "Нагрузка", "Погода")) { triggers = it }
        Field("Погода и условия", weather) { weather = it }
        Field("Заметки", note) { note = it }
        Text("Связать с измерением", fontSize = 13.sp)
        FilterChip(selected = link == 0L, onClick = { chosen = 0L }, label = { Text("Не связывать") })
        candidates.forEach {
            FilterChip(selected = link == it.id, onClick = { chosen = it.id }, label = { Text("${it.systolic}/${it.diastolic} · ${formatDateTime(it.time)}", fontSize = 12.sp) })
        }
        if (submitted) ErrorText(error)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicineEditorDialog(existing: MedicineEntry?, onDismiss: () -> Unit, onSave: (MedicineEntry) -> Unit) {
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var dose by rememberSaveable { mutableStateOf(existing?.dose ?: "") }
    var schedule by rememberSaveable { mutableStateOf(existing?.schedule ?: "") }
    var note by rememberSaveable { mutableStateOf(existing?.note ?: "") }
    var timesText by rememberSaveable { mutableStateOf(existing?.times?.joinToString(",") ?: "") }
    var remind by rememberSaveable { mutableStateOf(existing?.remind ?: true) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val times = timesText.split(',').mapNotNull { it.toIntOrNull() }

    EditorDialog(if (existing == null) "Новый препарат" else "Изменить препарат", onDismiss, {
        submitted = true
        if (name.isNotBlank()) {
            onSave(MedicineEntry(existing?.id ?: System.currentTimeMillis(), name.trim(), dose.trim(), schedule.trim(), note.trim(), times, remind && times.isNotEmpty()))
        }
    }) {
        Field("Название", name) { name = it }
        Field("Дозировка по назначению", dose) { dose = it }
        Field("Режим (например, после еды)", schedule) { schedule = it }
        Text("Время приёма (ежедневно)", fontSize = 13.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            times.forEach { minute ->
                FilterChip(
                    selected = true,
                    onClick = { timesText = times.filter { it != minute }.joinToString(",") },
                    label = { Text("${Doses.format(minute)}  ✕") },
                )
            }
        }
        OutlinedButton(onClick = { picking = true }) { Text("Добавить время") }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(checked = remind && times.isNotEmpty(), enabled = times.isNotEmpty(), onCheckedChange = { remind = it })
            Text("Напоминать")
        }
        Field("Заметка", note) { note = it }
        if (submitted && name.isBlank()) ErrorText("Введите название")
    }
    if (picking) {
        TimeDialog("Время приёма", 9, 0, { picking = false }) { hour, minute ->
            timesText = (times + (hour * 60 + minute)).distinct().sorted().joinToString(",")
            picking = false
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeatherEditorDialog(existing: WeatherEntry?, onDismiss: () -> Unit, onSave: (WeatherEntry) -> Unit) {
    fun text(value: Double?) = value?.toString()?.removeSuffix(".0") ?: ""
    var time by rememberSaveable { mutableStateOf(existing?.time ?: System.currentTimeMillis()) }
    var temperature by rememberSaveable { mutableStateOf(text(existing?.temperature)) }
    var pressure by rememberSaveable { mutableStateOf(text(existing?.pressureMmHg)) }
    var humidity by rememberSaveable { mutableStateOf(existing?.humidity?.toString() ?: "") }
    var condition by rememberSaveable { mutableStateOf(existing?.condition ?: "") }
    var change by rememberSaveable { mutableStateOf(existing?.change ?: "") }
    var note by rememberSaveable { mutableStateOf(existing?.note ?: "") }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val error = Validation.optionalNumberError("Температура", temperature, -90.0..60.0)
        ?: Validation.optionalNumberError("Давление", pressure, 400.0..900.0)
        ?: Validation.optionalNumberError("Влажность", humidity, 0.0..100.0)
        ?: if (listOf(temperature, pressure, humidity, condition, change, note).all { it.isBlank() }) "Заполните хотя бы одно поле" else null

    EditorDialog(if (existing == null) "Погода" else "Изменить запись о погоде", onDismiss, {
        submitted = true
        if (error == null) {
            onSave(
                WeatherEntry(
                    existing?.id ?: System.currentTimeMillis(), time, Validation.parseNumber(temperature), Validation.parseNumber(pressure),
                    Validation.parseNumber(humidity)?.roundToInt(), condition.trim(), change.trim(), note.trim(), existing?.automatic ?: false,
                ),
            )
        }
    }) {
        DateTimeRow(time) { time = it }
        DecimalField("Температура, °C", temperature) { temperature = it }
        DecimalField("Атмосферное давление, мм рт. ст.", pressure) { pressure = it }
        DecimalField("Влажность, %", humidity) { humidity = it }
        Field("Погодные условия", condition) { condition = it }
        TagChips(condition, listOf("Ясно", "Пасмурно", "Дождь", "Снег", "Ветер", "Гроза", "Туман")) { condition = it }
        Field("Изменения погоды", change) { change = it }
        TagChips(change, listOf("Потепление", "Похолодание", "Давление растёт", "Давление падает")) { change = it }
        Field("Заметка", note) { note = it }
        if (submitted) ErrorText(error)
    }
}

@Composable
private fun NumberField(label: String, value: String, hint: String? = null, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onChange(text.filter { it.isDigit() }.take(3)) },
        label = { Text(label) },
        supportingText = hint?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun DecimalField(label: String, value: String, onChange: (String) -> Unit) {
    // Обычная клавиатура: на цифровой у части телефонов нет знака минус.
    OutlinedTextField(value = value, onValueChange = { onChange(it.take(7)) }, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
}
