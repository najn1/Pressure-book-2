package com.pressurediary.app.export

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.pressurediary.app.HeadacheEntry
import com.pressurediary.app.Intake
import com.pressurediary.app.MedicineEntry
import com.pressurediary.app.PressureEntry
import com.pressurediary.app.WeatherEntry
import com.pressurediary.app.logic.Csv
import com.pressurediary.app.logic.Doses
import com.pressurediary.app.logic.Stats
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatDateTime(time: Long): String = SimpleDateFormat("dd.MM.yyyy · HH:mm", Locale.getDefault()).format(Date(time))

class Report(
    val periodTitle: String,
    val pressures: List<PressureEntry>,
    val headaches: List<HeadacheEntry>,
    val medicines: List<MedicineEntry>,
    val intakes: List<Intake>,
    val weather: List<WeatherEntry>,
    /** Все измерения, чтобы найти связанные с эпизодами даже за границей периода. */
    val allPressures: List<PressureEntry>,
)

fun weatherText(w: WeatherEntry): String = listOfNotNull(
    w.condition.ifBlank { null },
    w.temperature?.let { String.format(Locale.getDefault(), "%.1f °C", it) },
    w.pressureMmHg?.let { String.format(Locale.getDefault(), "%.0f мм рт. ст.", it) },
    w.humidity?.let { "влажность $it%" },
    w.change.ifBlank { null },
).joinToString(", ")

fun writeCsv(context: Context, r: Report): File {
    val text = buildString {
        append(Csv.BOM)
        append(Csv.row("type", "date", "SYS", "DIA", "pulse", "intensity", "duration", "location", "symptoms", "triggers", "weather", "medicine", "dose", "schedule", "status", "temperature", "atm_pressure_mmHg", "humidity", "notes"))
        fun row(type: String, time: Long?, cells: Map<Int, String>) {
            val values = Array(19) { "" }
            values[0] = type
            if (time != null) values[1] = formatDateTime(time)
            cells.forEach { (index, value) -> values[index] = value }
            append(Csv.row(*values))
        }
        r.pressures.forEach { row("pressure", it.time, mapOf(2 to "${it.systolic}", 3 to "${it.diastolic}", 4 to "${it.pulse}", 18 to it.note)) }
        r.headaches.forEach { row("headache", it.time, mapOf(5 to "${it.intensity}", 6 to it.duration, 7 to it.location, 8 to it.symptoms, 9 to it.triggers, 10 to it.weather, 18 to it.note)) }
        r.medicines.forEach { row("medicine", null, mapOf(11 to it.name, 12 to it.dose, 13 to scheduleText(it), 18 to it.note)) }
        r.intakes.forEach { row("intake", it.time, mapOf(11 to it.name, 12 to it.dose, 14 to if (it.taken) "принято" else "пропущено")) }
        r.weather.forEach {
            row("weather", it.time, mapOf(10 to listOf(it.condition, it.change).filter { s -> s.isNotBlank() }.joinToString(", "), 15 to (it.temperature?.toString() ?: ""), 16 to (it.pressureMmHg?.toString() ?: ""), 17 to (it.humidity?.toString() ?: ""), 18 to it.note))
        }
    }
    return File(context.cacheDir, "pressure-diary.csv").apply { writeText(text, Charsets.UTF_8) }
}

private fun scheduleText(m: MedicineEntry) = (listOf(m.schedule) + m.times.map { Doses.format(it) }).filter { it.isNotBlank() }.joinToString(", ")

private const val PAGE_WIDTH = 595
private const val PAGE_HEIGHT = 842
private const val MARGIN = 40f
private const val BOTTOM = PAGE_HEIGHT - 55f

/** Пишет абзацы с переносом строк и открывает новые страницы по мере заполнения. */
private class PdfWriter(private val document: PdfDocument) {
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private var number = 0
    private lateinit var page: PdfDocument.Page
    private var y = 0f

    init {
        newPage()
    }

    private fun newPage() {
        number++
        page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, number).create())
        y = MARGIN
    }

    private fun style(size: Float, bold: Boolean, color: Int) {
        paint.textSize = size
        paint.isFakeBoldText = bold
        paint.color = color
    }

    private fun closePage() {
        style(9f, false, android.graphics.Color.GRAY)
        page.canvas.drawText("Pressure Diary · стр. $number", MARGIN, PAGE_HEIGHT - 28f, paint)
        document.finishPage(page)
    }

    fun paragraph(text: String, size: Float = 11f, bold: Boolean = false, gap: Float = 5f, color: Int = android.graphics.Color.BLACK) {
        style(size, bold, color)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, (PAGE_WIDTH - 2 * MARGIN).toInt()).build()
        for (line in 0 until layout.lineCount) {
            val height = (layout.getLineBottom(line) - layout.getLineTop(line)).toFloat()
            if (y + height > BOTTOM) {
                closePage()
                newPage()
                style(size, bold, color)
            }
            val baseline = y + layout.getLineBaseline(line) - layout.getLineTop(line)
            page.canvas.drawText(text.substring(layout.getLineStart(line), layout.getLineEnd(line)).trimEnd('\n'), MARGIN, baseline, paint)
            y += height
        }
        y += gap
    }

    fun section(title: String) {
        // Заголовок не должен остаться один внизу страницы.
        if (y > BOTTOM - 70f) {
            closePage()
            newPage()
        }
        y += 8f
        paragraph(title, 15f, bold = true, gap = 4f, color = 0xFF2F4A8A.toInt())
        val line = Paint().apply { color = 0xFFC9D3EA.toInt(); strokeWidth = 1f }
        page.canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, line)
        y += 8f
    }

    fun finish() = closePage()
}

