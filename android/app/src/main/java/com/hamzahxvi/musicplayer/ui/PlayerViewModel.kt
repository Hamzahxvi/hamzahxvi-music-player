package com.hamzahxvi.musicplayer.ui

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.hamzahxvi.musicplayer.data.EmbeddedTagReader
import com.hamzahxvi.musicplayer.data.LibraryStore
import com.hamzahxvi.musicplayer.data.MediaScanner
import com.hamzahxvi.musicplayer.model.LyricEntry
import com.hamzahxvi.musicplayer.model.PersistedLibraryState
import com.hamzahxvi.musicplayer.model.Playlist
import com.hamzahxvi.musicplayer.model.RepeatMode
import com.hamzahxvi.musicplayer.model.SortMode
import com.hamzahxvi.musicplayer.model.Track
import com.hamzahxvi.musicplayer.playback.PlaybackService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class PlayerUiState(
    val tracks: List<Track> = emptyList(),
    val favourites: Set<String> = emptySet(),
    val playlists: List<Playlist> = emptyList(),
    val customOrderIndex: Map<String, Int> = emptyMap(),
    val isScanning: Boolean = false,
    val searchQuery: String = "",
    val sortMode: SortMode = SortMode.CUSTOM,
    val currentTrackKey: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val currentLyrics: List<LyricEntry> = emptyList(),
    val syncMessage: String? = null,
    val syncIsError: Boolean = false,
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val store = LibraryStore(application)
    private var controller: MediaController? = null

    private val _ui = MutableStateFlow(PlayerUiState())
    val ui: StateFlow<PlayerUiState> = _ui.asStateFlow()

    init {
        val persisted = store.loadState()
        applyPersistedState(persisted)
        connectController()
        startProgressTicker()
    }

    private fun applyPersistedState(state: PersistedLibraryState) {
        val orderMap = state.customTrackOrder.withIndex().associate { (i, k) -> k to i }
        _ui.update {
            it.copy(
                favourites = state.favourites.toSet(),
                playlists = state.playlists,
                customOrderIndex = orderMap,
            )
        }
    }

    private fun persistCurrentState() {
        val cur = _ui.value
        val orderedKeys = cur.tracks
            .sortedBy { cur.customOrderIndex[it.relativeKey] ?: Int.MAX_VALUE }
            .map { it.relativeKey }
        store.saveState(
            PersistedLibraryState(
                favourites = cur.favourites.toList(),
                playlists = cur.playlists,
                customTrackOrder = orderedKeys,
            )
        )
    }

    private fun connectController() {
        viewModelScope.launch {
            try {
                val ctx = getApplication<Application>()
                val token = SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))
                val ctrl = MediaController.Builder(ctx, token).buildAsync().await()
                controller = ctrl
                ctrl.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _ui.update { it.copy(isPlaying = isPlaying) }
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val key = mediaItem?.mediaId
                        _ui.update {
                            it.copy(
                                currentTrackKey = key,
                                durationMs = ctrl.duration.coerceAtLeast(0L),
                                positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                            )
                        }
                        if (key != null) loadLyricsForTrackKey(key)
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        _ui.update {
                            it.copy(
                                durationMs = ctrl.duration.coerceAtLeast(0L),
                                positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                                isPlaying = ctrl.isPlaying,
                            )
                        }
                    }

                    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                        _ui.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
                    }

                    override fun onRepeatModeChanged(repeatMode: Int) {
                        val mapped = when (repeatMode) {
                            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                            else -> RepeatMode.OFF
                        }
                        _ui.update { it.copy(repeatMode = mapped) }
                    }
                })

                val activeKey = ctrl.currentMediaItem?.mediaId
                _ui.update {
                    it.copy(
                        currentTrackKey = activeKey,
                        isPlaying = ctrl.isPlaying,
                        positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                        durationMs = ctrl.duration.coerceAtLeast(0L),
                        shuffleEnabled = ctrl.shuffleModeEnabled,
                    )
                }
                if (activeKey != null) loadLyricsForTrackKey(activeKey)
            } catch (_: Exception) {
            }
        }
    }

    private fun startProgressTicker() {
        viewModelScope.launch {
            while (true) {
                val ctrl = controller
                if (ctrl != null && ctrl.isPlaying) {
                    _ui.update {
                        it.copy(
                            positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                            durationMs = ctrl.duration.coerceAtLeast(0L),
                        )
                    }
                }
                delay(250L)
            }
        }
    }

    fun scanLibrary() {
        viewModelScope.launch {
            _ui.update { it.copy(isScanning = true) }
            val scanned = withContext(Dispatchers.IO) {
                MediaScanner.scanDeviceAudio(getApplication())
            }
            _ui.update { it.copy(tracks = scanned, isScanning = false) }
            _ui.value.currentTrackKey?.let { loadLyricsForTrackKey(it) }
        }
    }

    fun setSearchQuery(q: String) {
        _ui.update { it.copy(searchQuery = q) }
    }

    fun setSortMode(mode: SortMode) {
        _ui.update { it.copy(sortMode = mode) }
    }

    fun getCoverFile(fileName: String?): File? = store.getPlaylistCoverFile(fileName)

    fun sortedTracks(source: List<Track>, keepOriginalOrder: Boolean = false): List<Track> {
        val state = _ui.value
        val q = state.searchQuery.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            source
        } else {
            source.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q)
            }
        }

        if (keepOriginalOrder && state.sortMode == SortMode.CUSTOM) {
            return filtered
        }

        return when (state.sortMode) {
            SortMode.CUSTOM -> filtered.sortedWith(
                compareBy<Track> { state.customOrderIndex[it.relativeKey] ?: Int.MAX_VALUE }
                    .thenBy { it.artist.lowercase() }
                    .thenBy { it.title.lowercase() }
            )
            SortMode.NAME -> filtered.sortedBy { it.title.lowercase() }
            SortMode.RECENT -> filtered.sortedByDescending { it.dateAddedSec }
        }
    }

    fun playTrack(track: Track, queue: List<Track>) {
        val ctrl = controller ?: return
        val effectiveQueue = if (queue.isEmpty()) listOf(track) else queue
        val startIndex = effectiveQueue.indexOfFirst { it.relativeKey == track.relativeKey }
            .coerceAtLeast(0)

        val items = effectiveQueue.map { t ->
            MediaItem.Builder()
                .setMediaId(t.relativeKey)
                .setUri(Uri.parse(t.contentUri))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(t.title)
                        .setArtist(t.artist)
                        .setAlbumTitle(t.album)
                        .build()
                )
                .build()
        }

        ctrl.setMediaItems(items, startIndex, 0L)
        ctrl.prepare()
        ctrl.play()

        _ui.update {
            it.copy(
                currentTrackKey = track.relativeKey,
                durationMs = track.durationMs,
                positionMs = 0L,
                isPlaying = true,
            )
        }
        loadLyricsForTrackKey(track.relativeKey)
    }

    fun togglePlayPause() {
        val ctrl = controller ?: return
        if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
    }

    fun seekTo(positionMs: Long) {
        val ctrl = controller ?: return
        ctrl.seekTo(positionMs.coerceAtLeast(0L))
        _ui.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun nextTrack() {
        controller?.seekToNextMediaItem()
    }

    fun previousTrack() {
        val ctrl = controller ?: return
        if (ctrl.currentPosition > 3000L) {
            ctrl.seekTo(0L)
        } else {
            ctrl.seekToPreviousMediaItem()
        }
    }

    fun toggleShuffle() {
        val ctrl = controller ?: return
        ctrl.shuffleModeEnabled = !ctrl.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val ctrl = controller ?: return
        ctrl.repeatMode = when (ctrl.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun toggleFavourite(relativeKey: String) {
        _ui.update { state ->
            val next = state.favourites.toMutableSet()
            if (!next.add(relativeKey)) next.remove(relativeKey)
            state.copy(favourites = next)
        }
        persistCurrentState()
    }

    fun createPlaylist(name: String, description: String = "") {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val pl = Playlist(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            description = description.trim(),
        )
        _ui.update { it.copy(playlists = it.playlists + pl) }
        persistCurrentState()
    }

    fun addTrackToPlaylist(playlistId: String, trackKey: String) {
        _ui.update { state ->
            val updated = state.playlists.map { pl ->
                if (pl.id == playlistId && trackKey !in pl.trackKeys) {
                    pl.copy(trackKeys = pl.trackKeys + trackKey)
                } else {
                    pl
                }
            }
            state.copy(playlists = updated)
        }
        persistCurrentState()
    }

    fun deletePlaylist(playlistId: String) {
        _ui.update { state ->
            state.copy(playlists = state.playlists.filterNot { it.id == playlistId })
        }
        persistCurrentState()
    }

    fun loadLyricsForTrackKey(relativeKey: String) {
        val track = _ui.value.tracks.find { it.relativeKey == relativeKey } ?: return
        if (track.lyricsLoaded) {
            _ui.update { it.copy(currentLyrics = track.lyricEntries) }
            return
        }
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.IO) {
                EmbeddedTagReader.readLyrics(getApplication(), track.contentUri, track.format)
            }
            _ui.update { state ->
                val updatedTracks = state.tracks.map { t ->
                    if (t.relativeKey == relativeKey) {
                        t.copy(lyricsLoaded = true, lyricEntries = parsed)
                    } else {
                        t
                    }
                }
                state.copy(
                    tracks = updatedTracks,
                    currentLyrics = if (state.currentTrackKey == relativeKey) parsed else state.currentLyrics,
                )
            }
        }
    }

    fun importSyncFileUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver
                        .openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        ?: throw IllegalStateException("Could not open selected sync file")
                }

                val cur = _ui.value
                val currentPersisted = PersistedLibraryState(
                    favourites = cur.favourites.toList(),
                    playlists = cur.playlists,
                    customTrackOrder = cur.tracks
                        .sortedBy { cur.customOrderIndex[it.relativeKey] ?: Int.MAX_VALUE }
                        .map { it.relativeKey },
                )

                val (nextState, result) = withContext(Dispatchers.IO) {
                    store.importSyncJson(raw, cur.tracks, currentPersisted)
                }

                store.saveState(nextState)
                applyPersistedState(nextState)
                _ui.update {
                    it.copy(
                        syncIsError = false,
                        syncMessage = "Synced! ${result.playlistsMerged} playlists merged, ${result.favouritesRestored} favourites restored, ${result.tracksMatched} songs matched" +
                            if (result.tracksUnmatched > 0) " (${result.tracksUnmatched} not synced to phone yet)." else ".",
                    )
                }
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        syncIsError = true,
                        syncMessage = "Import failed: ${e.message ?: "Invalid sync file"}",
                    )
                }
            }
        }
    }

    fun exportSyncFileUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val cur = _ui.value
                val currentPersisted = PersistedLibraryState(
                    favourites = cur.favourites.toList(),
                    playlists = cur.playlists,
                    customTrackOrder = cur.tracks
                        .sortedBy { cur.customOrderIndex[it.relativeKey] ?: Int.MAX_VALUE }
                        .map { it.relativeKey },
                )
                withContext(Dispatchers.IO) {
                    val content = store.exportSyncJson(currentPersisted, cur.tracks)
                    getApplication<Application>().contentResolver
                        .openOutputStream(uri, "wt")
                        ?.bufferedWriter()
                        ?.use { it.write(content) }
                        ?: throw IllegalStateException("Could not write to selected location")
                }
                _ui.update {
                    it.copy(
                        syncIsError = false,
                        syncMessage = "Exported hamzahxvi-sync.json cleanly! You can import it on Windows anytime.",
                    )
                }
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        syncIsError = true,
                        syncMessage = "Export failed: ${e.message ?: "Unknown error"}",
                    )
                }
            }
        }
    }

    override fun onCleared() {
        controller?.release()
        controller = null
        super.onCleared()
    }
}
