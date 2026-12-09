package com.hamzahxvi.musicplayer.data

import com.hamzahxvi.musicplayer.model.OnlineLyricResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class TranslateLyricsResult(
    val translatedText: String,
    val romanizedText: String?,
    val detectedSourceLang: String,
)

object OnlineLyricsClient {
    private val LRC_PREFIX_REGEX = Regex("""^((?:\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?\]\s*)+)""")
    private val LRC_META_LINE_REGEX = Regex("""^\[[a-zA-Z]{2,}:.*\]$""")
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

    /**
     * Translates or romanizes lyrics via Google Translate while preserving LRC timestamps
     * and exact line-by-line structure using a `\n|||\n` delimiter.
     * Pass targetLangCode = "romaji" to generate clean Japanese/Korean/Chinese romanization.
     */
    suspend fun translateLyrics(
        text: String,
        targetLangCode: String,
    ): TranslateLyricsResult = withContext(Dispatchers.IO) {
        val raw = text.trim()
        require(raw.isNotEmpty()) { "Lyrics text is empty." }

        val target = targetLangCode.trim().lowercase().ifEmpty { "en" }
        val isRomajiMode = target == "romaji"
        val apiTarget = if (isRomajiMode) "en" else target

        val rawLines = raw.split(Regex("""\r?\n"""))
        val prefixes = Array(rawLines.size) { "" }
        val bodies = Array(rawLines.size) { "" }

        for (i in rawLines.indices) {
            val line = rawLines[i]
            val trimmed = line.trim()
            if (trimmed.isEmpty() || LRC_META_LINE_REGEX.matches(trimmed)) {
                prefixes[i] = line
                bodies[i] = ""
                continue
            }
            val match = LRC_PREFIX_REGEX.find(line)
            if (match != null) {
                prefixes[i] = match.value
                bodies[i] = line.substring(match.value.length).trim()
            } else {
                prefixes[i] = ""
                bodies[i] = line.trim()
            }
        }

        val nonEmptyIndices = bodies.indices.filter { bodies[it].isNotEmpty() }
        if (nonEmptyIndices.isEmpty()) {
            return@withContext TranslateLyricsResult(
                translatedText = raw,
                romanizedText = if (isRomajiMode) raw else null,
                detectedSourceLang = "auto",
            )
        }

        val outTranslated = bodies.copyOf()
        val outRomanized = Array(bodies.size) { "" }
        var detectedSource = "auto"

        // Process in chunks of ~1400 chars so Google Translate returns every line cleanly
        var chunkStart = 0
        while (chunkStart < nonEmptyIndices.size) {
            val chunkIndices = mutableListOf<Int>()
            var chunkLen = 0
            while (chunkStart < nonEmptyIndices.size) {
                val idx = nonEmptyIndices[chunkStart]
                val lineLen = bodies[idx].length + 5
                if (chunkIndices.isNotEmpty() && chunkLen + lineLen > 1400) break
                chunkIndices.add(idx)
                chunkLen += lineLen
                chunkStart++
            }

            val joined = chunkIndices.joinToString("\n|||\n") { bodies[it] }
            val (transChunk, romajiChunk, srcLang) = callGoogleTranslate(joined, apiTarget)
            if (detectedSource == "auto" && srcLang.isNotBlank()) {
                detectedSource = srcLang
            }

            val transParts = splitPipeDelimited(transChunk, chunkIndices.size)
            val romajiParts = if (romajiChunk != null) {
                splitPipeDelimited(romajiChunk, chunkIndices.size)
            } else {
                null
            }

            for (pos in chunkIndices.indices) {
                val origIdx = chunkIndices[pos]
                val tLine = transParts.getOrNull(pos)?.trim().orEmpty()
                outTranslated[origIdx] = tLine.ifEmpty { bodies[origIdx] }
                val rLine = romajiParts?.getOrNull(pos)?.trim().orEmpty()
                if (rLine.isNotEmpty()) {
                    outRomanized[origIdx] = polishRomajiLine(rLine)
                }
            }
        }

        val finalTranslated = rawLines.indices.joinToString("\n") { i ->
            if (bodies[i].isEmpty()) prefixes[i] else "${prefixes[i]}${outTranslated[i]}"
        }

        val hasAnyRomaji = outRomanized.any { it.isNotBlank() }
        val finalRomanized = if (hasAnyRomaji) {
            rawLines.indices.joinToString("\n") { i ->
                if (bodies[i].isEmpty()) {
                    prefixes[i]
                } else {
                    val r = outRomanized[i].ifBlank { outTranslated[i] }
                    "${prefixes[i]}$r"
                }
            }
        } else {
            null
        }

        TranslateLyricsResult(
            translatedText = if (isRomajiMode) (finalRomanized ?: finalTranslated) else finalTranslated,
            romanizedText = finalRomanized,
            detectedSourceLang = detectedSource,
        )
    }

    private fun callGoogleTranslate(
        chunk: String,
        targetLang: String,
    ): Triple<String, String?, String> {
        val url = URL(
            "https://translate.googleapis.com/translate_a/single" +
                "?client=gtx&sl=auto&tl=${URLEncoder.encode(targetLang, "UTF-8")}&dt=t&dt=rm",
        )
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10_000
            readTimeout = 20_000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setRequestProperty("User-Agent", "Mozilla/5.0")
        }
        try {
            val formBody = "q=${URLEncoder.encode(chunk, "UTF-8")}"
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(formBody)
                writer.flush()
            }
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("Translation service returned HTTP ${conn.responseCode}")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONArray(body)
            val segments = root.optJSONArray(0) ?: JSONArray()

            val translatedBuf = StringBuilder()
            val romanizedBuf = StringBuilder()
            for (i in 0 until segments.length()) {
                val seg = segments.optJSONArray(i) ?: continue
                val t = seg.optString(0, "")
                if (t.isNotEmpty() && t != "null") {
                    translatedBuf.append(t)
                }
                if (seg.length() >= 4) {
                    val r = seg.optString(3, "")
                    if (r.isNotEmpty() && r != "null") {
                        romanizedBuf.append(r)
                    }
                }
            }
            val detected = root.optString(2, "auto").ifBlank { "auto" }
            val romajiStr = romanizedBuf.toString().trim().ifEmpty { null }
            return Triple(translatedBuf.toString(), romajiStr, detected)
        } finally {
            conn.disconnect()
        }
    }

    internal fun splitPipeDelimited(raw: String, expectedCount: Int): List<String> {
        if (expectedCount <= 1) return listOf(raw.trim())
        val normalized = raw.replace("\r\n", "\n")
        val pipeSplit = normalized
            .split(Regex("""\s*\|\s*\|\s*\|\s*"""))
            .map { it.trim() }
        if (pipeSplit.size == expectedCount) return pipeSplit

        val lineSplit = normalized.lines().map { it.trim() }.filter { it.isNotEmpty() && it != "|||" }
        if (lineSplit.size == expectedCount) return lineSplit

        return pipeSplit
    }

    internal fun polishRomajiLine(line: String): String {
        var s = line.replace(Regex("""\s+"""), " ").trim()
        // Fix common Japanese romanization artifacts from Google Translate
        s = s.replace(Regex("""(?:(?<=^)|(?<=\s))-?[Kk]un\b(?=\s+(?:no|ga|wa|wo|o|ni|to|mo|e|de)\b)"""), "Kimi")
        s = s.replace(Regex("""\s+([,!?.'"])"""), "$1")
        return s.trim()
    }
}
