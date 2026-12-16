package com.pressurediary.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.pressurediary.app.reminders.Notifications
import com.pressurediary.app.ui.PressureDiaryApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notifications.createChannel(this)
        setContent { PressureDiaryApp() }
    }
}
