package com.pressurediary.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Черновик формы нового измерения. Хранится локально, отдельно от дневника, и не входит в резервную копию. */
data class PressureDraft(val systolic: String, val diastolic: String, val pulse: String, val note: String, val wellbeing: Int, val tags: List<String>) {
    val isBlank: Boolean get() = systolic.isBlank() && diastolic.isBlank() && pulse.isBlank() && note.isBlank()
}

class DraftStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("pressure_diary_drafts", Context.MODE_PRIVATE)

    fun load(): PressureDraft? = try {
        prefs.getString(KEY, null)?.let { text ->
            val o = JSONObject(text)
            val tags = o.optJSONArray("tags")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
            PressureDraft(o.optString("s"), o.optString("d"), o.optString("p"), o.optString("n"), o.optInt("wb", 3).coerceIn(1, 5), tags)
                .takeUnless { it.isBlank }
        }
    } catch (_: Exception) {
        null // повреждённый черновик не должен мешать открыть форму
    }

    fun save(draft: PressureDraft) {
        if (draft.isBlank) return clear()
        val o = JSONObject().put("s", draft.systolic).put("d", draft.diastolic).put("p", draft.pulse).put("n", draft.note)
            .put("wb", draft.wellbeing).put("tags", JSONArray(draft.tags))
        prefs.edit().putString(KEY, o.toString()).apply()
    }

    fun clear() {
        prefs.edit().remove(KEY).apply()
    }

    private companion object {
        const val KEY = "pressure"
    }
}
