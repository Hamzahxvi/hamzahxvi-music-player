package com.hamzahxvi.musicplayer.data

import com.hamzahxvi.musicplayer.model.OnlineLyricResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object OnlineLyricsClient {
    suspend fun search(title: String, artist: String): List<OnlineLyricResult> = withContext(Dispatchers.IO) {
        val cleanArtist = if (artist.equals("Unknown Artist", ignoreCase = true)) "" else artist.trim()
        val query = listOf(title.trim(), cleanArtist).filter { it.isNotEmpty() }.joinToString(" ")
        if (query.isEmpty()) return@withContext emptyList()

        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = URL("https://lrclib.net/api/search?q=$encoded")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "hamzahxvi-music-player-android/0.2.0")
        }

        try {
            if (conn.responseCode !in 200..299) return@withContext emptyList()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(body)
            val results = mutableListOf<OnlineLyricResult>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val plain = obj.optString("plainLyrics", "").trim()
                val synced = obj.optString("syncedLyrics", "").trim()
                val text = synced.ifEmpty { plain }
                if (text.isBlank()) continue
                val plainForDetect = plain.ifEmpty { stripTimestamps(synced) }

                results.add(
                    OnlineLyricResult(
                        id = obj.optLong("id", i.toLong()),
                        trackName = obj.optString("trackName", title),
                        artistName = obj.optString("artistName", artist),
                        albumName = obj.optString("albumName", ""),
                        durationSecs = obj.optDouble("duration", 0.0),
                        detectedLanguage = detectLanguageLabel(plainForDetect),
                        lyrics = text,
                    )
                )
            }
            results.take(12)
        } finally {
            conn.disconnect()
        }
    }

    fun stripTimestamps(synced: String): String {
        if (synced.isBlank()) return ""
        return synced.lines()
            .map { it.replace(Regex("""\[\d+:\d+(?:\.\d+)?\]\s*"""), "") }
            .joinToString("\n")
            .trim()
    }

    internal fun detectLanguageLabel(text: String): String {
        var jp = 0
        var kr = 0
        var cn = 0
        for (ch in text) {
            val code = ch.code
            when {
                code in 0x3040..0x30FF -> jp++
                code in 0xAC00..0xD7AF -> kr++
                code in 0x4E00..0x9FFF -> cn++
            }
        }
        return when {
            jp >= 2 -> "Japanese"
            kr >= 2 -> "Korean"
            cn >= 8 -> "Chinese"
            else -> "English"
        }
    }
}
