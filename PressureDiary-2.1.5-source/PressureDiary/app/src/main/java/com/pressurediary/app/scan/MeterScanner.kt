package com.pressurediary.app.scan

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Камера: системное приложение «Камера» через TakePicture. Разрешение CAMERA приложению не нужно
 * (и объявлять его нельзя: тогда система потребует его выдать, хотя снимает чужое приложение).
 * Явно выдаём приложению камеры права на чтение и запись нашего URI — часть прошивок не
 * делает это сама по ClipData.
 */
class MeterCameraContract : ActivityResultContracts.TakePicture() {
    override fun createIntent(context: Context, input: Uri): Intent =
        super.createIntent(context, input).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            if (clipData == null) clipData = ClipData.newRawUri("tonometer", input)
        }
}

object MeterScanner {
    /** Достаточно для чтения цифр на дисплее; полноразмерный снимок с камеры занимал бы десятки мегабайт. */
    private const val MAX_SIDE = 1920
    private const val SCAN_DIR = "scan"

    /** Папка временных снимков. Должна совпадать с file_paths.xml. */
    fun scanDir(context: Context): File = File(context.cacheDir, SCAN_DIR).apply { mkdirs() }

    fun newTempFile(context: Context): File = File.createTempFile("tonometer_", ".jpg", scanDir(context))

    /** Удаляет забытые снимки, кроме того, который сейчас снимается. */
    fun cleanStale(context: Context, keep: String?) {
        scanDir(context).listFiles()?.filter { it.absolutePath != keep }?.forEach { it.delete() }
    }

    /** Загружает уменьшенное изображение с учётом поворота из EXIF. Бросает IOException, если файл не читается. */
    suspend fun loadBitmap(context: Context, uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // При inJustDecodeBounds decodeStream всегда возвращает null — размеры читаем из options.
        val stream = resolver.openInputStream(uri) ?: throw IOException("Файл недоступен")
        stream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Не изображение")

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: throw IOException("Не удалось прочитать изображение")

        val rotation = try {
            resolver.openInputStream(uri)?.use { exifRotation(it) } ?: 0
        } catch (_: Exception) { 0 }
        if (rotation == 0) return@withContext decoded
        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated !== decoded) decoded.recycle()
        rotated
    }

    private fun exifRotation(stream: java.io.InputStream): Int =
        when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }

    /** Распознавание на устройстве (ML Kit, без сети). Клиент всегда закрывается, утечки нет. */
    suspend fun recognizeText(bitmap: Bitmap): String = suspendCancellableCoroutine { continuation ->
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        continuation.invokeOnCancellation { recognizer.close() }
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { if (continuation.isActive) continuation.resume(it.text) }
            .addOnFailureListener { if (continuation.isActive) continuation.resumeWithException(it) }
            .addOnCompleteListener { recognizer.close() }
    }
}
