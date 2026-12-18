package com.pressurediary.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pressurediary.app.PressureEntry
import com.pressurediary.app.export.formatDateTime
import kotlin.math.abs

class Series(val name: String, val color: Color, val value: (PressureEntry) -> Int)

/**
 * График по времени. data отсортированы по возрастанию. Пунктиром отмечены эпизоды головной боли,
 * нажатие выбирает ближайшее измерение.
 */
@Composable
fun TimeChart(data: List<PressureEntry>, series: List<Series>, markers: List<Long>, selected: Long, unit: String = "", onSelect: (Long) -> Unit) {
    val grid = MaterialTheme.colorScheme.onSurface.copy(alpha = .10f)
    val cursor = MaterialTheme.colorScheme.onSurface.copy(alpha = .45f)
    val values = data.flatMap { entry -> series.map { it.value(entry) } }
    val max = (values.maxOrNull() ?: 0) + 10
    val min = ((values.minOrNull() ?: 0) - 10).coerceAtLeast(0)
    val start = data.first().time
    val span = (data.last().time - start).coerceAtLeast(1L)

    fun x(time: Long, width: Float, pad: Float) = pad + (time - start).toFloat() / span * (width - 2 * pad)

    Text("По вертикали: $unit — сверху $max, снизу $min. Измерений на графике: ${data.size}", color = muted, style = MaterialTheme.typography.bodySmall)
    Canvas(
        Modifier.fillMaxWidth().height(180.dp).pointerInput(data) {
            detectTapGestures { tap ->
                val width = size.width.toFloat()
                val pad = 6.dp.toPx()
                data.minByOrNull { abs(x(it.time, width, pad) - tap.x) }?.let { onSelect(it.id) }
            }
        },
    ) {
        val pad = 6.dp.toPx()
        fun y(value: Int) = size.height - pad - (value - min).toFloat() / (max - min).coerceAtLeast(1) * (size.height - 2 * pad)
        for (i in 0..3) {
            val line = pad + (size.height - 2 * pad) * i / 3
            drawLine(grid, Offset(0f, line), Offset(size.width, line), 1.dp.toPx())
        }
        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
        markers.filter { it in start..data.last().time }.forEach {
            val at = x(it, size.width, pad)
            drawLine(Teal.copy(alpha = .55f), Offset(at, 0f), Offset(at, size.height), 1.5.dp.toPx(), pathEffect = dash)
        }
        series.forEach { s ->
            val path = Path()
            data.forEachIndexed { i, e ->
                val px = x(e.time, size.width, pad)
                val py = y(s.value(e))
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(path, s.color, style = Stroke(2.dp.toPx()))
            if (data.size <= 60) data.forEach { drawCircle(s.color, 3.dp.toPx(), Offset(x(it.time, size.width, pad), y(s.value(it)))) }
        }
        data.firstOrNull { it.id == selected }?.let { e ->
            val at = x(e.time, size.width, pad)
            drawLine(cursor, Offset(at, 0f), Offset(at, size.height), 1.dp.toPx())
            series.forEach { drawCircle(it.color, 6.dp.toPx(), Offset(at, y(it.value(e)))) }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(formatDateTime(start), color = muted, style = MaterialTheme.typography.labelSmall)
        Text("время →", color = muted, style = MaterialTheme.typography.labelSmall)
        Text(formatDateTime(data.last().time), color = muted, style = MaterialTheme.typography.labelSmall)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
        series.forEach {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(it.color, CircleShape))
                Text(" ${it.name}", fontSize = 11.sp, color = muted)
            }
        }
        if (markers.isNotEmpty()) Text("┆ головная боль", fontSize = 11.sp, color = Teal)
    }
}
