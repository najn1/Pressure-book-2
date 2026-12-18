package com.pressurediary.app.logic

/** Этапы получения показаний с фото. Используются в логах (тег PressureDiaryCamera) и в сообщениях об ошибках. */
enum class ScanStage(val code: String) {
    PERMISSION("permission"),
    PREPARE_FILE("prepare_file"),
    PREVIEW("preview"),
    CAPTURE("capture"),
    CHECK_SIZE("check_size"),
    READ_IMAGE("read_image"),
    RECOGNIZE("recognize"),
    FINISH("finish"),
}

/** Ошибка этапа: [userMessage] показывается пользователю, реальная причина лежит в [cause] и пишется в Logcat. */
class ScanFailure(val stage: ScanStage, val userMessage: String, cause: Throwable? = null) : Exception(userMessage, cause)

object ScanErrors {
    /** Фото короче этого порога — пустой файл: камера ничего не записала. */
    const val MIN_PHOTO_BYTES = 2_048L

    fun checkPhotoSize(bytes: Long): ScanFailure? = when {
        bytes <= 0L -> ScanFailure(ScanStage.CHECK_SIZE, "Камера сохранила пустой файл. Попробуйте ещё раз или выберите фото из галереи.")
        bytes < MIN_PHOTO_BYTES -> ScanFailure(ScanStage.CHECK_SIZE, "Снимок получился повреждённым. Переснимите или выберите фото из галереи.")
        else -> null
    }

    /** Превращает любую ошибку этапа в понятное сообщение, не теряя исходную причину. */
    fun from(stage: ScanStage, error: Throwable): ScanFailure {
        if (error is ScanFailure) return error
        val message = when {
            error is OutOfMemoryError -> "Фото слишком большое для обработки. Выберите изображение поменьше."
            stage == ScanStage.PERMISSION -> "Нет доступа к камере. Разрешите её в настройках или выберите фото из галереи."
            stage == ScanStage.PREPARE_FILE -> "Не удалось подготовить файл для снимка. Проверьте свободное место."
            stage == ScanStage.PREVIEW -> "Не удалось запустить камеру. Закройте другие приложения с камерой или выберите фото из галереи."
            stage == ScanStage.CAPTURE -> "Не удалось сделать снимок. Попробуйте ещё раз или выберите фото из галереи."
            stage == ScanStage.READ_IMAGE -> "Не удалось открыть изображение. Попробуйте другое фото."
            stage == ScanStage.RECOGNIZE -> "Не удалось распознать изображение. Введите значения вручную."
            else -> "Не удалось обработать снимок. Введите значения вручную."
        }
        return ScanFailure(stage, message, error)
    }
}

object ImageSizing {
    /** Степень двойки для inSampleSize: длинная сторона после уменьшения не больше [maxSide]. */
    fun sampleSize(width: Int, height: Int, maxSide: Int): Int {
        require(maxSide > 0)
        var sample = 1
        var longest = maxOf(width, height)
        while (longest > maxSide) {
            sample *= 2
            longest = maxOf(width, height) / sample
        }
        return sample
    }

    /** Значения EXIF-ориентации: 6 — 90°, 3 — 180°, 8 — 270°. Зеркальные варианты не поворачиваем. */
    fun rotationDegrees(exifOrientation: Int): Int = when (exifOrientation) {
        6 -> 90
        3 -> 180
        8 -> 270
        else -> 0
    }
}
