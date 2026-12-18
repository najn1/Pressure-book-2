package com.pressurediary.app.update

import com.pressurediary.app.logic.UpdateLogic
import org.json.JSONObject

/** Описание новой версии из latest.json, который CI публикует вместе с GitHub Release. */
data class UpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val size: Long,
    val notes: String,
    val minSdk: Int,
)

object UpdateManifest {
    /** Репозиторий, из которого разрешено скачивать обновления. */
    const val REPO = "najn1/Pressure-book-2"
    const val MANIFEST_URL = "https://github.com/$REPO/releases/latest/download/latest.json"
    private const val APK_PREFIX = "https://github.com/$REPO/releases/download/"

    /** Разбирает и строго проверяет манифест. Любое нарушение — IllegalArgumentException с понятным текстом. */
    fun parse(text: String): UpdateInfo {
        val o = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw IllegalArgumentException("Файл обновления повреждён")
        }
        val code = o.optLong("versionCode", 0)
        val name = o.optString("versionName")
        val url = o.optString("apkUrl")
        val sha = o.optString("sha256").lowercase()
        require(code > 0 && name.isNotBlank()) { "В описании обновления нет номера версии" }
        require(url.startsWith(APK_PREFIX) && url.endsWith(".apk")) { "Адрес обновления не из официального репозитория" }
        require(UpdateLogic.isSha256(sha)) { "В описании обновления нет контрольной суммы" }
        return UpdateInfo(code, name, url, sha, o.optLong("size", 0), o.optString("notes").trim(), o.optInt("minSdk", 1))
    }
}
