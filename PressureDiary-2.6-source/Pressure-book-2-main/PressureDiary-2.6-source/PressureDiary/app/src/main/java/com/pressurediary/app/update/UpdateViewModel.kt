package com.pressurediary.app.update

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pressurediary.app.logic.UpdateLogic
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val done: Long, val total: Long) : UpdateState
    data class Ready(val info: UpdateInfo, val file: File) : UpdateState
    data class Failed(val message: String, val info: UpdateInfo?) : UpdateState
}

class UpdateViewModel(application: Application) : AndroidViewModel(application) {
    private val updater = AppUpdater(application)
    // Отдельный файл настроек: не входит в резервную копию дневника и не затрагивается восстановлением.
    private val prefs = application.getSharedPreferences("pressure_diary_updates", Context.MODE_PRIVATE)

    private val mutableState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = mutableState.asStateFlow()

    /** Предложение показывается автоматически один раз за запуск и только если версия не отложена. */
    private val mutablePrompt = MutableStateFlow<UpdateInfo?>(null)
    val prompt: StateFlow<UpdateInfo?> = mutablePrompt.asStateFlow()

    val installedVersionName: String get() = updater.installedVersionName()
    val installedVersionCode: Long get() = updater.installedVersionCode()

    private var job: Job? = null

    /** Тихая проверка при запуске: не чаще раза в сутки, ошибки не показываются. */
    fun autoCheck() {
        val now = System.currentTimeMillis()
        if (job?.isActive == true || !UpdateLogic.shouldAutoCheck(prefs.getLong(KEY_LAST_CHECK, 0), now)) return
        check(manual = false)
    }

    fun checkNow() = check(manual = true)

    private fun check(manual: Boolean) {
        if (job?.isActive == true) return
        if (manual) mutableState.value = UpdateState.Checking
        job = viewModelScope.launch {
            try {
                val info = updater.fetchLatest()
                prefs.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
                if (UpdateLogic.isNewer(info.versionCode, updater.installedVersionCode()) && AppUpdater.isCompatible(info)) {
                    mutableState.value = UpdateState.Available(info)
                    val postponed = UpdateLogic.isPostponed(prefs.getLong(KEY_POSTPONED_CODE, 0), prefs.getLong(KEY_POSTPONED_UNTIL, 0), info.versionCode, System.currentTimeMillis())
                    if (!manual && !postponed) mutablePrompt.value = info
                } else if (manual) {
                    mutableState.value = UpdateState.UpToDate
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (manual) mutableState.value = UpdateState.Failed(e.message ?: "Не удалось проверить обновления", null)
            }
        }
    }

    fun download(info: UpdateInfo) {
        if (job?.isActive == true) return
        mutablePrompt.value = null
        mutableState.value = UpdateState.Downloading(info, 0, info.size)
        job = viewModelScope.launch {
            try {
                var lastReport = 0L
                val file = updater.download(info) { done, total ->
                    val now = System.currentTimeMillis()
                    if (now - lastReport > 150 || done == total) {
                        lastReport = now
                        mutableState.value = UpdateState.Downloading(info, done, total)
                    }
                }
                mutableState.value = UpdateState.Ready(info, file)
            } catch (e: CancellationException) {
                mutableState.value = UpdateState.Available(info)
                throw e
            } catch (e: Exception) {
                mutableState.value = UpdateState.Failed(e.message ?: "Не удалось скачать обновление", info)
            }
        }
    }

    fun cancelDownload() {
        job?.cancel()
    }

    /** Отложить именно эту версию на несколько дней; более новая предложится сразу. */
    fun postpone(info: UpdateInfo) {
        prefs.edit().putLong(KEY_POSTPONED_CODE, info.versionCode).putLong(KEY_POSTPONED_UNTIL, System.currentTimeMillis() + UpdateLogic.POSTPONE_MS).apply()
        mutablePrompt.value = null
    }

    fun dismissPrompt() {
        mutablePrompt.value = null
    }

    fun canInstall(): Boolean = updater.canInstall()
    fun unknownSourcesIntent(): Intent = updater.unknownSourcesIntent()
    fun installIntent(file: File): Intent = updater.installIntent(file)

    private companion object {
        const val KEY_LAST_CHECK = "last_check"
        const val KEY_POSTPONED_CODE = "postponed_code"
        const val KEY_POSTPONED_UNTIL = "postponed_until"
    }
}
