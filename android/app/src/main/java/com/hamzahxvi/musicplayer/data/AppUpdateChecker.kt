package com.hamzahxvi.musicplayer.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.hamzahxvi.musicplayer.BuildConfig
import com.hamzahxvi.musicplayer.model.AppUpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object AppUpdateChecker {
    private const val RELEASES_API_URL =
        "https://api.github.com/repos/Hamzahxvi/hamzahxvi-music-player/releases/tags/v0.1.0"
    private const val FALLBACK_APK_URL =
        "https://github.com/Hamzahxvi/hamzahxvi-music-player/releases/download/v0.1.0/hamzahxvi-music-player-android.apk"

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Checks GitHub Releases for a newer Android APK build by comparing
     * `android_version_code: <N>` in the release body against BuildConfig.VERSION_CODE.
     */
    suspend fun checkForUpdate(): AppUpdateInfo? = withContext(Dispatchers.IO) {
        val conn = (URL(RELEASES_API_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "hamzahxvi-music-player-android")
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            if (conn.responseCode !in 200..299) return@withContext null
            val raw = conn.inputStream.bufferedReader().use { it.readText() }
            val root = json.parseToJsonElement(raw).jsonObject
            val body = root["body"]?.jsonPrimitive?.content.orEmpty()
            val tagName = root["tag_name"]?.jsonPrimitive?.content.orEmpty()

            val codeMatch = Regex("""android_version_code:\s*(\d+)""", RegexOption.IGNORE_CASE)
                .find(body)
            val remoteCode = codeMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: return@withContext null

            if (remoteCode <= BuildConfig.VERSION_CODE) {
                return@withContext null
            }

            val nameMatch = Regex("""android_version_name:\s*([^\s\r\n]+)""", RegexOption.IGNORE_CASE)
                .find(body)
            val remoteName = nameMatch?.groupValues?.getOrNull(1)
                ?: tagName.removePrefix("v").ifBlank { "build $remoteCode" }

            var apkUrl = FALLBACK_APK_URL
            val assets = root["assets"]?.jsonArray
            if (assets != null) {
                for (assetEl in assets) {
                    val obj = assetEl.jsonObject
                    val name = obj["name"]?.jsonPrimitive?.content.orEmpty()
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        val dl = obj["browser_download_url"]?.jsonPrimitive?.content
                        if (!dl.isNullOrBlank()) {
                            apkUrl = dl
                            break
                        }
                    }
                }
            }

            AppUpdateInfo(
                versionCode = remoteCode,
                versionName = remoteName,
                downloadUrl = apkUrl,
                releaseNotes = body.lines()
                    .filterNot {
                        it.contains("android_version_code:", ignoreCase = true) ||
                            it.contains("android_version_name:", ignoreCase = true) ||
                            it.contains("ios_build_number:", ignoreCase = true) ||
                            it.contains("ios_version_name:", ignoreCase = true)
                    }
                    .joinToString("\n")
                    .trim(),
            )
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    suspend fun downloadUpdateApk(
        context: Context,
        downloadUrl: String,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val outFile = File(updatesDir, "hamzahxvi-music-player-update.apk")
        if (outFile.exists()) outFile.delete()

        var currentUrl = downloadUrl
        var redirects = 0
        while (redirects < 6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "hamzahxvi-music-player-android")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw IllegalStateException("Redirect missing Location header")
                currentUrl = loc
                redirects++
                continue
            }
            if (code !in 200..299) {
                conn.disconnect()
                throw IllegalStateException("Download failed (HTTP $code)")
            }
            val total = conn.contentLengthLong
            try {
                conn.inputStream.use { inp ->
                    outFile.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var copied = 0L
                        while (true) {
                            val read = inp.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            copied += read
                            if (total > 0L) {
                                onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
            if (!outFile.isFile || outFile.length() < 100_000L) {
                throw IllegalStateException("Downloaded APK appears incomplete")
            }
            onProgress(1f)
            return@withContext outFile
        }
        throw IllegalStateException("Too many redirects while downloading update")
    }

    fun buildInstallIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
