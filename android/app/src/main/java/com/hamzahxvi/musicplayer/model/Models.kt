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
    val genre: String = "",
    val durationMs: Long,
    val dateAddedSec: Long,
    val sizeBytes: Long = 0L,
    val format: String,
    val customCoverPath: String? = null,
    val lyricsLoaded: Boolean = false,
    val lyricEntries: List<LyricEntry> = emptyList(),
)

@Serializable
data class TrackDetailsOverride(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val coverFileName: String? = null,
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
    LISTEN_COUNT("Listen Count"),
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
data class ListeningEntry(
    val dayKey: String, // YYYY-MM-DD
    val trackKey: String,
    val seconds: Long = 0L,
    val plays: Int = 0,
)

@Serializable
data class PersistedLibraryState(
    val favourites: List<String> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val customTrackOrder: List<String> = emptyList(),
    val folderOrder: List<String> = emptyList(),
    val hiddenFolders: List<String> = emptyList(),
    val localLyrics: Map<String, List<LyricEntry>> = emptyMap(),
    val trackOverrides: Map<String, TrackDetailsOverride> = emptyMap(),
    val themeId: String = "clear-glass",
    val showDockLabels: Boolean = true,
    val listeningLog: List<ListeningEntry> = emptyList(),
    val lastWifiIp: String = "",
    val lastWifiPin: String = "",
    val lastTrackKey: String? = null,
    val lastPositionMs: Long = 0L,
    val lastQueueKeys: List<String> = emptyList(),
    val lastShuffle: Boolean = false,
    val lastRepeatMode: String = "OFF",
)

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val downloadUrl: String,
    val releaseNotes: String,
)

data class SyncImportResult(
    val playlistsMerged: Int,
    val favouritesRestored: Int,
    val tracksMatched: Int,
    val tracksUnmatched: Int,
)

data class DiscoveredPc(
    val ip: String,
    val port: Int,
    val pcName: String,
    val trackCount: Int,
    val lastSeenMs: Long = System.currentTimeMillis(),
)

@Serializable
data class WifiTrackEntryDto(
    val relativeKey: String,
    val folderName: String,
    val fileName: String,
    val size: Long = 0L,
    val modifiedMs: Long = 0L,
)

@Serializable
data class WifiManifestDto(
    val pcName: String = "Windows PC",
    val tracks: List<WifiTrackEntryDto> = emptyList(),
    val bundle: SyncBundleDto = SyncBundleDto(),
)

data class WifiSyncProgress(
    val active: Boolean = false,
    val message: String = "",
    val completed: Int = 0,
    val total: Int = 0,
)

data class SongSearchCandidate(
    val id: String,
    val title: String,
    val channel: String,
    val durationSecs: Long,
    val url: String,
    val isOfficialTopic: Boolean,
)

data class SongSearchResult(
    val query: String,
    val candidates: List<SongSearchCandidate>,
    val filteredOutCount: Int,
)

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    CONVERTING,
    COMPLETED,
    FAILED,
}

data class AndroidDownloadJob(
    val id: String,
    val queryOrUrl: String,
    val title: String,
    val status: DownloadStatus,
    val progress: Float = 0f,
    val detail: String = "",
    val savedRelativeKey: String? = null,
    val error: String? = null,
)

data class OnlineLyricResult(
    val id: Long,
    val trackName: String,
    val artistName: String,
    val albumName: String,
    val durationSecs: Double,
    val detectedLanguage: String,
    val lyrics: String,
)
