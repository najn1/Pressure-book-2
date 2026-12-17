package com.pressurediary.app.data

import android.content.Context

interface KeyValue {
    fun get(key: String): String?
    fun put(key: String, value: String)
}

class PreferencesKeyValue(context: Context, name: String) : KeyValue {
    private val prefs = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
    override fun get(key: String): String? = prefs.getString(key, null)
    override fun put(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }
}
