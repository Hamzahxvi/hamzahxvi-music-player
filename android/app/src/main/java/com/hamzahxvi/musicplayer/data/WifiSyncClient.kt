package com.hamzahxvi.musicplayer.data

import android.content.Context
import android.net.wifi.WifiManager
import com.hamzahxvi.musicplayer.model.DiscoveredPc
import com.hamzahxvi.musicplayer.model.Track
import com.hamzahxvi.musicplayer.model.WifiManifestDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder

data class WifiSyncResult(
    val downloadedCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val manifest: WifiManifestDto,
)

object WifiSyncClient {
    const val DEFAULT_PORT = 48521
    const val DISCOVERY_PORT = 48522

    private val json = Json {
        ignoreUnknownKeys = true
    }

    /**
     * Listens for UDP LAN beacons sent by the Windows app while Wi-Fi Sync is active.
     */
    suspend fun listenForPcs(
        context: Context,
        onPcFound: (DiscoveredPc) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val wifiMgr = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = try {
            wifiMgr?.createMulticastLock("hamzahxvi_wifi_sync")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) {
            null
        }

        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket(null).apply {
                reuseAddress = true
                bind(InetSocketAddress(DISCOVERY_PORT))
                soTimeout = 1000
            }
            val buf = ByteArray(1024)
            while (currentCoroutineContext().isActive) {
                try {
                    val packet = DatagramPacket(buf, buf.size)
                    socket.receive(packet)
                    val text = String(packet.data, 0, packet.length, Charsets.UTF_8).trim()
                    parseDiscoveryBeacon(text)?.let { onPcFound(it) }
                } catch (_: SocketTimeoutException) {
                    // Keep listening cleanly
                } catch (_: Exception) {
                    break
                }
            }
        } catch (_: Exception) {
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
            try {
                if (multicastLock?.isHeld == true) multicastLock.release()
            } catch (_: Exception) {
            }
        }
    }

    internal fun parseDiscoveryBeacon(text: String): DiscoveredPc? {
        val parts = text.split('|')
        if (parts.size < 5 || parts[0] != "HAMZAHXVI_SYNC") return null
        val ip = parts[1].trim()
        val port = parts[2].trim().toIntOrNull() ?: DEFAULT_PORT
        val pcName = parts[3].trim().ifEmpty { "Windows PC" }
        val trackCount = parts[4].trim().toIntOrNull() ?: 0
        if (ip.isEmpty()) return null
        return DiscoveredPc(ip = ip, port = port, pcName = pcName, trackCount = trackCount)
    }

    suspend fun syncFromWindowsPc(
        context: Context,
        ip: String,
        port: Int,
        pin: String,
        existingTracks: List<Track>,
        onProgress: (message: String, completed: Int, total: Int) -> Unit,
    ): WifiSyncResult = withContext(Dispatchers.IO) {
        val baseUrl = "http://${ip.trim()}:$port"
        onProgress("Connecting to PC...", 0, 1)

        val manifestJson = httpGetString("$baseUrl/manifest", pin.trim())
        val manifest = json.decodeFromString<WifiManifestDto>(manifestJson)

        val existingByKey = existingTracks.associateBy { it.relativeKey.replace('\\', '/').lowercase() }
        val existingByFile = existingTracks.associateBy { it.relativeKey.substringAfterLast('/').lowercase() }

        val toDownload = manifest.tracks.filter { entry ->
            val keyLower = entry.relativeKey.replace('\\', '/').lowercase()
            val fileLower = entry.fileName.lowercase()
            val match = existingByKey[keyLower] ?: existingByFile[fileLower]
            match == null || (entry.size > 0L && match.sizeBytes > 0L && match.sizeBytes != entry.size)
        }

        val total = toDownload.size
        var downloaded = 0
        var failed = 0
        val skipped = manifest.tracks.size - total

        val tmpDir = File(context.cacheDir, "wifi_sync_tmp").apply { mkdirs() }
        try {
            toDownload.forEachIndexed { idx, entry ->
                onProgress("Downloading (${idx + 1}/$total): ${entry.fileName}", idx, total)
                val encodedKey = URLEncoder.encode(entry.relativeKey, "UTF-8").replace("+", "%20")
                val tmpFile = File(tmpDir, "sync_${System.nanoTime()}_${entry.fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}")
                try {
                    httpDownloadToFile("$baseUrl/track?key=$encodedKey", pin.trim(), tmpFile)
                    val saved = MediaScanner.saveAudioFileToMusicStore(
                        context = context,
                        sourceFile = tmpFile,
                        folderName = entry.folderName,
                        displayName = entry.fileName,
                    )
                    if (saved != null) {
                        downloaded++
                    } else {
                        failed++
                    }
                } catch (_: Exception) {
                    failed++
                } finally {
                    tmpFile.delete()
                }
            }
        } finally {
            tmpDir.deleteRecursively()
        }

        onProgress("Finishing sync...", total, total)
        WifiSyncResult(
            downloadedCount = downloaded,
            skippedCount = skipped,
            failedCount = failed,
            manifest = manifest,
        )
    }

    suspend fun pushBundleToWindowsPc(
        ip: String,
        port: Int,
        pin: String,
        bundleJson: String,
    ): String = withContext(Dispatchers.IO) {
        val url = URL("http://${ip.trim()}:$port/push-bundle")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = 30_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("X-Sync-Pin", pin.trim())
        }
        try {
            conn.outputStream.use { out ->
                out.write(bundleJson.toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException(extractErrorMessage(body, code))
            }
            body
        } finally {
            conn.disconnect()
        }
    }

    private fun httpGetString(urlStr: String, pin: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 30_000
            setRequestProperty("X-Sync-Pin", pin)
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException(extractErrorMessage(body, code))
            }
            body
        } finally {
            conn.disconnect()
        }
    }

    private fun httpDownloadToFile(urlStr: String, pin: String, dest: File) {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 120_000
            setRequestProperty("X-Sync-Pin", pin)
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IllegalStateException(extractErrorMessage(err, code))
            }
            conn.inputStream.use { inp ->
                dest.outputStream().use { out ->
                    inp.copyTo(out, bufferSize = 64 * 1024)
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun extractErrorMessage(body: String, code: Int): String {
        if (code == 401) return "Wrong 4-digit PIN. Check the code on your Windows PC."
        val match = Regex(""""error"\s*:\s*"([^"]+)"""").find(body)
        return match?.groupValues?.getOrNull(1) ?: "Connection failed (HTTP $code)"
    }
}
