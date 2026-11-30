package com.hamzahxvi.musicplayer.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import com.hamzahxvi.musicplayer.model.LyricEntry
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin reader for embedded lyrics (ID3v2 USLT / TXXX:LYRICS, FLAC Vorbis LYRICS, M4A ©lyr)
 * and LRU-cached album art via Android MediaMetadataRetriever.
 */
object EmbeddedTagReader {
    private const val MAX_HEADER_BYTES = 4 * 1024 * 1024 // 4 MB safety cap

    private val artCache = object : LruCache<String, Bitmap>(32 * 1024) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int = bitmap.byteCount / 1024
    }

    fun loadAlbumArt(context: Context, contentUri: String, maxSizePx: Int = 512): Bitmap? {
        val cacheKey = "$contentUri@$maxSizePx"
        artCache.get(cacheKey)?.let { return it }

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(contentUri))
            val bytes = retriever.embeddedPicture ?: return null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            var sample = 1
            while (opts.outWidth / sample > maxSizePx * 2 || opts.outHeight / sample > maxSizePx * 2) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
            if (bmp != null) {
                artCache.put(cacheKey, bmp)
            }
            bmp
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    fun readLyrics(context: Context, contentUri: String, format: String): List<LyricEntry> {
        val raw = try {
            context.contentResolver.openInputStream(Uri.parse(contentUri))?.use { stream ->
                readRawLyricsFromStream(stream, format.uppercase())
            }
        } catch (_: Exception) {
            null
        }
        return LyricsParser.parse(raw)
    }

    internal fun readRawLyricsFromStream(stream: InputStream, format: String): String? {
        val header = readUpTo(stream, MAX_HEADER_BYTES)
        if (header.size < 12) return null

        // Check ID3v2 header at start of file (MP3, some FLAC/WAV)
        if (header[0] == 'I'.code.toByte() && header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte()) {
            parseId3v2Lyrics(header)?.let { return it }
        }

        return when (format) {
            "FLAC" -> parseFlacVorbisLyrics(header)
            "M4A", "MP4", "AAC" -> parseMp4Lyrics(header)
            "WAV" -> parseWavId3Lyrics(header)
            else -> {
                parseFlacVorbisLyrics(header)
                    ?: parseMp4Lyrics(header)
                    ?: parseWavId3Lyrics(header)
            }
        }
    }

    private fun readUpTo(stream: InputStream, limit: Int): ByteArray {
        val chunks = mutableListOf<ByteArray>()
        var total = 0
        val buf = ByteArray(16 * 1024)
        while (total < limit) {
            val toRead = minOf(buf.size, limit - total)
            val n = stream.read(buf, 0, toRead)
            if (n <= 0) break
            chunks.add(buf.copyOf(n))
            total += n
        }
        val out = ByteArray(total)
        var offset = 0
        for (c in chunks) {
            System.arraycopy(c, 0, out, offset, c.size)
            offset += c.size
        }
        return out
    }

    internal fun parseId3v2Lyrics(data: ByteArray, startOffset: Int = 0): String? {
        if (startOffset + 10 > data.size) return null
        if (data[startOffset] != 'I'.code.toByte() ||
            data[startOffset + 1] != 'D'.code.toByte() ||
            data[startOffset + 2] != '3'.code.toByte()
        ) {
            return null
        }

        val majorVersion = data[startOffset + 3].toInt() and 0xFF
        val flags = data[startOffset + 5].toInt() and 0xFF
        val tagSize = readSyncSafeInt(data, startOffset + 6)
        val endPos = minOf(data.size, startOffset + 10 + tagSize)
        var pos = startOffset + 10

        // Skip extended header if present
        if ((flags and 0x40) != 0 && pos + 4 <= endPos) {
            val extSize = if (majorVersion >= 4) readSyncSafeInt(data, pos) else readBigEndianInt(data, pos)
            pos += if (majorVersion >= 4) extSize else extSize + 4
        }

        var txxxLyrics: String? = null

        while (pos + 10 <= endPos) {
            if (data[pos] == 0.toByte()) break
            val frameId = String(data, pos, 4, StandardCharsets.ISO_8859_1)
            val frameSize = if (majorVersion >= 4) {
                readSyncSafeInt(data, pos + 4)
            } else {
                readBigEndianInt(data, pos + 4)
            }
            pos += 10
            if (frameSize <= 0 || pos + frameSize > endPos) break

            if (frameId == "USLT") {
                decodeUsltFrame(data, pos, frameSize)?.let { return it }
            } else if (frameId == "TXXX" && txxxLyrics == null) {
                decodeTxxxLyricsFrame(data, pos, frameSize)?.let { txxxLyrics = it }
            }

            pos += frameSize
        }

        return txxxLyrics
    }

    private fun decodeUsltFrame(data: ByteArray, offset: Int, length: Int): String? {
        if (length < 5) return null
        val encoding = data[offset].toInt() and 0xFF
        // Bytes [offset+1 .. offset+3] are 3-byte ISO-639-2 language code
        val contentStart = offset + 4
        val contentEnd = offset + length

        val (charset, nullTermWidth) = id3Charset(encoding)
        val descEnd = findNullTerminator(data, contentStart, contentEnd, nullTermWidth)
        val lyricsStart = if (descEnd >= 0) descEnd + nullTermWidth else contentStart
        if (lyricsStart >= contentEnd) return null

        val text = decodeString(data, lyricsStart, contentEnd - lyricsStart, encoding, charset)
            .trimEnd('\u0000')
            .trim()
        return text.ifEmpty { null }
    }

    private fun decodeTxxxLyricsFrame(data: ByteArray, offset: Int, length: Int): String? {
        if (length < 3) return null
        val encoding = data[offset].toInt() and 0xFF
        val (charset, nullTermWidth) = id3Charset(encoding)
        val start = offset + 1
        val end = offset + length
        val descEnd = findNullTerminator(data, start, end, nullTermWidth)
        if (descEnd < 0) return null
        val desc = decodeString(data, start, descEnd - start, encoding, charset).trim()
        if (!desc.equals("LYRICS", ignoreCase = true) && !desc.equals("UNSYNCEDLYRICS", ignoreCase = true)) {
            return null
        }
        val valStart = descEnd + nullTermWidth
        if (valStart >= end) return null
        val text = decodeString(data, valStart, end - valStart, encoding, charset)
            .trimEnd('\u0000')
            .trim()
        return text.ifEmpty { null }
    }

    private fun id3Charset(encoding: Int): Pair<Charset, Int> = when (encoding) {
        0 -> StandardCharsets.ISO_8859_1 to 1
        1 -> StandardCharsets.UTF_16 to 2
        2 -> StandardCharsets.UTF_16BE to 2
        3 -> StandardCharsets.UTF_8 to 1
        else -> StandardCharsets.UTF_8 to 1
    }

    private fun decodeString(
        data: ByteArray,
        offset: Int,
        len: Int,
        encoding: Int,
        charset: Charset,
    ): String {
        if (len <= 0) return ""
        // Handle UTF-16 BOM explicitly so LE/BE both decode cleanly
        if (encoding == 1 && len >= 2) {
            val b0 = data[offset].toInt() and 0xFF
            val b1 = data[offset + 1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) {
                return String(data, offset + 2, len - 2, StandardCharsets.UTF_16LE)
            } else if (b0 == 0xFE && b1 == 0xFF) {
                return String(data, offset + 2, len - 2, StandardCharsets.UTF_16BE)
            }
        }
        return String(data, offset, len, charset)
    }

    private fun findNullTerminator(data: ByteArray, start: Int, end: Int, width: Int): Int {
        var i = start
        if (width == 1) {
            while (i < end) {
                if (data[i] == 0.toByte()) return i
                i++
            }
        } else {
            while (i + 1 < end) {
                if (data[i] == 0.toByte() && data[i + 1] == 0.toByte()) return i
                i += 2
            }
        }
        return -1
    }

    private fun parseWavId3Lyrics(data: ByteArray): String? {
        if (data.size < 12) return null
        if (String(data, 0, 4, StandardCharsets.ISO_8859_1) != "RIFF") return null
        var pos = 12
        while (pos + 8 <= data.size) {
            val chunkId = String(data, pos, 4, StandardCharsets.ISO_8859_1)
            val chunkSize = ByteBuffer.wrap(data, pos + 4, 4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .int
            pos += 8
            if (chunkSize < 0 || pos + chunkSize > data.size) break
            if (chunkId.equals("id3 ", ignoreCase = true)) {
                parseId3v2Lyrics(data, pos)?.let { return it }
            }
            pos += chunkSize + (chunkSize and 1)
        }
        return null
    }

    private fun parseFlacVorbisLyrics(data: ByteArray): String? {
        if (data.size < 8) return null
        if (String(data, 0, 4, StandardCharsets.ISO_8859_1) != "fLaC") return null
        var pos = 4
        while (pos + 4 <= data.size) {
            val headerByte = data[pos].toInt() and 0xFF
            val isLast = (headerByte and 0x80) != 0
            val blockType = headerByte and 0x7F
            val length = ((data[pos + 1].toInt() and 0xFF) shl 16) or
                ((data[pos + 2].toInt() and 0xFF) shl 8) or
                (data[pos + 3].toInt() and 0xFF)
            pos += 4
            if (pos + length > data.size) break
            if (blockType == 4) {
                // VORBIS_COMMENT block
                return parseVorbisCommentBlock(data, pos, pos + length)
            }
            pos += length
            if (isLast) break
        }
        return null
    }

    private fun parseVorbisCommentBlock(data: ByteArray, start: Int, end: Int): String? {
        var pos = start
        if (pos + 4 > end) return null
        val vendorLen = ByteBuffer.wrap(data, pos, 4).order(ByteOrder.LITTLE_ENDIAN).int
        pos += 4 + vendorLen
        if (pos + 4 > end) return null
        val commentCount = ByteBuffer.wrap(data, pos, 4).order(ByteOrder.LITTLE_ENDIAN).int
        pos += 4

        for (i in 0 until commentCount) {
            if (pos + 4 > end) break
            val len = ByteBuffer.wrap(data, pos, 4).order(ByteOrder.LITTLE_ENDIAN).int
            pos += 4
            if (len < 0 || pos + len > end) break
            val entry = String(data, pos, len, StandardCharsets.UTF_8)
            pos += len
            val eq = entry.indexOf('=')
            if (eq > 0) {
                val key = entry.substring(0, eq).uppercase()
                if (key == "LYRICS" || key == "UNSYNCEDLYRICS") {
                    val value = entry.substring(eq + 1).trim()
                    if (value.isNotEmpty()) return value
                }
            }
        }
        return null
    }

    private fun parseMp4Lyrics(data: ByteArray): String? {
        // Scan for the ©lyr atom signature (0xA9, 'l', 'y', 'r') followed by a 'data' sub-atom
        val marker0 = 0xA9.toByte()
        val marker1 = 'l'.code.toByte()
        val marker2 = 'y'.code.toByte()
        val marker3 = 'r'.code.toByte()

        var i = 4
        while (i + 20 < data.size) {
            if (data[i] == marker0 && data[i + 1] == marker1 && data[i + 2] == marker2 && data[i + 3] == marker3) {
                val atomSize = readBigEndianInt(data, i - 4)
                val atomEnd = minOf(data.size, i - 4 + atomSize)
                var sub = i + 4
                while (sub + 16 <= atomEnd) {
                    val subSize = readBigEndianInt(data, sub)
                    val subType = String(data, sub + 4, 4, StandardCharsets.ISO_8859_1)
                    if (subSize <= 16 || sub + subSize > atomEnd) break
                    if (subType == "data") {
                        val text = String(data, sub + 16, subSize - 16, StandardCharsets.UTF_8).trim()
                        if (text.isNotEmpty()) return text
                    }
                    sub += subSize
                }
            }
            i++
        }
        return null
    }

    private fun readSyncSafeInt(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0x7F) shl 21) or
            ((data[offset + 1].toInt() and 0x7F) shl 14) or
            ((data[offset + 2].toInt() and 0x7F) shl 7) or
            (data[offset + 3].toInt() and 0x7F)
    }

    private fun readBigEndianInt(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0xFF) shl 24) or
            ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)
    }
}
