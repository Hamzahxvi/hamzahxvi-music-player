package com.hamzahxvi.musicplayer

import com.hamzahxvi.musicplayer.data.EmbeddedTagReader
import com.hamzahxvi.musicplayer.data.LibraryStore
import com.hamzahxvi.musicplayer.data.LyricsParser
import com.hamzahxvi.musicplayer.data.Mp3Downloader
import com.hamzahxvi.musicplayer.data.OnlineLyricsClient
import com.hamzahxvi.musicplayer.data.WifiSyncClient
import com.hamzahxvi.musicplayer.model.PersistedLibraryState
import com.hamzahxvi.musicplayer.model.SyncBundleDto
import com.hamzahxvi.musicplayer.model.SyncPlaylistDto
import com.hamzahxvi.musicplayer.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

class LyricsAndSyncTest {
    @Test
    fun parsesMultiLanguageEmbeddedLyrics() {
        val raw = """
            === [Japanese] ===
            光の旋律
            空に響く

            === [English] ===
            Melody of light
            Resonating in the sky
        """.trimIndent()

        val entries = LyricsParser.parse(raw)
        assertEquals(2, entries.size)
        assertEquals("Japanese", entries[0].language)
        assertTrue(entries[0].content.contains("光の旋律"))
        assertEquals("English", entries[1].language)
        assertTrue(entries[1].content.contains("Melody of light"))
    }

    @Test
    fun parsesId3v2UsltUtf8Lyrics() {
        val lyrics = "=== [Japanese] ===\n光の旋律"
        val framePayload = ByteArrayOutputStream().apply {
            write(3) // UTF-8
            write("jpn".toByteArray(StandardCharsets.ISO_8859_1))
            write(0) // empty description null terminator
            write(lyrics.toByteArray(StandardCharsets.UTF_8))
        }.toByteArray()

        val frameSize = framePayload.size
        val tagBodySize = 10 + frameSize
        val id3 = ByteArrayOutputStream().apply {
            write("ID3".toByteArray(StandardCharsets.ISO_8859_1))
            write(3) // ID3v2.3
            write(0)
            write(0)
            // syncsafe tag size
            write((tagBodySize shr 21) and 0x7F)
            write((tagBodySize shr 14) and 0x7F)
            write((tagBodySize shr 7) and 0x7F)
            write(tagBodySize and 0x7F)
            // USLT frame header
            write("USLT".toByteArray(StandardCharsets.ISO_8859_1))
            write((frameSize shr 24) and 0xFF)
            write((frameSize shr 16) and 0xFF)
            write((frameSize shr 8) and 0xFF)
            write(frameSize and 0xFF)
            write(0)
            write(0)
            write(framePayload)
        }.toByteArray()

        val extracted = EmbeddedTagReader.parseId3v2Lyrics(id3)
        assertEquals(lyrics, extracted)
    }

    @Test
    fun mergesWindowsSyncBundleWithAndroidTracks() {
        val androidTrack = Track(
            id = 1L,
            contentUri = "content://media/external/audio/media/1",
            filePath = "/storage/emulated/0/Music/Japanese/Never Ending.mp3",
            relativeKey = "Japanese/Never Ending.mp3",
            folderName = "Japanese",
            title = "Never Ending",
            artist = "Kalafina",
            album = "After Eden",
            durationMs = 263_000L,
            dateAddedSec = 1_700_000_000L,
            format = "MP3",
        )

        val bundle = SyncBundleDto(
            version = 1,
            exportedAt = 1_700_000_000L,
            favourites = listOf("Japanese/Never Ending.mp3"),
            playlists = listOf(
                SyncPlaylistDto(
                    name = "Kalafina Favs",
                    description = "Synced from Windows",
                    trackKeys = listOf("Japanese/Never Ending.mp3"),
                )
            ),
            customTrackOrder = listOf("Japanese/Never Ending.mp3"),
        )

        val (state, result) = LibraryStore.mergeSyncBundle(
            bundle = bundle,
            tracks = listOf(androidTrack),
            currentState = PersistedLibraryState(),
        )

        assertEquals(1, result.favouritesRestored)
        assertEquals(1, result.playlistsMerged)
        assertEquals(1, result.tracksMatched)
        assertEquals(0, result.tracksUnmatched)
        assertEquals(listOf("Japanese/Never Ending.mp3"), state.favourites)
        assertEquals("Kalafina Favs", state.playlists[0].name)
        assertEquals("Synced from Windows", state.playlists[0].description)
    }

    @Test
    fun parsesWifiDiscoveryBeaconAndFiltersDownloaderResults() {
        val pc = WifiSyncClient.parseDiscoveryBeacon("HAMZAHXVI_SYNC|192.168.1.42|48521|HAMZAH-PC|16")
        assertNotNull(pc)
        assertEquals("192.168.1.42", pc!!.ip)
        assertEquals(48521, pc.port)
        assertEquals("HAMZAH-PC", pc.pcName)
        assertEquals(16, pc.trackCount)

        assertTrue(Mp3Downloader.shouldFilterOut("Kalafina - Never Ending (Official Music Video)", "Sony"))
        assertTrue(Mp3Downloader.shouldFilterOut("Aimer - Last Stardust Live Concert", "Live"))
        assertTrue(Mp3Downloader.shouldFilterOut("Acoustic Cover by Someone", "Covers"))
        assertFalse(Mp3Downloader.shouldFilterOut("Never Ending", "Kalafina - Topic"))

        assertEquals("Japanese", OnlineLyricsClient.detectLanguageLabel("光の旋律が空に響くよ"))
        assertEquals("English", OnlineLyricsClient.detectLanguageLabel("Melody of light in the sky"))
    }

    @Test
    fun preservesPipeDelimitedLinesAndPolishesRomaji() {
        val parts = OnlineLyricsClient.splitPipeDelimited("Line one ||| Line two ||| Line three", 3)
        assertEquals(listOf("Line one", "Line two", "Line three"), parts)

        val polished = OnlineLyricsClient.polishRomajiLine("-Kun no na wa  ,  hikari !")
        assertEquals("Kimi no na wa, hikari!", polished)
    }
}
