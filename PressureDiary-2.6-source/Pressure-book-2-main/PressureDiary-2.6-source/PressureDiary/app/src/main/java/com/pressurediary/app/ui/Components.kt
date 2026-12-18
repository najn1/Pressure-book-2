package com.pressurediary.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pressurediary.app.logic.Period
import com.pressurediary.app.logic.Stats
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

val muted: Color
    @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

@Composable
fun glassBorder(): BorderStroke {
    val dark = MaterialTheme.colorScheme.onSurface.red > .5f
    return BorderStroke(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = if (dark) .28f else .95f), Color.White.copy(alpha = if (dark) .04f else .35f))))
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = glassBorder(),
    ) {
        // Полупрозрачная «стеклянная» заливка: сверху светлее, снизу плотнее.
        val surface = MaterialTheme.colorScheme.surface
        Column(
            Modifier.background(Brush.verticalGradient(listOf(surface.copy(alpha = .74f), surface.copy(alpha = .58f)))).padding(17.dp),
            content = content,
        )
    }
}

@Composable
fun ScreenList(content: LazyListScope.() -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
fun ScreenTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium)
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge)
}

@Composable
fun AddButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp, pressedElevation = 1.dp),
    ) {
        Icon(Icons.Default.Add, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(text)
    }
}

@Composable
fun ActionTile(title: String, icon: ImageVector, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    GlassCard(modifier.clip(RoundedCornerShape(26.dp)).clickable(onClick = onClick)) {
        Icon(icon, contentDescription = null, tint = tint)
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(top = 9.dp))
    }
}

@Composable
fun EventRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    onClick: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val modifier = Modifier.fillMaxWidth()
    GlassCard(if (onClick == null) modifier else modifier.clip(RoundedCornerShape(26.dp)).clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = tint.copy(alpha = .14f)) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.padding(11.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = NumericStyle)
                if (subtitle.isNotBlank()) Text(subtitle, color = muted, style = MaterialTheme.typography.bodySmall)
            }
            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                trailing()
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) { Icon(Icons.Default.DeleteOutline, contentDescription = "Удалить", tint = muted) }
            }
        }
    }
}

@Composable
fun EmptyCard(title: String, subtitle: String) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text(title, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = muted, fontSize = 13.sp)
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

/** Выбранный период; значения переживают поворот экрана и переключение вкладок. */
class PeriodFilter(val period: Period, val fromDay: Long, val toDay: Long, val set: (Period, Long, Long) -> Unit) {
    fun range(): LongRange = Stats.range(period, System.currentTimeMillis(), ZoneId.systemDefault(), fromDay, toDay)

    fun title(): String = when (period) {
        Period.ALL -> "всё время"
        Period.CUSTOM -> "${formatDay(minOf(fromDay, toDay))} – ${formatDay(maxOf(fromDay, toDay))}"
        else -> "последние ${period.days} дней"
    }
}

fun formatDay(day: Long): String = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))

@Composable
fun rememberPeriodFilter(initial: Period): PeriodFilter {
    val today = LocalDate.now().toEpochDay()
    var period by rememberSaveable { mutableStateOf(initial) }
    var from by rememberSaveable { mutableStateOf(today - 29) }
    var to by rememberSaveable { mutableStateOf(today) }
    return PeriodFilter(period, from, to) { p, f, t ->
        period = p
        from = f
        to = t
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeriodSelector(filter: PeriodFilter) {
    // 0 — закрыто, 1 — выбор начала, 2 — выбор конца.
    var picking by rememberSaveable { mutableStateOf(0) }
    Column {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Period.values().forEach { p ->
                FilterChip(selected = filter.period == p, onClick = { filter.set(p, filter.fromDay, filter.toDay) }, label = { Text(p.title) })
            }
        }
        if (filter.period == Period.CUSTOM) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { picking = 1 }) { Text("С ${formatDay(filter.fromDay)}") }
                OutlinedButton(onClick = { picking = 2 }) { Text("По ${formatDay(filter.toDay)}") }
            }
        }
    }
    if (picking != 0) {
        DayPicker(
            day = if (picking == 1) filter.fromDay else filter.toDay,
            onDismiss = { picking = 0 },
            onPick = {
                if (picking == 1) filter.set(Period.CUSTOM, it, filter.toDay) else filter.set(Period.CUSTOM, filter.fromDay, it)
                picking = 0
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPicker(day: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = day * 86_400_000L)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(state.selectedDateMillis?.let { it / 86_400_000L } ?: day) }) { Text("Готово") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    ) { DatePicker(state = state) }
}
