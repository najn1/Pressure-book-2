package com.pressurediary.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.pressurediary.app.logic.UpdateLogic
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Ошибка обновления с текстом для пользователя. */
class UpdateException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Проверка, загрузка и установка обновлений. Сеть используется только для чтения latest.json и APK
 * из GitHub Releases репозитория [UpdateManifest.REPO]; записи дневника никуда не передаются.
 * Данные приложения (SharedPreferences) обновление не затрагивает: пакет и подпись те же.
 */
class AppUpdater(context: Context) {
    private val app = context.applicationContext
    private val pm = app.packageManager

    fun installedVersionCode(): Long = packageInfo(app.packageName, 0).let {
        if (Build.VERSION.SDK_INT >= 28) it.longVersionCode else @Suppress("DEPRECATION") it.versionCode.toLong()
    }

    fun installedVersionName(): String = packageInfo(app.packageName, 0).versionName ?: "?"

    suspend fun fetchLatest(): UpdateInfo = withContext(Dispatchers.IO) {
        val connection = open(UpdateManifest.MANIFEST_URL)
        try {
            when (val code = connection.responseCode) {
                200 -> Unit
                404 -> throw UpdateException("Опубликованных версий пока нет")
                else -> throw UpdateException("Сервер ответил кодом $code. Попробуйте позже")
            }
            val bytes = connection.inputStream.use { it.readLimited(64 * 1024) }
            try {
                UpdateManifest.parse(bytes.toString(Charsets.UTF_8))
            } catch (e: IllegalArgumentException) {
                throw UpdateException(e.message ?: "Некорректное описание обновления", e)
            }
        } catch (e: UpdateException) {
            throw e
        } catch (e: IOException) {
            throw UpdateException("Нет соединения с интернетом или GitHub недоступен", e)
        } finally {
            connection.disconnect()
        }
    }

    /** Скачивает APK, проверяет размер, SHA-256 и подпись. Возвращает готовый к установке файл. */
    suspend fun download(info: UpdateInfo, onProgress: (done: Long, total: Long) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(app.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // старые и недокачанные файлы
        val part = File(dir, "PressureDiary-${info.versionCode}.apk.part")
        val target = File(dir, "PressureDiary-${info.versionCode}.apk")
        val connection = open(info.apkUrl)
        try {
            val code = connection.responseCode
            if (code != 200) throw UpdateException("Не удалось скачать файл: сервер ответил кодом $code")
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: info.size
            val digest = MessageDigest.getInstance("SHA-256")
            var done = 0L
            connection.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        done += n
                        onProgress(done, total)
                    }
                }
            }
            if (info.size > 0 && done != info.size) throw UpdateException("Файл скачан не полностью ($done из ${info.size} байт). Повторите загрузку")
            val actual = digest.digest().toHex()
            if (!actual.equals(info.sha256, ignoreCase = true)) throw UpdateException("Контрольная сумма не совпала: файл повреждён или подменён. Установка отменена")
            if (!part.renameTo(target)) throw UpdateException("Не удалось сохранить файл обновления")
            verifyPackage(target, info)
            target
        } catch (e: UpdateException) {
            part.delete(); target.delete()
            throw e
        } catch (e: IOException) {
            part.delete()
            throw UpdateException("Загрузка прервана: ${e.message ?: "ошибка сети"}. Повторите попытку", e)
        } catch (e: Exception) {
            part.delete()
            throw e
        } finally {
            connection.disconnect()
        }
    }

    /** Тот же пакет, версия новее и подпись совпадает с установленной (иначе система откажет с «конфликтом пакетов»). */
    private fun verifyPackage(file: File, info: UpdateInfo) {
        val archive = archiveInfo(file) ?: throw UpdateException("Скачанный файл не является APK")
        if (archive.packageName != app.packageName) throw UpdateException("Файл относится к другому приложению")
        val code = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else @Suppress("DEPRECATION") archive.versionCode.toLong()
        if (code != info.versionCode) throw UpdateException("Версия в файле не совпадает с описанием обновления")
        val installed = signerHashes(packageInfo(app.packageName, signatureFlag()))
        val offered = signerHashes(archive)
        if (offered.isEmpty()) throw UpdateException("Файл обновления не подписан")
        if (installed.intersect(offered).isEmpty()) {
            throw UpdateException("Подпись обновления отличается от подписи установленного приложения. Установка поверх невозможна без удаления текущей версии — сначала сделайте резервную копию")
        }
    }

    fun canInstall(): Boolean = Build.VERSION.SDK_INT < 26 || pm.canRequestPackageInstalls()

    /** Экран «Установка из этого источника». Файл остаётся скачанным, после разрешения нажмите «Установить» ещё раз. */
    fun unknownSourcesIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Запускает системный установщик. Данные приложения сохраняются: это обновление того же пакета. */
    fun installIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.provider", file)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** Удаляет скачанные файлы обновлений. */
    fun clearDownloads() {
        File(app.cacheDir, "updates").listFiles()?.forEach { it.delete() }
    }

    private fun open(url: String): HttpURLConnection {
        require(url.startsWith("https://")) { "Только HTTPS" }
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/octet-stream, application/json")
            setRequestProperty("User-Agent", "PressureDiary/${installedVersionName()}")
        }
    }

    private fun signatureFlag(): Int =
        if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES

    private fun packageInfo(name: String, flags: Int): PackageInfo =
        if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(name, PackageManager.PackageInfoFlags.of(flags.toLong()))
        else @Suppress("DEPRECATION") pm.getPackageInfo(name, flags)

    private fun archiveInfo(file: File): PackageInfo? =
        if (Build.VERSION.SDK_INT >= 33) pm.getPackageArchiveInfo(file.absolutePath, PackageManager.PackageInfoFlags.of(signatureFlag().toLong()))
        else @Suppress("DEPRECATION") pm.getPackageArchiveInfo(file.absolutePath, signatureFlag())

    private fun signerHashes(info: PackageInfo): Set<String> {
        val sha = MessageDigest.getInstance("SHA-256")
        val certs: Array<android.content.pm.Signature>? = if (Build.VERSION.SDK_INT >= 28) {
            val signing = info.signingInfo
            when {
                signing == null -> null
                signing.hasMultipleSigners() -> signing.apkContentsSigners
                else -> signing.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
        return certs?.map { sha.digest(it.toByteArray()).toHex() }?.toSet() ?: emptySet()
    }

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

    private fun java.io.InputStream.readLimited(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (true) {
            val n = read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > limit) throw UpdateException("Слишком большой файл описания обновления")
        }
        return out.toByteArray()
    }

    companion object {
        fun isCompatible(info: UpdateInfo): Boolean = Build.VERSION.SDK_INT >= info.minSdk
        fun formatSize(bytes: Long) = UpdateLogic.formatSize(bytes)
    }
}
