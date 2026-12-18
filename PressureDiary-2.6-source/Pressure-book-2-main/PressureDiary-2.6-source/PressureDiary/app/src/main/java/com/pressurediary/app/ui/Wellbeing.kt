package com.pressurediary.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pressurediary.app.ThemeMode
import com.pressurediary.app.logic.WellbeingScale

/** Как показывать оценку: смайлики на всех темах, кроме Warm Beige, где живут котики. */
enum class WellbeingStyle { EMOJI, CATS }

fun wellbeingStyle(mode: ThemeMode): WellbeingStyle = if (mode == ThemeMode.WARM_BEIGE) WellbeingStyle.CATS else WellbeingStyle.EMOJI

/** Лицо для оценки 1–5 в стиле текущей темы. Хранимое число не меняется. */
@Composable
fun WellbeingFace(score: Int, style: WellbeingStyle, size: Dp, modifier: Modifier = Modifier) {
    val value = WellbeingScale.clamp(score)
    when (style) {
        WellbeingStyle.EMOJI -> {
            // Размер задаётся в dp и переводится в sp с учётом масштаба шрифта, чтобы эмодзи не вылезал из ячейки.
            val glyph = with(LocalDensity.current) { (size * 0.72f).toSp() }
            Box(modifier.size(size), contentAlignment = Alignment.Center) {
                Text(WellbeingScale.emoji(value), fontSize = glyph, lineHeight = glyph * 1.2f, textAlign = TextAlign.Center)
            }
        }
        WellbeingStyle.CATS -> Canvas(modifier.size(size)) { drawCat(value) }
    }
}

/** Небольшое лицо оценки для списков и статистики; стиль берётся из выбранной темы. */
@Composable
fun WellbeingBadge(score: Int, size: Dp = 28.dp, modifier: Modifier = Modifier) {
    WellbeingFace(score, wellbeingStyle(LocalThemeMode.current), size, modifier.semantics { contentDescription = "Самочувствие: ${WellbeingScale.label(score)}" })
}

/** Выбор оценки. Выбранный вариант увеличивается и получает подсветку, остальные приглушены, но различимы. */
@Composable
fun WellbeingPicker(value: Int, onChange: (Int) -> Unit) {
    val style = wellbeingStyle(LocalThemeMode.current)
    val selected = WellbeingScale.clamp(value)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (WellbeingScale.MIN..WellbeingScale.MAX).forEach { score ->
                WellbeingOption(score, style, selected == score, Modifier.weight(1f)) { onChange(score) }
            }
        }
        Text("${WellbeingScale.label(selected)} · $selected/5", style = MaterialTheme.typography.labelMedium, color = muted)
    }
}

@Composable
private fun WellbeingOption(score: Int, style: WellbeingStyle, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (active) 1.14f else .86f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "wellbeingScale")
    val alpha by animateFloatAsState(if (active) 1f else .5f, label = "wellbeingAlpha")
    val primary = MaterialTheme.colorScheme.primary
    val fill by animateColorAsState(if (active) primary.copy(alpha = .16f) else Color.Transparent, label = "wellbeingBackground")
    val ring by animateColorAsState(if (active) primary else Color.Transparent, label = "wellbeingBorder")
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier.aspectRatio(1f).clip(shape).background(fill).border(2.dp, ring, shape)
            .selectable(selected = active, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = "${WellbeingScale.label(score)}, $score из 5" },
        contentAlignment = Alignment.Center,
    ) {
        WellbeingFace(score, style, 34.dp, Modifier.graphicsLayer { scaleX = scale; scaleY = scale; this.alpha = alpha })
    }
}

// ---------- Котики ----------
// Один рисунок, пять выражений: меняются глаза, рот, уши и тон шерсти (от серо-голубого к тёплому рыжему).

private val CatFur = listOf(Color(0xFFB7BCC6), Color(0xFFD3B29A), Color(0xFFE6C49A), Color(0xFFF0B873), Color(0xFFF7A94A))
private val CatLine = Color(0xFF5A4334)
private val CatPink = Color(0xFFF2A0AC)
private val CatTear = Color(0xFF7DB9EA)

