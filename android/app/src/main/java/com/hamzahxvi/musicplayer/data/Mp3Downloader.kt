package com.hamzahxvi.musicplayer.data

import android.content.Context
import com.hamzahxvi.musicplayer.model.SongSearchCandidate
import com.hamzahxvi.musicplayer.model.SongSearchResult
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

object Mp3Downloader {
    const val DEFAULT_DOWNLOAD_FOLDER = "Hamzah Downloads"

    private val EXCLUDED_KEYWORDS = listOf(
        "music video",
        "official video",
        "official mv",
        " mv",
        "(mv)",
        "[mv]",
        "m/v",
        "concert",
        "live at",
        "live in",
        "live performance",
        "live version",
        " live)",
        " live]",
        "tour",
        "fancam",
        "cover",
        "covered by",
        "acoustic cover",
        "piano cover",
        "guitar cover",
        "drum cover",
        "vocal cover",
        "karaoke",
        "instrumental",
        "reaction",
        "nightcore",
        "slowed",
        "sped up",
        "8d audio",
        "1 hour",
        "10 hours",
        "teaser",
        "trailer",
        "behind the scenes",
        "making of",
    )

    internal fun shouldFilterOut(title: String, channel: String): Boolean {
        val hay = "${title.lowercase()} ${channel.lowercase()}"
        return EXCLUDED_KEYWORDS.any { hay.contains(it) }
    }

    suspend fun searchSongs(
        query: String,
        avoidMvLiveCover: Boolean = true,
    ): SongSearchResult = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        require(trimmed.isNotEmpty()) { "Enter a song name to search" }

        val searchExpr = if (avoidMvLiveCover) {
            "ytsearch10:$trimmed official audio"
        } else {
            "ytsearch8:$trimmed"
        }

        val req = YoutubeDLRequest(searchExpr).apply {
            addOption("--dump-json")
            addOption("--flat-playlist")
            addOption("--no-warnings")
            addOption("--skip-download")
            addOption("--force-ipv4")
        }

        val resp = YoutubeDL.getInstance().execute(req)
        val rawCandidates = mutableListOf<SongSearchCandidate>()
        var filteredOut = 0

        for (line in resp.out.lineSequence()) {
            val clean = line.trim()
            if (!clean.startsWith("{")) continue
            try {
                val obj = JSONObject(clean)
                val id = obj.optString("id", "").trim()
                val title = obj.optString("title", "").trim()
                if (id.isEmpty() || title.isEmpty()) continue

                val channel = obj.optString("channel", "")
                    .ifBlank { obj.optString("uploader", "Unknown") }
                val duration = obj.optDouble("duration", 0.0).toLong().coerceAtLeast(0L)
                val url = obj.optString("webpage_url", "")
                    .ifBlank { obj.optString("url", "") }
                    .let { raw ->
                        if (raw.startsWith("http")) raw else "https://www.youtube.com/watch?v=$id"
                    }
                val isTopic = channel.endsWith("- Topic", ignoreCase = true) ||
                    title.contains("audio", ignoreCase = true)

                if (avoidMvLiveCover) {
                    if (duration in 1..44 || duration > 900) {
                        filteredOut++
                        continue
                    }
                    if (shouldFilterOut(title, channel)) {
                        filteredOut++
                        continue
                    }
                }

                rawCandidates.add(
                    SongSearchCandidate(
                        id = id,
                        title = title,
                        channel = channel,
                        durationSecs = duration,
                        url = url,
                        isOfficialTopic = isTopic,
                    )
                )
            } catch (_: Exception) {
            }
        }

