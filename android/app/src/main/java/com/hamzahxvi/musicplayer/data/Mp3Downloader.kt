package com.hamzahxvi.musicplayer.data

import android.content.Context
import android.media.MediaMetadataRetriever
import com.hamzahxvi.musicplayer.model.SongSearchCandidate
import com.hamzahxvi.musicplayer.model.SongSearchResult
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

data class DownloadedTrackResult(
    val relativeKey: String,
    val displayName: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val coverBytes: ByteArray?,
)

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
    ): DownloadedTrackResult = withContext(Dispatchers.IO) {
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

            onProgress(0.96f, "Matching accurate song metadata & cover art...")
            val enriched = enrichDownloadedAudio(mp3File)
            val ext = mp3File.extension.ifBlank { "mp3" }.lowercase()
            val safeTitle = MediaScanner.sanitizeFileStem(enriched.title)
            val cleanDisplayName = if (safeTitle.isNotBlank()) "$safeTitle.$ext" else mp3File.name

            val savedUri = MediaScanner.saveAudioFileToMusicStore(
                context = context,
                sourceFile = mp3File,
                folderName = DEFAULT_DOWNLOAD_FOLDER,
                displayName = cleanDisplayName,
            ) ?: throw IllegalStateException("Could not save MP3 into Music/$DEFAULT_DOWNLOAD_FOLDER")

            val _unused = savedUri
            val relKey = MediaScanner.buildPortableKey(DEFAULT_DOWNLOAD_FOLDER, cleanDisplayName)
            DownloadedTrackResult(
                relativeKey = relKey,
                displayName = cleanDisplayName,
                title = enriched.title,
                artist = enriched.artist,
                album = enriched.album,
                genre = enriched.genre,
                coverBytes = enriched.coverBytes,
            )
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

    private data class EnrichedMeta(
        val title: String,
        val artist: String,
        val album: String,
        val genre: String,
        val coverBytes: ByteArray?,
    )

    private fun enrichDownloadedAudio(mp3File: File): EnrichedMeta {
        var rawTitle = mp3File.nameWithoutExtension
        var rawArtist = ""
        var durationMs = 0L

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(mp3File.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.trim()?.takeIf { it.isNotEmpty() }?.let { rawTitle = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.trim()?.takeIf { it.isNotEmpty() }?.let { rawArtist = it }
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        val (cleanTitle, cleanArtist) = cleanYouTubeTitleAndArtist(rawTitle, rawArtist)
        val itunes = lookupItunesMetadata(cleanTitle, cleanArtist, durationMs)
        return itunes ?: EnrichedMeta(
            title = cleanTitle,
            artist = cleanArtist,
            album = "Unknown Album",
            genre = "",
            coverBytes = null,
        )
    }

    internal fun cleanYouTubeTitleAndArtist(rawTitle: String, rawUploader: String): Pair<String, String> {
        var t = rawTitle.trim()
        if (t.contains('|')) {
            val left = t.substringBefore('|').trim()
            if (left.length >= 3) t = left
        }

        val junkMarkers = listOf(
            "official music video", "official video", "official audio",
            "official lyric video", "official lyrics", "official mv",
            "music video", "lyric video", "lyrics video", "audio only",
            "full audio", "full song", "high quality", "hq audio",
            "hd", "hq", "4k", "mv", "m/v", "lyrics", "lirik",
            "audio", "visualizer", "remastered", "topic",
        )
        val bracketRegex = Regex("""[\(\[【]([^\)\]】]+)[\)\]】]""")
        t = bracketRegex.replace(t) { m ->
            val inside = m.groupValues[1].lowercase()
            if (junkMarkers.any { inside.contains(it) }) "" else m.value
        }.replace(Regex("""\s+"""), " ").trim()

        var artist = rawUploader.trim()
        for (suffix in listOf(" - Topic", " - topic", "VEVO", "Vevo", " Official", " OFFICIAL", " Music", " Channel")) {
            if (artist.endsWith(suffix)) {
                artist = artist.removeSuffix(suffix).trim()
            }
        }

        for (sep in listOf(" - ", " – ", " — ")) {
            val idx = t.indexOf(sep)
            if (idx >= 2 && idx + sep.length < t.length - 1) {
                val left = t.substring(0, idx).trim()
                val right = t.substring(idx + sep.length).trim()
                if (left.length >= 2 && right.length >= 2) {
                    artist = left
                    t = right
                    break
                }
            }
        }

        t = t.trim('"', '\'', '「', '」', '『', '』', '-', ' ').ifBlank { rawTitle.trim() }
        artist = artist.trim().ifBlank { "Unknown Artist" }
        return t to artist
    }

    private fun wordOverlap(a: String, b: String): Float {
        fun words(s: String) = s.lowercase()
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .split(' ')
            .filter { it.length >= 2 }
            .toSet()
        val wa = words(a)
        val wb = words(b)
        if (wa.isEmpty() || wb.isEmpty()) return 0f
        val inter = wa.intersect(wb).size.toFloat()
        return inter / maxOf(wa.size, wb.size).toFloat()
    }

    private fun lookupItunesMetadata(
        cleanTitle: String,
        cleanArtist: String,
        durationMs: Long,
    ): EnrichedMeta? {
        val queries = if (cleanArtist.isNotBlank() && cleanArtist != "Unknown Artist") {
            listOf("$cleanTitle $cleanArtist", cleanTitle)
        } else {
            listOf(cleanTitle)
        }

        var bestScore = 0f
        var bestItem: JSONObject? = null

        for (q in queries) {
            try {
                val enc = URLEncoder.encode(q, "UTF-8")
                val conn = (URL("https://itunes.apple.com/search?term=$enc&media=music&entity=song&limit=8")
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    setRequestProperty("User-Agent", "hamzahxvi-music-player/0.4")
                }
                val body = try {
                    if (conn.responseCode != 200) continue
                    conn.inputStream.bufferedReader().use { it.readText() }
                } finally {
                    conn.disconnect()
                }
                val results = JSONObject(body).optJSONArray("results") ?: continue
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val trackName = item.optString("trackName").trim()
                    val artistName = item.optString("artistName").trim()
                    if (trackName.isEmpty() || artistName.isEmpty()) continue

                    val tScore = wordOverlap(cleanTitle, trackName)
                    val aScore = if (cleanArtist != "Unknown Artist") wordOverlap(cleanArtist, artistName) else 0.25f
                    val itemDur = item.optLong("trackTimeMillis", 0L)
                    val durBonus = if (durationMs > 0L && itemDur > 0L) {
                        val diff = abs(durationMs - itemDur)
                        when {
                            diff <= 8_000L -> 0.25f
                            diff <= 20_000L -> 0.12f
                            diff >= 60_000L -> -0.25f
                            else -> 0f
                        }
                    } else {
                        0f
                    }
                    val tl = trackName.lowercase()
                    val ql = cleanTitle.lowercase()
                    val penalty = if ((tl.contains("karaoke") && !ql.contains("karaoke")) ||
                        (tl.contains("instrumental") && !ql.contains("instrumental")) ||
                        (tl.contains("sped up") && !ql.contains("sped up"))
                    ) -0.5f else 0f

                    val score = tScore * 0.65f + aScore * 0.35f + durBonus + penalty
                    if (score >= 0.42f && score > bestScore) {
                        bestScore = score
                        bestItem = item
                    }
                }
                if (bestScore >= 0.72f) break
            } catch (_: Exception) {
            }
        }

        val match = bestItem ?: return null
        val artUrl = match.optString("artworkUrl100").takeIf { it.isNotBlank() }
            ?.replace("100x100bb", "600x600bb")
        val coverBytes = artUrl?.let { urlStr ->
            try {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5_000
                    readTimeout = 5_000
                }
                try {
                    if (conn.responseCode == 200) {
                        conn.inputStream.use { it.readBytes() }.takeIf { it.size > 200 }
                    } else null
                } finally {
                    conn.disconnect()
                }
            } catch (_: Exception) {
                null
            }
        }

        return EnrichedMeta(
            title = match.optString("trackName").trim().ifBlank { cleanTitle },
            artist = match.optString("artistName").trim().ifBlank { cleanArtist },
            album = match.optString("collectionName").trim().ifBlank { "Unknown Album" },
            genre = match.optString("primaryGenreName").trim(),
            coverBytes = coverBytes,
        )
    }
}
