package com.hamzahxvi.musicplayer.model

import kotlinx.serialization.Serializable

@Serializable
data class LyricEntry(
    val language: String,
    val content: String,
)

data class Track(
    val id: Long,
    val contentUri: String,
    val filePath: String,
    val relativeKey: String,
    val folderName: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val dateAddedSec: Long,
    val format: String,
    val lyricsLoaded: Boolean = false,
    val lyricEntries: List<LyricEntry> = emptyList(),
)

@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val description: String = "",
    val coverFileName: String? = null,
    val trackKeys: List<String> = emptyList(),
)

enum class SortMode(val label: String) {
    CUSTOM("Custom Order"),
    NAME("Name"),
    RECENT("Recently Added"),
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

@Serializable
data class SyncPlaylistDto(
    val name: String,
    val description: String = "",
    val coverBase64: String? = null,
    val coverMime: String? = null,
    val trackKeys: List<String> = emptyList(),
)

@Serializable
data class SyncBundleDto(
    val version: Int = 1,
    val exportedAt: Long = 0,
    val favourites: List<String> = emptyList(),
    val playlists: List<SyncPlaylistDto> = emptyList(),
    val customTrackOrder: List<String> = emptyList(),
)

@Serializable
data class PersistedLibraryState(
    val favourites: List<String> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val customTrackOrder: List<String> = emptyList(),
)

data class SyncImportResult(
    val playlistsMerged: Int,
    val favouritesRestored: Int,
    val tracksMatched: Int,
    val tracksUnmatched: Int,
)