        val sorted = rawCandidates.sortedByDescending { it.isOfficialTopic }
        SongSearchResult(
            query = trimmed,
            candidates = sorted,
            filteredOutCount = filteredOut,
        )
    }

    /**
     * Resolves a direct audio stream URL so users can listen to a preview before confirming download.
     */
    suspend fun getPreviewAudioUrl(url: String): String = withContext(Dispatchers.IO) {
        val clients = listOf(
            "youtube:player_client=android_vr,android,ios,tv_embedded",
            "youtube:player_client=tv,mweb,web_embedded",
            "",
        )
        var lastError: Exception? = null
        for (clientArg in clients) {
            try {
                val req = YoutubeDLRequest(url.trim()).apply {
                    addOption("-g")
                    addOption("-f", "bestaudio[ext=m4a]/bestaudio[ext=webm]/bestaudio/best")
                    addOption("--no-playlist")
                    addOption("--no-warnings")
                    addOption("--force-ipv4")
                    addOption("--no-check-certificates")
                    if (clientArg.isNotEmpty()) {
                        addOption("--extractor-args", clientArg)
                    }
                }
                val resp = YoutubeDL.getInstance().execute(req)
                val streamUrl = resp.out.lineSequence()
                    .map { it.trim() }
                    .firstOrNull { it.startsWith("http://") || it.startsWith("https://") }
                if (!streamUrl.isNullOrBlank()) {
                    return@withContext streamUrl
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw IllegalStateException(lastError?.message ?: "Could not load preview audio stream.")
    }

    suspend fun downloadMp3ToLibrary(
        context: Context,
        url: String,
        qualityV0: Boolean = true,
        onProgress: (progress: Float, detail: String) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "mp3_dl_${System.nanoTime()}").apply { mkdirs() }
        try {
            val clientStrategies = listOf(
                "youtube:player_client=android_vr,android,ios,tv_embedded",
                "youtube:player_client=tv,tv_embedded,mweb,android",
                "",
            )

            var lastErr: Exception? = null
            var succeeded = false
            var attemptedAutoUpdate = false

            for ((attemptIdx, clientArg) in clientStrategies.withIndex()) {
                try {
                    workDir.listFiles()?.forEach { it.delete() }
                    val req = YoutubeDLRequest(url.trim()).apply {
                        addOption("-x")
                        addOption("--audio-format", "mp3")
                        addOption("--audio-quality", if (qualityV0) "0" else "320K")
                        addOption("-f", "bestaudio[ext=m4a]/bestaudio[ext=webm]/bestaudio/best")
                        addOption("--embed-thumbnail")
                        addOption("--add-metadata")
                        addOption("--no-playlist")
                        addOption("--no-warnings")
                        addOption("--force-ipv4")
                        addOption("--geo-bypass")
                        addOption("--no-check-certificates")
                        addOption("--retries", "3")
                        addOption("--fragment-retries", "3")
                        if (clientArg.isNotEmpty()) {
                            addOption("--extractor-args", clientArg)
                        }
                        addOption("-o", "${workDir.absolutePath}/%(title)s.%(ext)s")
                    }

                    YoutubeDL.getInstance().execute(req) { progress, eta, line ->
                        val pct = if (progress >= 0f) (progress / 100f).coerceIn(0f, 1f) else 0f
                        val detail = when {
                            line.contains("ExtractAudio", ignoreCase = true) ||
                                line.contains("EmbedThumbnail", ignoreCase = true) ||
                                line.contains("Metadata", ignoreCase = true) -> "Converting to MP3 & embedding cover..."
                            progress > 0f && eta >= 0L -> "Downloading ${progress.toInt()}% (ETA ${eta}s)"
                            progress > 0f -> "Downloading ${progress.toInt()}%"
                            else -> if (attemptIdx > 0) "Retrying with alternate audio client..." else "Fetching audio stream..."
                        }
                        onProgress(pct, detail)
                    }
                    succeeded = true
                    break
                } catch (e: Exception) {
                    lastErr = e
                    val msg = e.message.orEmpty()
                    if (!attemptedAutoUpdate && (msg.contains("403", ignoreCase = true) || msg.contains("Forbidden", ignoreCase = true))) {
                        attemptedAutoUpdate = true
                        onProgress(0f, "Updating yt-dlp to fix YouTube 403...")
                        try {
                            YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.NIGHTLY)
                        } catch (_: Exception) {
                            try {
                                YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
                            } catch (_: Exception) {
                            }
                        }
                    }
                }
            }

            if (!succeeded) {
                throw lastErr ?: IllegalStateException("Download failed")
            }

            val mp3File = workDir.listFiles()
                ?.firstOrNull { it.isFile && it.extension.equals("mp3", ignoreCase = true) }
                ?: workDir.listFiles()?.firstOrNull { it.isFile }
                ?: throw IllegalStateException("Download completed but no MP3 file was produced")

            val savedUri = MediaScanner.saveAudioFileToMusicStore(
                context = context,
                sourceFile = mp3File,
                folderName = DEFAULT_DOWNLOAD_FOLDER,
                displayName = mp3File.name,
            ) ?: throw IllegalStateException("Could not save MP3 into Music/$DEFAULT_DOWNLOAD_FOLDER")

            val _unused = savedUri
            MediaScanner.buildPortableKey(DEFAULT_DOWNLOAD_FOLDER, mp3File.name)
        } finally {
            workDir.deleteRecursively()
        }
    }

    suspend fun updateEngine(context: Context): String = withContext(Dispatchers.IO) {
        val status = try {
            YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.NIGHTLY)
        } catch (_: Exception) {
            YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
        }
        when (status) {
            YoutubeDL.UpdateStatus.DONE -> "yt-dlp updated to the latest version!"
            YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "yt-dlp is already up to date."
            else -> "Update check finished."
        }
    }
}