private fun DrawScope.drawCat(score: Int) {
    val s = size.minDimension
    fun p(x: Float, y: Float) = Offset(x * s, y * s)
    val line = s * .032f
    val outline = Stroke(width = line, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val fur = CatFur[score - 1]

    // Уши: у грустных опущены в стороны, у весёлых торчат вверх.
    val tipY = when (score) { 1 -> .26f; 2 -> .18f; else -> .08f }
    val tipDx = if (score == 1) -.08f else if (score == 2) -.03f else 0f
    fun ear(mirror: Boolean) {
        fun x(v: Float) = if (mirror) 1f - v else v
        val a = p(x(.13f), .50f)
        val tip = p(x(.17f + tipDx), tipY)
        val b = p(x(.45f), .27f)
        val path = Path().apply { moveTo(a.x, a.y); lineTo(tip.x, tip.y); lineTo(b.x, b.y); close() }
        drawPath(path, fur)
        val cx = (a.x + tip.x + b.x) / 3f
        val cy = (a.y + tip.y + b.y) / 3f
        fun shrink(o: Offset) = Offset(cx + (o.x - cx) * .52f, cy + (o.y - cy) * .52f)
        val inner = Path().apply { val ia = shrink(a); val itip = shrink(tip); val ib = shrink(b); moveTo(ia.x, ia.y); lineTo(itip.x, itip.y); lineTo(ib.x, ib.y); close() }
        drawPath(inner, CatPink.copy(alpha = .75f))
        drawPath(path, CatLine, style = outline)
    }
    ear(false); ear(true)

    // Голова.
    drawOval(fur, topLeft = p(.09f, .24f), size = Size(.82f * s, .68f * s))
    drawOval(CatLine, topLeft = p(.09f, .24f), size = Size(.82f * s, .68f * s), style = outline)

    // Румянец у весёлых котиков.
    if (score >= 4) {
        drawOval(CatPink.copy(alpha = .55f), topLeft = p(.17f, .62f), size = Size(.16f * s, .10f * s))
        drawOval(CatPink.copy(alpha = .55f), topLeft = p(.67f, .62f), size = Size(.16f * s, .10f * s))
    }

    // Глаза.
    val eyeY = .52f
    val leftEye = p(.34f, eyeY)
    val rightEye = p(.66f, eyeY)
    val r = s * .05f
    when (score) {
        1 -> { // крестики: совсем плохо
            listOf(leftEye, rightEye).forEach { c ->
                drawLine(CatLine, Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r), line, StrokeCap.Round)
                drawLine(CatLine, Offset(c.x - r, c.y + r), Offset(c.x + r, c.y - r), line, StrokeCap.Round)
            }
            drawCircle(CatTear, radius = s * .035f, center = p(.27f, .66f))
        }
        2 -> { // круглые глаза и грустные бровки
            listOf(leftEye, rightEye).forEach { c -> drawCircle(CatLine, radius = r, center = c); drawCircle(Color.White, radius = r * .35f, center = Offset(c.x - r * .3f, c.y - r * .3f)) }
            drawLine(CatLine, p(.26f, .40f), p(.40f, .44f), line * .8f, StrokeCap.Round)
            drawLine(CatLine, p(.74f, .40f), p(.60f, .44f), line * .8f, StrokeCap.Round)
        }
        3 -> listOf(leftEye, rightEye).forEach { c -> drawCircle(CatLine, radius = r, center = c) }
        4 -> listOf(leftEye, rightEye).forEach { c -> drawCircle(CatLine, radius = r * 1.2f, center = c); drawCircle(Color.White, radius = r * .42f, center = Offset(c.x - r * .35f, c.y - r * .35f)) }
        else -> listOf(leftEye, rightEye).forEach { c -> // счастливые закрытые дуги «^ ^»
            drawArc(CatLine, startAngle = 200f, sweepAngle = 140f, useCenter = false, topLeft = Offset(c.x - r * 1.5f, c.y - r * 1.2f), size = Size(r * 3f, r * 2.4f), style = outline)
        }
    }

    // Нос.
    val nose = Path().apply { moveTo(.46f * s, .60f * s); lineTo(.54f * s, .60f * s); lineTo(.5f * s, .645f * s); close() }
    drawPath(nose, CatPink)

    // Рот.
    val mouth = Stroke(width = line * .85f, cap = StrokeCap.Round)
    when (score) {
        1 -> { // грустная «ω» вверх тормашками
            drawArc(CatLine, 180f, 180f, false, p(.38f, .72f), Size(.12f * s, .10f * s), style = mouth)
            drawArc(CatLine, 180f, 180f, false, p(.50f, .72f), Size(.12f * s, .10f * s), style = mouth)
        }
        2 -> {
            drawLine(CatLine, p(.5f, .645f), p(.5f, .69f), line * .85f, StrokeCap.Round)
            drawArc(CatLine, 180f, 180f, false, p(.41f, .70f), Size(.09f * s, .07f * s), style = mouth)
            drawArc(CatLine, 180f, 180f, false, p(.50f, .70f), Size(.09f * s, .07f * s), style = mouth)
        }
        3 -> {
            drawLine(CatLine, p(.5f, .645f), p(.5f, .70f), line * .85f, StrokeCap.Round)
            drawLine(CatLine, p(.43f, .71f), p(.57f, .71f), line * .85f, StrokeCap.Round)
        }
        4 -> {
            drawLine(CatLine, p(.5f, .645f), p(.5f, .68f), line * .85f, StrokeCap.Round)
            drawArc(CatLine, 0f, 180f, false, p(.40f, .62f), Size(.10f * s, .10f * s), style = mouth)
            drawArc(CatLine, 0f, 180f, false, p(.50f, .62f), Size(.10f * s, .10f * s), style = mouth)
        }
        else -> { // открытая улыбка с язычком
            drawArc(Color(0xFF8E3B3B), 0f, 180f, true, p(.40f, .63f), Size(.20f * s, .20f * s))
            drawArc(CatPink, 0f, 180f, true, p(.45f, .73f), Size(.10f * s, .08f * s))
            drawArc(CatLine, 0f, 180f, false, p(.40f, .63f), Size(.20f * s, .20f * s), style = mouth)
        }
    }

    // Усы.
    val whisker = CatLine.copy(alpha = .5f)
    val w = line * .6f
    drawLine(whisker, p(.20f, .64f), p(.03f, .60f), w, StrokeCap.Round)
    drawLine(whisker, p(.20f, .70f), p(.03f, .73f), w, StrokeCap.Round)
    drawLine(whisker, p(.80f, .64f), p(.97f, .60f), w, StrokeCap.Round)
    drawLine(whisker, p(.80f, .70f), p(.97f, .73f), w, StrokeCap.Round)
}
