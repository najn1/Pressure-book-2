package com.pressurediary.app.scan

import android.os.Build
import android.util.Log
import com.pressurediary.app.logic.ScanStage

/**
 * Единый тег для диагностики камеры: `adb logcat -s PressureDiaryCamera`.
 * Пишем только этапы, размеры, коды и классы ошибок. Ни фотографии, ни распознанный текст,
 * ни значения давления и пульса в журнал не попадают.
 */
object CameraLog {
    const val TAG = "PressureDiaryCamera"

    fun d(stage: ScanStage, message: String) {
        Log.d(TAG, "[${stage.code}] $message")
    }

    fun e(stage: ScanStage, message: String, error: Throwable? = null) {
        // Имя класса и сообщение системной ошибки — это и есть настоящая причина сбоя.
        Log.e(TAG, "[${stage.code}] $message" + (error?.let { " | ${it.javaClass.name}: ${it.message}" } ?: ""), error)
    }

    fun device() {
        Log.i(TAG, "device sdk=${Build.VERSION.SDK_INT} manufacturer=${Build.MANUFACTURER} model=${Build.MODEL}")
    }
}
