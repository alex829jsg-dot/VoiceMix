package com.voicemix.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

data class ReleaseUpdate(
    val version: String,
    val downloadUrl: String,
    val size: Long,
    val changelog: String
)

class AppUpdater(private val context: Context) {
    suspend fun checkForUpdates(): ReleaseUpdate? = withContext(Dispatchers.IO) {
        cleanupAfterSuccessfulInstall()
        val connection = (URL("https://api.github.com/repos/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases/latest").openConnection() as HttpURLConnection)
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.requestMethod = "GET"
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "VOICEMIX-App")
            val responseCode = connection.responseCode
            if (responseCode != HttpURLConnection.HTTP_OK) {
                val reason = when (responseCode) {
                    HttpURLConnection.HTTP_NOT_FOUND -> "No se encontró el repositorio o no hay un Release público."
                    HttpURLConnection.HTTP_FORBIDDEN -> if (connection.getHeaderField("X-RateLimit-Remaining") == "0") {
                        "GitHub agotó temporalmente el límite de consultas. Inténtalo más tarde."
                    } else {
                        "GitHub rechazó la consulta. Comprueba el acceso al repositorio."
                    }
                    else -> "GitHub respondió HTTP $responseCode."
                }
                throw IllegalStateException(reason)
            }
            val json = connection.inputStream.bufferedReader().use { it.readText() }.let(::JSONObject)
            val tag = json.optString("tag_name").removePrefix("v").removePrefix("V")
            if (tag.isBlank() || compareVersions(tag, BuildConfig.VERSION_NAME) <= 0) return@withContext null
            val assets = json.optJSONArray("assets") ?: throw IllegalStateException("El Release no contiene archivos APK.")
            var apk: JSONObject? = null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                    apk = asset
                    break
                }
            }
            val asset = apk ?: throw IllegalStateException("No se encontró ningún APK en el Release.")
            val downloadUrl = asset.optString("browser_download_url")
            if (downloadUrl.isBlank() || !downloadUrl.startsWith("https://")) {
                throw IllegalStateException("La URL del APK no es válida.")
            }
            ReleaseUpdate(tag, downloadUrl, asset.optLong("size", 0L), json.optString("body").ifBlank { "Sin novedades publicadas." })
        } finally {
            connection.disconnect()
        }
    }

    suspend fun downloadApk(url: String, onProgress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        require(url.startsWith("https://")) { "La descarga debe usar HTTPS." }
        val directory = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(directory, "voicemix-update.apk")
        target.delete()
        val connection = (URL(url).openConnection() as HttpURLConnection)
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "VOICEMIX-App")
            connection.connect()
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("No se pudo descargar el APK (HTTP ${connection.responseCode}).")
            }
            val total = connection.contentLengthLong
            var received = 0L
            connection.inputStream.use { input ->
                target.outputStream().buffered().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        received += count
                        if (total > 0L) onProgress(((received * 100L) / total).toInt().coerceIn(0, 100))
                    }
                }
            }
            if (!target.exists() || target.length() <= 0L || (total > 0L && target.length() != total)) {
                target.delete()
                throw IllegalStateException("El APK descargado está incompleto o vacío.")
            }
            onProgress(100)
            target
        } catch (e: Exception) {
            target.delete()
            throw e
        } finally {
            connection.disconnect()
        }
    }

    fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun installApk(file: File, targetVersion: String? = null) {
        require(file.exists() && file.length() > 0L) { "El archivo APK no existe o está vacío." }
        if (!targetVersion.isNullOrBlank()) {
            context.getSharedPreferences("voicemix_updates", Context.MODE_PRIVATE)
                .edit().putString("pending_version", targetVersion).apply()
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }

    private fun cleanupAfterSuccessfulInstall() {
        val preferences = context.getSharedPreferences("voicemix_updates", Context.MODE_PRIVATE)
        val pendingVersion = preferences.getString("pending_version", null) ?: return
        if (compareVersions(BuildConfig.VERSION_NAME, pendingVersion) >= 0) {
            File(File(context.cacheDir, "updates"), "voicemix-update.apk").delete()
            preferences.edit().remove("pending_version").apply()
        }
    }

    companion object {
        private fun compareVersions(first: String, second: String): Int {
            fun parts(value: String): List<Long> = value.substringBefore('-').substringBefore('+')
                .split('.').map { it.toLongOrNull() ?: 0L }
            val a = parts(first)
            val b = parts(second)
            for (i in 0 until maxOf(a.size, b.size)) {
                val comparison = (a.getOrElse(i) { 0L }).compareTo(b.getOrElse(i) { 0L })
                if (comparison != 0) return comparison
            }
            return 0
        }
    }
}
