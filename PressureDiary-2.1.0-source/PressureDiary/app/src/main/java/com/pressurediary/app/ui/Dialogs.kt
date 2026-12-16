package com.pressurediary.app.ui

import android.text.format.DateFormat
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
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
    var s by rememberSaveable { mutableStateOf(existing?.systolic?.toString() ?: "") }
    var d by rememberSaveable { mutableStateOf(existing?.diastolic?.toString() ?: "") }
    var p by rememberSaveable { mutableStateOf(existing?.pulse?.toString() ?: "") }
    var note by rememberSaveable { mutableStateOf(existing?.note ?: "") }
    var time by rememberSaveable { mutableStateOf(existing?.time ?: System.currentTimeMillis()) }
    var wellbeing by rememberSaveable { mutableStateOf(existing?.wellbeing ?: 3) }
    var tags by rememberSaveable { mutableStateOf(existing?.wellbeingTags ?: emptyList()) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    var scanning by rememberSaveable { mutableStateOf(false) }
    val error = Validation.pressureError(s, d, p, time, System.currentTimeMillis())
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }

    fun recognize(uri: Uri) {
        scanning = true
        try {
            val image = InputImage.fromFilePath(context, uri)
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(image)
                .addOnSuccessListener { result ->
                    val numbers = Regex("\\d{2,3}").findAll(result.text).mapNotNull { it.value.toIntOrNull() }.toList()
                    // Предлагаем распознанные значения только как черновик: пользователь сверяет их с экраном тонометра.
                    val sys = numbers.firstOrNull { it in 70..260 }
                    val dia = numbers.firstOrNull { it in 35..160 && (sys == null || it < sys) }
                    val pulse = numbers.firstOrNull { it in 35..220 && it != sys && it != dia }
                    if (sys != null) s = sys.toString()
                    if (dia != null) d = dia.toString()
                    if (pulse != null) p = pulse.toString()
                    Toast.makeText(context, if (sys != null && dia != null) "Проверьте распознанные цифры перед сохранением" else "Не удалось уверенно распознать все значения — введите их вручную", Toast.LENGTH_LONG).show()
                }
                .addOnFailureListener { Toast.makeText(context, "Не удалось распознать изображение", Toast.LENGTH_LONG).show() }
                .addOnCompleteListener {
                    scanning = false
                    cameraFile?.let { File(it).delete() }; cameraFile = null
                }
        } catch (_: Exception) {
            scanning = false
            cameraFile?.let { File(it).delete() }; cameraFile = null
            Toast.makeText(context, "Не удалось открыть изображение", Toast.LENGTH_LONG).show()
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let(::recognize) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val path = cameraFile
        if (ok && path != null) recognize(File(path).let { FileProvider.getUriForFile(context, "${context.packageName}.provider", it) })
        else { path?.let { File(it).delete() }; cameraFile = null }
    }

    EditorDialog(if (existing == null) "Новое измерение" else "Изменить измерение", onDismiss, {
        submitted = true
        if (error == null) onSave(PressureEntry(existing?.id ?: System.currentTimeMillis(), s.trim().toInt(), d.trim().toInt(), p.trim().toInt(), time, note.trim(), wellbeing, tags))
    }) {
        Text("Распознать с тонометра", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = !scanning, onClick = { gallery.launch("image/*") }) { Text("Галерея") }
            OutlinedButton(enabled = !scanning, onClick = {
                try {
                    val file = File(context.cacheDir, "pressure_scan_${System.currentTimeMillis()}.jpg")
                    file.createNewFile(); cameraFile = file.absolutePath
                    camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.provider", file))
                } catch (_: Exception) { Toast.makeText(context, "Камера недоступна", Toast.LENGTH_SHORT).show() }
            }) { Text("Камера") }
        }
        if (scanning) Text("Распознавание…", color = MaterialTheme.colorScheme.primary)
        Text("Сверьте значения с дисплеем тонометра: распознавание может ошибаться.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        NumberField("Систолическое (SYS)", s) { s = it }
        NumberField("Диастолическое (DIA)", d) { d = it }
        NumberField("Пульс", p) { p = it }
        Text("Самочувствие", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            (1..5).forEach { value -> FilterChip(selected = wellbeing == value, onClick = { wellbeing = value }, label = { Text(value.toString()) }) }
        }
        Text("1 — очень плохое, 5 — отличное", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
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
private fun NumberField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onChange(text.filter { it.isDigit() }.take(3)) },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
