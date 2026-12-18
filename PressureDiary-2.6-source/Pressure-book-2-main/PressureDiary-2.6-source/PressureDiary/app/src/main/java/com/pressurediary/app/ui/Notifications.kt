package com.pressurediary.app.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.pressurediary.app.DiaryViewModel
import com.pressurediary.app.reminders.Notifications

class NotificationAccess(val allowed: Boolean, val exact: Boolean, val ask: () -> Unit, val askExact: () -> Unit)

@Composable
fun rememberNotificationAccess(model: DiaryViewModel): NotificationAccess {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(Notifications.enabled(context)) }
    var exact by remember { mutableStateOf(model.canScheduleExact()) }
    var requested by rememberSaveable { mutableStateOf(false) }

    // Пользователь мог изменить разрешения в настройках системы.
    LifecycleResumeEffect(Unit) {
        allowed = Notifications.enabled(context)
        val nowExact = model.canScheduleExact()
        if (nowExact && !exact) model.rescheduleReminders()
        exact = nowExact
        onPauseOrDispose { }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = Notifications.enabled(context)
    }

    return NotificationAccess(
        allowed = allowed,
        exact = exact,
        ask = {
            val missing = Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            if (missing && !requested) {
                requested = true
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                // После отказа система может больше не показывать запрос.
                openSettings(context, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }
        },
        askExact = {
            if (Build.VERSION.SDK_INT >= 31) {
                openSettings(context, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
            }
        },
    )
}

private fun openSettings(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
    }
}

@Composable
fun NotificationWarnings(access: NotificationAccess) {
    if (!access.allowed) {
        Text("Уведомления выключены — напоминания не будут видны.", color = muted, fontSize = 13.sp)
        TextButton(onClick = access.ask) { Text("Разрешить уведомления") }
    }
    if (!access.exact) {
        Text("Без разрешения на точные будильники напоминание может приходить с задержкой.", color = muted, fontSize = 13.sp)
        TextButton(onClick = access.askExact) { Text("Разрешить точное время") }
    }
}
