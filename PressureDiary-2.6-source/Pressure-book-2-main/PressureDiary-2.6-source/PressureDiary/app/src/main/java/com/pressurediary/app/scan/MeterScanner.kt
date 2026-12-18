package com.pressurediary.app.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.pressurediary.app.logic.ImageSizing
import com.pressurediary.app.logic.ScanErrors
import com.pressurediary.app.logic.ScanFailure
import com.pressurediary.app.logic.ScanStage
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Чтение изображения (из встроенной камеры или Photo Picker) и распознавание цифр на устройстве.
 * Все ошибки приходят как [ScanFailure] с этапом; реальная причина пишется в Logcat (тег PressureDiaryCamera).
 */
object MeterScanner {
    /** Достаточно для чтения цифр на дисплее; полноразмерный снимок занимал бы десятки мегабайт. */
    private const val MAX_SIDE = 1920
    private const val SCAN_DIR = "scan"

    /** Папка временных снимков внутри cache/. */
    fun scanDir(context: Context): File = File(context.cacheDir, SCAN_DIR).apply { mkdirs() }

    fun newTempFile(context: Context): File {
        val dir = scanDir(context)
        if (!dir.isDirectory || !dir.canWrite()) {
            val failure = ScanFailure(ScanStage.PREPARE_FILE, "Не удалось подготовить файл для снимка. Проверьте свободное место.")
            CameraLog.e(ScanStage.PREPARE_FILE, "scan dir unavailable: exists=${dir.exists()} dir=${dir.isDirectory} writable=${dir.canWrite()}")
            throw failure
        }
        return try {
            File.createTempFile("tonometer_", ".jpg", dir).also { CameraLog.d(ScanStage.PREPARE_FILE, "temp file created") }
        } catch (e: IOException) {
            CameraLog.e(ScanStage.PREPARE_FILE, "createTempFile failed", e)
            throw ScanErrors.from(ScanStage.PREPARE_FILE, e)
        }
    }

    /** Удаляет забытые снимки, кроме того, который сейчас используется. */
    fun cleanStale(context: Context, keep: String?) {
        val removed = scanDir(context).listFiles()?.filter { it.absolutePath != keep }?.count { it.delete() } ?: 0
        if (removed > 0) CameraLog.d(ScanStage.FINISH, "stale files removed: $removed")
    }

    /** Загружает уменьшенное изображение с учётом поворота из EXIF. */
    suspend fun loadBitmap(context: Context, uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            // При inJustDecodeBounds decodeStream возвращает null — размеры читаем из options.
            val boundsStream = resolver.openInputStream(uri) ?: throw IOException("openInputStream returned null (scheme=${uri.scheme})")
            boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("not an image: ${bounds.outWidth}x${bounds.outHeight}")

            val sample = ImageSizing.sampleSize(bounds.outWidth, bounds.outHeight, MAX_SIDE)
            CameraLog.d(ScanStage.READ_IMAGE, "source=${bounds.outWidth}x${bounds.outHeight} sample=$sample scheme=${uri.scheme}")
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = (resolver.openInputStream(uri) ?: throw IOException("openInputStream returned null"))
                .use { BitmapFactory.decodeStream(it, null, options) } ?: throw IOException("decodeStream returned null")

            val rotation = try {
                resolver.openInputStream(uri)?.use { exifRotation(it) } ?: 0
            } catch (e: Exception) {
                CameraLog.d(ScanStage.READ_IMAGE, "EXIF unreadable: ${e.javaClass.simpleName}")
                0
            }
            CameraLog.d(ScanStage.READ_IMAGE, "decoded=${decoded.width}x${decoded.height} rotation=$rotation")
            if (rotation == 0) return@withContext decoded
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated !== decoded) decoded.recycle()
            rotated
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            CameraLog.e(ScanStage.READ_IMAGE, "load failed", e)
            throw ScanErrors.from(ScanStage.READ_IMAGE, e)
        }
    }

    private fun exifRotation(stream: InputStream): Int =
        ImageSizing.rotationDegrees(ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL))

    /** Распознавание на устройстве (ML Kit, без сети). Клиент всегда закрывается, утечки нет. */
    suspend fun recognizeText(bitmap: Bitmap): String = try {
        CameraLog.d(ScanStage.RECOGNIZE, "ML Kit start ${bitmap.width}x${bitmap.height}")
        suspendCancellableCoroutine<String> { continuation ->
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            continuation.invokeOnCancellation { recognizer.close() }
            recognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { if (continuation.isActive) continuation.resume(it.text) }
                .addOnFailureListener { if (continuation.isActive) continuation.resumeWithException(it) }
                .addOnCompleteListener { recognizer.close() }
        }.also { CameraLog.d(ScanStage.RECOGNIZE, "ML Kit done, chars=${it.length}") }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        CameraLog.e(ScanStage.RECOGNIZE, "ML Kit failed", e)
        throw ScanErrors.from(ScanStage.RECOGNIZE, e)
    }
}