private fun extra(label: String, value: String) = if (value.isBlank()) "" else "\n    $label: $value"

fun writePdf(context: Context, r: Report): File {
    val document = PdfDocument()
    try {
        val writer = PdfWriter(document)
        writer.paragraph("Pressure Diary — дневник здоровья", 20f, bold = true)
        writer.paragraph("Период: ${r.periodTitle}. Создан: ${formatDateTime(System.currentTimeMillis())}", 10f)
        writer.paragraph("Отчёт содержит только записи пользователя и не является медицинским заключением.", 9f)

        Stats.summary(r.pressures.map { it.systolic })?.let { s ->
            val d = Stats.summary(r.pressures.map { it.diastolic })!!
            val p = Stats.summary(r.pressures.map { it.pulse })!!
            writer.section("Сводка")
            writer.paragraph("Измерений: ${s.count}. Среднее: ${s.average}/${d.average}, пульс ${p.average}.\nSYS ${s.min}–${s.max}, DIA ${d.min}–${d.max}, пульс ${p.min}–${p.max}.")
        }

        writer.section("Измерения давления")
        if (r.pressures.isEmpty()) writer.paragraph("Нет записей")
        r.pressures.forEach {
            writer.paragraph("${formatDateTime(it.time)}   ${it.systolic}/${it.diastolic} мм рт. ст.   Пульс ${it.pulse}" + extra("Заметка", it.note))
        }

        writer.section("Эпизоды головной боли")
        if (r.headaches.isEmpty()) writer.paragraph("Нет записей")
        r.headaches.forEach {
            val related = Stats.related(it, r.allPressures)
            writer.paragraph(
                "${formatDateTime(it.time)}   Интенсивность ${it.intensity}/10" + extra("Длительность", it.duration) +
                    extra("Область", it.location) + extra("Симптомы", it.symptoms) + extra("Факторы", it.triggers) +
                    extra("Погода", it.weather) + extra("Заметка", it.note) +
                    extra("Давление рядом", related?.let { p -> "${p.systolic}/${p.diastolic}, пульс ${p.pulse} (${formatDateTime(p.time)})" } ?: ""),
            )
        }

        writer.section("Лекарства")
        if (r.medicines.isEmpty()) writer.paragraph("Нет записей")
        r.medicines.forEach { writer.paragraph(it.name + extra("Дозировка", it.dose) + extra("Расписание", scheduleText(it)) + extra("Заметка", it.note)) }

        if (r.intakes.isNotEmpty()) {
            writer.section("Отметки о приёме")
            r.intakes.forEach { writer.paragraph("${formatDateTime(it.time)}   ${it.name} ${it.dose} — ${if (it.taken) "принято" else "пропущено"}") }
        }

        if (r.weather.isNotEmpty()) {
            writer.section("Погода")
            r.weather.forEach { writer.paragraph("${formatDateTime(it.time)}   ${weatherText(it)}" + extra("Заметка", it.note)) }
        }
        writer.finish()

        val file = File(context.cacheDir, "pressure-diary.pdf")
        file.outputStream().use { document.writeTo(it) }
        return file
    } finally {
        document.close()
    }
}

fun shareFile(context: Context, file: File, mime: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
    val intent = Intent(Intent.ACTION_SEND).setType(mime)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    intent.clipData = ClipData.newRawUri(file.name, uri)
    context.startActivity(Intent.createChooser(intent, "Поделиться дневником"))
}

/** Отправляет готовый PDF в системный диалог печати. context должен быть Activity. */
fun printPdf(context: Context, file: File) {
    val adapter = object : PrintDocumentAdapter() {
        override fun onLayout(oldAttributes: PrintAttributes?, newAttributes: PrintAttributes?, cancellationSignal: CancellationSignal?, callback: PrintDocumentAdapter.LayoutResultCallback?, extras: Bundle?) {
            if (cancellationSignal?.isCanceled == true) {
                callback?.onLayoutCancelled()
                return
            }
            val info = PrintDocumentInfo.Builder(file.name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build()
            callback?.onLayoutFinished(info, true)
        }

        override fun onWrite(pages: Array<out PageRange>?, destination: ParcelFileDescriptor?, cancellationSignal: CancellationSignal?, callback: PrintDocumentAdapter.WriteResultCallback?) {
            try {
                val target = destination ?: error("нет получателя")
                file.inputStream().use { input -> FileOutputStream(target.fileDescriptor).use { input.copyTo(it) } }
                callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback?.onWriteFailed(e.message)
            }
        }
    }
    context.getSystemService(PrintManager::class.java).print("Pressure Diary", adapter, null)
}
