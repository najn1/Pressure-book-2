package com.pressurediary.app

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pressurediary.app.data.Backup
import com.pressurediary.app.data.DiaryStore
import com.pressurediary.app.data.PreferencesKeyValue
import com.pressurediary.app.data.SettingsStore
import com.pressurediary.app.reminders.Notifications
import com.pressurediary.app.reminders.ReminderScheduler
import com.pressurediary.app.weather.WeatherFetcher
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DiaryState(
    val pressures: List<PressureEntry>,
    val headaches: List<HeadacheEntry>,
    val medicines: List<MedicineEntry>,
    val intakes: List<Intake>,
    val weather: List<WeatherEntry>,
    val reminders: List<Reminder>,
    val themeMode: ThemeMode,
    val damaged: Boolean,
)

class DiaryViewModel(application: Application) : AndroidViewModel(application) {
    private val diaryStorage = PreferencesKeyValue(application, DiaryStore.NAME)
    private val settingsStorage = PreferencesKeyValue(application, SettingsStore.NAME)
    private val diary = DiaryStore(diaryStorage)
    private val settings = SettingsStore(settingsStorage)
    private val scheduler = ReminderScheduler(application)

    private val mutableState = MutableStateFlow(read())
    val state: StateFlow<DiaryState> = mutableState.asStateFlow()

    private val mutableMessage = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = mutableMessage.asStateFlow()

    private val mutableLoadingWeather = MutableStateFlow(false)
    val loadingWeather: StateFlow<Boolean> = mutableLoadingWeather.asStateFlow()

    // Отметка из уведомления меняет данные, пока приложение открыто.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> mutableState.value = read() }
    private val watched = listOf(DiaryStore.NAME, SettingsStore.NAME).map { application.getSharedPreferences(it, Context.MODE_PRIVATE) }

    init {
        watched.forEach { it.registerOnSharedPreferenceChangeListener(listener) }
        // Будильники пропадают после принудительной остановки приложения.
        scheduler.rescheduleAll()
    }

    override fun onCleared() {
        watched.forEach { it.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun savePressure(entry: PressureEntry) = change { diary.savePressure(entry) }
    fun deletePressure(id: Long) = change { diary.deletePressure(id) }
    fun saveHeadache(entry: HeadacheEntry) = change { diary.saveHeadache(entry) }
    fun deleteHeadache(id: Long) = change { diary.deleteHeadache(id) }
    fun saveWeather(entry: WeatherEntry) = change { diary.saveWeather(entry) }
    fun deleteWeather(id: Long) = change { diary.deleteWeather(id) }
    fun saveIntake(entry: Intake) = change {
        diary.saveIntake(entry)
        if (entry.plannedMinute >= 0) Notifications.cancelMedicine(getApplication<Application>(), entry.medicineId, entry.plannedMinute)
    }
    fun deleteIntake(id: Long) = change { diary.deleteIntake(id) }
    fun setThemeMode(mode: ThemeMode) = change { settings.setThemeMode(mode) }

    fun saveMedicine(entry: MedicineEntry) = change {
        val old = diary.medicines().firstOrNull { it.id == entry.id }
        diary.saveMedicine(entry)
        scheduler.replace(old, entry)
    }

    fun deleteMedicine(id: Long) = change {
        val old = diary.medicines().firstOrNull { it.id == id }
        diary.deleteMedicine(id)
        scheduler.replace(old, null)
        old?.times?.forEach { Notifications.cancelMedicine(getApplication<Application>(), id, it) }
    }

    fun addReminder(hour: Int, minute: Int) = change {
        val reminder = Reminder(settings.nextReminderId(), hour, minute, true)
        settings.saveReminder(reminder)
        scheduler.apply(reminder)
    }

    fun updateReminder(reminder: Reminder) = change {
        settings.saveReminder(reminder)
        scheduler.apply(reminder)
    }

    fun deleteReminder(id: Int) = change {
        scheduler.cancel(id)
        settings.deleteReminder(id)
    }

    fun canScheduleExact() = scheduler.canScheduleExact()
    fun rescheduleReminders() = scheduler.rescheduleAll()

    fun showMessage(text: String) {
        mutableMessage.value = text
    }

    fun clearMessage() {
        mutableMessage.value = null
    }

    fun fetchWeather() {
        if (mutableLoadingWeather.value) return
        mutableLoadingWeather.value = true
        viewModelScope.launch {
            try {
                val entry = WeatherFetcher.fetch(getApplication<Application>())
                saveWeather(entry)
                showMessage("Погода записана")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showMessage("Не удалось получить погоду: ${e.message}")
            } finally {
                mutableLoadingWeather.value = false
            }
        }
    }

    fun exportBackup(uri: Uri) {
        val text = Backup.create(diaryStorage, settingsStorage, System.currentTimeMillis())
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val stream = getApplication<Application>().contentResolver.openOutputStream(uri, "wt") ?: error("файл недоступен")
                    stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
                showMessage("Резервная копия сохранена")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showMessage("Не удалось сохранить копию: ${e.message}")
            }
        }
    }

    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val content = withContext(Dispatchers.IO) {
                    val stream = getApplication<Application>().contentResolver.openInputStream(uri) ?: error("файл недоступен")
                    Backup.parse(stream.use { it.readBytes() }.toString(Charsets.UTF_8))
                }
                // Страховочная копия текущих данных на случай выбора не того файла.
                File(getApplication<Application>().filesDir, "before_restore.json")
                    .writeText(Backup.create(diaryStorage, settingsStorage, System.currentTimeMillis()))
                scheduler.cancelAll()
                Backup.apply(content, diaryStorage, settingsStorage)
                scheduler.rescheduleAll()
                mutableState.value = read()
                showMessage("Данные восстановлены")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showMessage("Не удалось восстановить: ${e.message}")
            }
        }
    }

    private fun change(action: () -> Unit) {
        action()
        mutableState.value = read()
    }

    private fun read(): DiaryState {
        val pressures = diary.pressures()
        val headaches = diary.headaches()
        val medicines = diary.medicines()
        val intakes = diary.intakes()
        val weather = diary.weather()
        val reminders = settings.reminders()
        return DiaryState(pressures, headaches, medicines, intakes, weather, reminders, settings.themeMode(), diary.damaged || settings.damaged)
    }
}
