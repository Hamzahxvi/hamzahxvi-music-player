package com.hamzahxvi.musicplayer.ui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentSender
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.hamzahxvi.musicplayer.HamzahxviApplication
import com.hamzahxvi.musicplayer.data.AppUpdateChecker
import com.hamzahxvi.musicplayer.data.DeleteTrackResult
import com.hamzahxvi.musicplayer.data.EmbeddedTagReader
import com.hamzahxvi.musicplayer.data.LibraryStore
import com.hamzahxvi.musicplayer.data.MediaScanner
import com.hamzahxvi.musicplayer.data.Mp3Downloader
import com.hamzahxvi.musicplayer.data.OnlineLyricsClient
import com.hamzahxvi.musicplayer.data.WifiSyncClient
import com.hamzahxvi.musicplayer.model.AndroidDownloadJob
import com.hamzahxvi.musicplayer.model.AppUpdateInfo
import com.hamzahxvi.musicplayer.model.DiscoveredPc
import com.hamzahxvi.musicplayer.model.DownloadStatus
import com.hamzahxvi.musicplayer.model.ListeningEntry
import com.hamzahxvi.musicplayer.model.LyricEntry
import com.hamzahxvi.musicplayer.model.OnlineLyricResult
import com.hamzahxvi.musicplayer.model.PersistedLibraryState
import com.hamzahxvi.musicplayer.model.Playlist
import com.hamzahxvi.musicplayer.model.RepeatMode
import com.hamzahxvi.musicplayer.model.SongSearchCandidate
import com.hamzahxvi.musicplayer.model.SongSearchResult
import com.hamzahxvi.musicplayer.model.SortMode
import com.hamzahxvi.musicplayer.model.Track
import com.hamzahxvi.musicplayer.model.TrackDetailsOverride
import com.hamzahxvi.musicplayer.model.WifiSyncProgress
import com.hamzahxvi.musicplayer.playback.PlaybackService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

data class PlayerUiState(
    val allTracks: List<Track> = emptyList(),
    val favourites: Set<String> = emptySet(),
    val playlists: List<Playlist> = emptyList(),
    val customTrackOrder: List<String> = emptyList(),
    val customOrderIndex: Map<String, Int> = emptyMap(),
    val folderOrder: List<String> = emptyList(),
    val hiddenFolders: Set<String> = emptySet(),
    val localLyrics: Map<String, List<LyricEntry>> = emptyMap(),
    val trackOverrides: Map<String, TrackDetailsOverride> = emptyMap(),
    val themeId: String = DEFAULT_THEME_ID,
    val showDockLabels: Boolean = true,
    val listeningLog: List<ListeningEntry> = emptyList(),
    // In-app update notification
    val availableUpdate: AppUpdateInfo? = null,
    val checkingUpdate: Boolean = false,
    val updateStatusMessage: String? = null,
    val updateDownloadProgress: Float? = null,
    // Delete music confirmation / feedback
    val pendingDeleteIntentSender: IntentSender? = null,
    val pendingDeleteTrackKey: String? = null,
    val deleteFeedback: String? = null,
    val isScanning: Boolean = false,
    val searchQuery: String = "",
    val sortMode: SortMode = SortMode.CUSTOM,
    val currentTrackKey: String? = null,
    val activeQueueKeys: List<String> = emptyList(),
    val queueSourceLabel: String = "All Songs",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val currentLyrics: List<LyricEntry> = emptyList(),
    // Online lyrics search
    val lyricsSearching: Boolean = false,
    val lyricsSearchResults: List<OnlineLyricResult> = emptyList(),
    val lyricsSearchError: String? = null,
    // Wi-Fi Sync & File Sync
    val discoveredPcs: List<DiscoveredPc> = emptyList(),
    val lastWifiIp: String = "",
    val lastWifiPin: String = "",
    val wifiSyncProgress: WifiSyncProgress = WifiSyncProgress(),
    val syncMessage: String? = null,
    val syncIsError: Boolean = false,
    // Built-in MP3 Downloader & Song Preview
    val downloadJobs: List<AndroidDownloadJob> = emptyList(),
    val songSearching: Boolean = false,
    val songSearchResult: SongSearchResult? = null,
    val songSearchError: String? = null,
    val previewCandidateId: String? = null,
    val previewLoading: Boolean = false,
    val previewPlaying: Boolean = false,
    val previewError: String? = null,
    val ytDlpUpdateMessage: String? = null,
    val ytDlpUpdating: Boolean = false,
) {
    /** Visible tracks excluding any folders the user chose to hide (e.g. Download meme clips). */
    val tracks: List<Track>
        get() = if (hiddenFolders.isEmpty()) {
            allTracks
        } else {
            allTracks.filter { it.folderName !in hiddenFolders }
        }
}

class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val store = LibraryStore(application)
    private var controller: MediaController? = null
    private var previewPlayer: ExoPlayer? = null
    private var previewJob: Job? = null
    private val previewUrlCache = mutableMapOf<String, String>()
    private var discoveryJob: Job? = null
    private var autoRefreshJob: Job? = null
    private var mediaObserver: ContentObserver? = null

    private var savedLastTrackKey: String? = null
    private var savedLastPositionMs: Long = 0L
    private var savedLastQueueKeys: List<String> = emptyList()
    private var savedLastShuffle: Boolean = false
    private var savedLastRepeatMode: RepeatMode = RepeatMode.OFF
    private var hasRestoredLastPlayback: Boolean = false

    private val _ui = MutableStateFlow(PlayerUiState())
    val ui: StateFlow<PlayerUiState> = _ui.asStateFlow()

    val downloaderEngineState = HamzahxviApplication.downloaderState

    init {
        val persisted = store.loadState()
        applyPersistedState(persisted)
        connectController()
        startProgressTicker()
        registerMediaStoreAutoRefresh()
        checkForUpdates(manual = false)
    }

    private fun registerMediaStoreAutoRefresh() {
        try {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    autoRefreshJob?.cancel()
                    autoRefreshJob = viewModelScope.launch {
                        delay(1200L)
                        scanLibrary(triggerSystemScan = false)
                    }
                }
            }
            getApplication<Application>().contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                observer,
            )
            mediaObserver = observer
        } catch (_: Exception) {
        }
    }

    private fun applyPersistedState(state: PersistedLibraryState) {
        savedLastTrackKey = state.lastTrackKey
        savedLastPositionMs = state.lastPositionMs.coerceAtLeast(0L)
        savedLastQueueKeys = state.lastQueueKeys
        savedLastShuffle = state.lastShuffle
        savedLastRepeatMode = runCatching { RepeatMode.valueOf(state.lastRepeatMode) }
            .getOrDefault(RepeatMode.OFF)

        val orderMap = state.customTrackOrder.withIndex().associate { (i, k) -> k to i }
        _ui.update {
            it.copy(
                favourites = state.favourites.toSet(),
                playlists = state.playlists,
                customTrackOrder = state.customTrackOrder,
                customOrderIndex = orderMap,
                folderOrder = state.folderOrder,
                hiddenFolders = state.hiddenFolders.toSet(),
                localLyrics = state.localLyrics,
                trackOverrides = state.trackOverrides,
                themeId = state.themeId,
                showDockLabels = state.showDockLabels,
                listeningLog = state.listeningLog,
                lastWifiIp = state.lastWifiIp,
                lastWifiPin = state.lastWifiPin,
                shuffleEnabled = savedLastShuffle,
                repeatMode = savedLastRepeatMode,
            )
        }
    }

    private fun snapshotPersistedState(): PersistedLibraryState {
        val cur = _ui.value
        val activeKey = cur.currentTrackKey ?: savedLastTrackKey
        val activePos = (controller?.currentPosition?.takeIf { it >= 0L } ?: cur.positionMs)
            .coerceAtLeast(0L)
            .takeIf { cur.currentTrackKey != null }
            ?: savedLastPositionMs
        return PersistedLibraryState(
            favourites = cur.favourites.toList(),
            playlists = cur.playlists,
            customTrackOrder = cur.customTrackOrder,
            folderOrder = cur.folderOrder,
            hiddenFolders = cur.hiddenFolders.toList(),
            localLyrics = cur.localLyrics,
            trackOverrides = cur.trackOverrides,
            themeId = cur.themeId,
            showDockLabels = cur.showDockLabels,
            listeningLog = cur.listeningLog,
            lastWifiIp = cur.lastWifiIp,
            lastWifiPin = cur.lastWifiPin,
            lastTrackKey = activeKey,
            lastPositionMs = activePos,
            lastQueueKeys = savedLastQueueKeys,
            lastShuffle = cur.shuffleEnabled,
            lastRepeatMode = cur.repeatMode.name,
        )
    }

    fun savePlaybackStateNow() {
        val ctrl = controller
        val curKey = _ui.value.currentTrackKey
        if (curKey != null) {
            savedLastTrackKey = curKey
            if (ctrl != null) {
                savedLastPositionMs = ctrl.currentPosition.coerceAtLeast(0L)
            } else {
                savedLastPositionMs = _ui.value.positionMs.coerceAtLeast(0L)
            }
        }
        val snapshot = snapshotPersistedState()
        viewModelScope.launch(Dispatchers.IO) {
            store.saveState(snapshot)
        }
    }

    private fun maybeRestoreLastPlayback() {
        if (hasRestoredLastPlayback) return
        val ctrl = controller ?: return
        val allTracks = _ui.value.allTracks
        if (allTracks.isEmpty()) return

        // If the background MediaSession already has an active queue/item, keep it!
        if (ctrl.mediaItemCount > 0 && ctrl.currentMediaItem != null) {
            hasRestoredLastPlayback = true
            return
        }

        val targetKey = savedLastTrackKey ?: return
        val trackByKey = allTracks.associateBy { it.relativeKey }
        val targetTrack = trackByKey[targetKey] ?: return
        hasRestoredLastPlayback = true

        val restoredQueue = savedLastQueueKeys.mapNotNull { trackByKey[it] }.let { q ->
            if (q.isEmpty()) {
                sortedTracks(_ui.value.tracks).ifEmpty { allTracks }
            } else if (q.any { it.relativeKey == targetKey }) {
                q
            } else {
                listOf(targetTrack) + q
            }
        }
        val startIndex = restoredQueue.indexOfFirst { it.relativeKey == targetKey }.coerceAtLeast(0)
        val clampedPos = if (targetTrack.durationMs > 0L) {
            savedLastPositionMs.coerceIn(0L, (targetTrack.durationMs - 500L).coerceAtLeast(0L))
        } else {
            savedLastPositionMs.coerceAtLeast(0L)
        }

        val items = restoredQueue.map { t ->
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

        ctrl.shuffleModeEnabled = savedLastShuffle
        ctrl.repeatMode = when (savedLastRepeatMode) {
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        }
        ctrl.setMediaItems(items, startIndex, clampedPos)
        ctrl.prepare()

        _ui.update {
            it.copy(
                currentTrackKey = targetTrack.relativeKey,
                positionMs = clampedPos,
                durationMs = targetTrack.durationMs,
                isPlaying = false,
                shuffleEnabled = savedLastShuffle,
                repeatMode = savedLastRepeatMode,
            )
        }
        loadLyricsForTrackKey(targetTrack.relativeKey)
    }

    private fun applyOverridesToTracks(
        rawTracks: List<Track>,
        overrides: Map<String, TrackDetailsOverride>,
    ): List<Track> {
        if (overrides.isEmpty()) return rawTracks
        return rawTracks.map { t ->
            val ov = overrides[t.relativeKey] ?: return@map t
            val coverPath = ov.coverFileName?.let { store.getPlaylistCoverFile(it)?.absolutePath }
            t.copy(
                title = ov.title?.takeIf { it.isNotBlank() } ?: t.title,
                artist = ov.artist?.takeIf { it.isNotBlank() } ?: t.artist,
                album = ov.album?.takeIf { it.isNotBlank() } ?: t.album,
                genre = ov.genre?.takeIf { it.isNotBlank() } ?: t.genre,
                customCoverPath = coverPath,
            )
        }
    }

    private fun persistCurrentState() {
        val snapshot = snapshotPersistedState()
        viewModelScope.launch(Dispatchers.IO) {
            store.saveState(snapshot)
        }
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
                        if (!isPlaying) {
                            savePlaybackStateNow()
                        }
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val key = mediaItem?.mediaId
                        val pos = ctrl.currentPosition.coerceAtLeast(0L)
                        if (key != null) {
                            savedLastTrackKey = key
                            savedLastPositionMs = pos
                        }
                        _ui.update {
                            it.copy(
                                currentTrackKey = key,
                                durationMs = ctrl.duration.coerceAtLeast(0L),
                                positionMs = pos,
                            )
                        }
                        if (key != null) {
                            loadLyricsForTrackKey(key)
                            persistCurrentState()
                        }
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
                        savedLastShuffle = shuffleModeEnabled
                        _ui.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
                        persistCurrentState()
                    }

                    override fun onRepeatModeChanged(repeatMode: Int) {
                        val mapped = when (repeatMode) {
                            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                            else -> RepeatMode.OFF
                        }
                        savedLastRepeatMode = mapped
                        _ui.update { it.copy(repeatMode = mapped) }
                        persistCurrentState()
                    }
                })

                val activeKey = ctrl.currentMediaItem?.mediaId
                if (activeKey != null) {
                    hasRestoredLastPlayback = true
                    savedLastTrackKey = activeKey
                    savedLastPositionMs = ctrl.currentPosition.coerceAtLeast(0L)
                    _ui.update {
                        it.copy(
                            currentTrackKey = activeKey,
                            isPlaying = ctrl.isPlaying,
                            positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                            durationMs = ctrl.duration.coerceAtLeast(0L),
                            shuffleEnabled = ctrl.shuffleModeEnabled,
                            repeatMode = when (ctrl.repeatMode) {
                                Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                                Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                                else -> RepeatMode.OFF
                            },
                        )
                    }
                    loadLyricsForTrackKey(activeKey)
                } else {
                    maybeRestoreLastPlayback()
                }
            } catch (_: Exception) {
            }
        }
    }

    private var lastLoggedTrackKey: String? = null

    private fun startProgressTicker() {
        viewModelScope.launch {
            var accumulatedMs = 0L
            var persistsCounter = 0
            while (true) {
                val ctrl = controller
                if (ctrl != null && ctrl.isPlaying) {
                    _ui.update {
                        it.copy(
                            positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                            durationMs = ctrl.duration.coerceAtLeast(0L),
                        )
                    }
                    accumulatedMs += 250L
                    if (accumulatedMs >= 5_000L) {
                        accumulatedMs = 0L
                        val activeKey = _ui.value.currentTrackKey
                        if (!activeKey.isNullOrBlank()) {
                            savedLastTrackKey = activeKey
                            savedLastPositionMs = ctrl.currentPosition.coerceAtLeast(0L)
                            val isNewPlay = lastLoggedTrackKey != activeKey
                            lastLoggedTrackKey = activeKey
                            recordListeningSeconds(activeKey, 5L, isNewPlay)
                            persistsCounter++
                            if (isNewPlay || persistsCounter >= 1) {
                                persistsCounter = 0
                                persistCurrentState()
                            }
                        }
                    }
                }
                delay(250L)
            }
        }
    }

    private fun recordListeningSeconds(trackKey: String, addedSeconds: Long, incrementPlay: Boolean) {
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val today = dayFmt.format(Date())
        val cutoffCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -90) }
        val cutoffKey = dayFmt.format(cutoffCal.time)

        _ui.update { state ->
            val list = state.listeningLog.filter { it.dayKey >= cutoffKey }.toMutableList()
            val idx = list.indexOfFirst { it.dayKey == today && it.trackKey == trackKey }
            if (idx >= 0) {
                val cur = list[idx]
                list[idx] = cur.copy(
                    seconds = cur.seconds + addedSeconds,
                    plays = cur.plays + if (incrementPlay) 1 else 0,
                )
            } else {
                list.add(
                    ListeningEntry(
                        dayKey = today,
                        trackKey = trackKey,
                        seconds = addedSeconds,
                        plays = if (incrementPlay) 1 else 0,
                    )
                )
            }
            state.copy(listeningLog = list)
        }
    }

    fun setThemeId(themeId: String) {
        val canonical = coerceThemeId(themeId)
        _ui.update { it.copy(themeId = canonical) }
        persistCurrentState()
    }

    fun setShowDockLabels(show: Boolean) {
        _ui.update { it.copy(showDockLabels = show) }
        persistCurrentState()
    }

    // --- Delete Music Function ---

    fun deleteTrack(track: Track) {
        viewModelScope.launch {
            if (_ui.value.currentTrackKey == track.relativeKey) {
                controller?.stop()
                controller?.clearMediaItems()
            }
            when (val res = withContext(Dispatchers.IO) { MediaScanner.deleteTrackFromDevice(getApplication(), track) }) {
                is DeleteTrackResult.Deleted -> {
                    finalizeTrackDeletion(track.relativeKey)
                }
                is DeleteTrackResult.NeedsConfirmation -> {
                    _ui.update {
                        it.copy(
                            pendingDeleteIntentSender = res.intentSender,
                            pendingDeleteTrackKey = track.relativeKey,
                        )
                    }
                }
                is DeleteTrackResult.Failed -> {
                    _ui.update { it.copy(deleteFeedback = res.reason) }
                }
            }
        }
    }

    fun onSystemDeleteResult(granted: Boolean) {
        val key = _ui.value.pendingDeleteTrackKey
        _ui.update { it.copy(pendingDeleteIntentSender = null, pendingDeleteTrackKey = null) }
        if (granted && key != null) {
            finalizeTrackDeletion(key)
        }
    }

    private fun finalizeTrackDeletion(relativeKey: String) {
        _ui.update { state ->
            val nextTracks = state.allTracks.filterNot { it.relativeKey == relativeKey }
            val nextFavs = state.favourites - relativeKey
            val nextPlaylists = state.playlists.map { pl ->
                pl.copy(trackKeys = pl.trackKeys.filterNot { it == relativeKey })
            }
            val nextOrder = state.customTrackOrder.filterNot { it == relativeKey }
            val nextOrderMap = nextOrder.withIndex().associate { (i, k) -> k to i }
            val wasCurrent = state.currentTrackKey == relativeKey
            state.copy(
                allTracks = nextTracks,
                favourites = nextFavs,
                playlists = nextPlaylists,
                customTrackOrder = nextOrder,
                customOrderIndex = nextOrderMap,
                localLyrics = state.localLyrics - relativeKey,
                trackOverrides = state.trackOverrides - relativeKey,
                currentTrackKey = if (wasCurrent) null else state.currentTrackKey,
                isPlaying = if (wasCurrent) false else state.isPlaying,
                currentLyrics = if (wasCurrent) emptyList() else state.currentLyrics,
                deleteFeedback = "Song deleted from device.",
            )
        }
        persistCurrentState()
        scanLibrary(triggerSystemScan = false)
    }

    fun clearDeleteFeedback() {
        _ui.update { it.copy(deleteFeedback = null) }
    }

    // --- In-App Update Notification & 1-Tap APK Installer ---

    fun checkForUpdates(manual: Boolean = false) {
        viewModelScope.launch {
            if (manual) {
                _ui.update { it.copy(checkingUpdate = true, updateStatusMessage = null) }
            }
            val info = AppUpdateChecker.checkForUpdate()
            _ui.update {
                it.copy(
                    availableUpdate = info,
                    checkingUpdate = false,
                    updateStatusMessage = when {
                        info != null -> "New version v${info.versionName} is ready!"
                        manual -> "You're already on the latest version."
                        else -> it.updateStatusMessage
                    },
                )
            }
        }
    }

    fun dismissUpdateBanner() {
        _ui.update { it.copy(availableUpdate = null, updateDownloadProgress = null) }
    }

    fun downloadAndInstallUpdate(onInstallIntentReady: (Intent) -> Unit) {
        val info = _ui.value.availableUpdate ?: return
        if (_ui.value.updateDownloadProgress != null) return
        viewModelScope.launch {
            _ui.update {
                it.copy(
                    updateDownloadProgress = 0.02f,
                    updateStatusMessage = "Downloading v${info.versionName}...",
                )
            }
            try {
                val ctx = getApplication<Application>()
                val apkFile = AppUpdateChecker.downloadUpdateApk(ctx, info.downloadUrl) { progress ->
                    _ui.update { it.copy(updateDownloadProgress = progress) }
                }
                val installIntent = AppUpdateChecker.buildInstallIntent(ctx, apkFile)
                _ui.update {
                    it.copy(
                        updateDownloadProgress = null,
                        updateStatusMessage = "Update downloaded — tap Install to upgrade.",
                    )
                }
                onInstallIntentReady(installIntent)
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        updateDownloadProgress = null,
                        updateStatusMessage = "Update download failed: ${e.message ?: "Check connection"}",
                    )
                }
            }
        }
    }

    fun scanLibrary(triggerSystemScan: Boolean = true) {
        viewModelScope.launch {
            _ui.update { it.copy(isScanning = true) }
            val ctx = getApplication<Application>()
            val scannedRaw = withContext(Dispatchers.IO) {
                if (triggerSystemScan) {
                    MediaScanner.triggerMediaStoreRefresh(ctx)
                }
                MediaScanner.scanDeviceAudio(ctx)
            }
            val scanned = applyOverridesToTracks(scannedRaw, _ui.value.trackOverrides)

            val scannedKeys = scanned.map { it.relativeKey }.toSet()
            val prevCurrent = _ui.value.currentTrackKey
            val currentStillExists = prevCurrent != null && prevCurrent in scannedKeys

            if (!currentStillExists && prevCurrent != null) {
                controller?.stop()
                controller?.clearMediaItems()
            }

            // Preserve custom order for existing tracks and append any new tracks
            val prevOrder = _ui.value.customTrackOrder
            val seen = mutableSetOf<String>()
            val nextOrder = buildList {
                for (k in prevOrder) {
                    if (k in scannedKeys && seen.add(k)) add(k)
                }
                for (t in scanned) {
                    if (seen.add(t.relativeKey)) add(t.relativeKey)
                }
            }
            val nextOrderMap = nextOrder.withIndex().associate { (i, k) -> k to i }

            _ui.update {
                it.copy(
                    allTracks = scanned,
                    customTrackOrder = nextOrder,
                    customOrderIndex = nextOrderMap,
                    isScanning = false,
                    currentTrackKey = if (currentStillExists) prevCurrent else null,
                    isPlaying = if (currentStillExists) it.isPlaying else false,
                    currentLyrics = if (currentStillExists) it.currentLyrics else emptyList(),
                )
            }
            if (currentStillExists) {
                prevCurrent?.let { loadLyricsForTrackKey(it) }
            } else {
                maybeRestoreLastPlayback()
            }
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
            SortMode.LISTEN_COUNT -> {
                val counts = listenCountsMap()
                val secondsMap = state.listeningLog.groupBy { it.trackKey }
                    .mapValues { (_, list) -> list.sumOf { it.seconds } }
                filtered.sortedWith(
                    compareByDescending<Track> { counts[it.relativeKey] ?: 0 }
                        .thenByDescending { secondsMap[it.relativeKey] ?: 0L }
                        .thenBy { it.title.lowercase() }
                )
            }
        }
    }

    fun listenCountsMap(): Map<String, Int> {
        val state = _ui.value
        val byTrack = mutableMapOf<String, Pair<Int, Long>>()
        for (entry in state.listeningLog) {
            val prev = byTrack[entry.trackKey]
            byTrack[entry.trackKey] = ((prev?.first ?: 0) + entry.plays) to ((prev?.second ?: 0L) + entry.seconds)
        }
        val trackByKey = state.allTracks.associateBy { it.relativeKey }
        val result = mutableMapOf<String, Int>()
        for ((key, pair) in byTrack) {
            val (plays, seconds) = pair
            val count = if (plays > 0) {
                plays
            } else if (seconds > 0L) {
                val trackSec = ((trackByKey[key]?.durationMs ?: 180_000L) / 1000L).coerceAtLeast(30L)
                (seconds / trackSec).toInt().coerceAtLeast(1)
            } else {
                0
            }
            if (count > 0) result[key] = count
        }
        return result
    }

    fun orderedFolders(): List<Pair<String, Int>> {
        val state = _ui.value
        val counts = state.allTracks.groupingBy { it.folderName }.eachCount()
        val orderIdx = state.folderOrder.withIndex().associate { (i, name) -> name to i }
        return counts.entries
            .sortedWith(
                compareBy<Map.Entry<String, Int>> { orderIdx[it.key] ?: Int.MAX_VALUE }
                    .thenBy { it.key.lowercase() }
            )
            .map { it.key to it.value }
    }

    fun visibleOrderedFolders(): List<Pair<String, Int>> {
        val hidden = _ui.value.hiddenFolders
        return orderedFolders().filterNot { (name, _) -> name in hidden }
    }

    fun toggleFolderHidden(folderName: String) {
        _ui.update { state ->
            val next = state.hiddenFolders.toMutableSet()
            if (!next.add(folderName)) next.remove(folderName)
            state.copy(hiddenFolders = next)
        }
        persistCurrentState()
    }

    fun removeFolderFromLibrary(folderName: String) {
        _ui.update { state ->
            state.copy(hiddenFolders = state.hiddenFolders + folderName)
        }
        persistCurrentState()
    }

    fun restoreFolderToLibrary(folderName: String) {
        _ui.update { state ->
            state.copy(hiddenFolders = state.hiddenFolders - folderName)
        }
        persistCurrentState()
    }

    fun addFolderFromTreeUri(treeUri: Uri) {
        viewModelScope.launch {
            val resolved = MediaScanner.resolveFolderFromTreeUri(treeUri)
            if (resolved != null) {
                val (folderName, dir) = resolved
                _ui.update { state ->
                    state.copy(hiddenFolders = state.hiddenFolders - folderName)
                }
                persistCurrentState()
                if (dir != null) {
                    withContext(Dispatchers.IO) {
                        MediaScanner.scanDirectoryForAudio(getApplication(), dir)
                    }
                }
            }
            scanLibrary(triggerSystemScan = true)
        }
    }

    /**
     * Moves a song up (delta = -1) or down (delta = +1) in the current visible list
     * and persists the new Custom Order immediately.
     */
    fun moveTrackCustomOrder(trackKey: String, delta: Int, displayedTracks: List<Track>) {
        val idx = displayedTracks.indexOfFirst { it.relativeKey == trackKey }
        if (idx < 0) return
        val targetIdx = (idx + delta).coerceIn(0, displayedTracks.lastIndex)
        if (targetIdx == idx) return

        val reorderedSubset = displayedTracks.map { it.relativeKey }.toMutableList()
        val moved = reorderedSubset.removeAt(idx)
        reorderedSubset.add(targetIdx, moved)

        val subsetSet = reorderedSubset.toSet()
        val fullOrder = _ui.value.customTrackOrder.ifEmpty { _ui.value.allTracks.map { it.relativeKey } }
        val iter = reorderedSubset.iterator()
        val merged = buildList {
            for (k in fullOrder) {
                if (k in subsetSet) {
                    if (iter.hasNext()) add(iter.next())
                } else {
                    add(k)
                }
            }
            while (iter.hasNext()) add(iter.next())
        }
        val orderMap = merged.withIndex().associate { (i, k) -> k to i }

        _ui.update {
            it.copy(
                sortMode = SortMode.CUSTOM,
                customTrackOrder = merged,
                customOrderIndex = orderMap,
            )
        }
        persistCurrentState()
    }

    fun moveTrackInPlaylist(playlistId: String, trackKey: String, delta: Int) {
        _ui.update { state ->
            val updated = state.playlists.map { pl ->
                if (pl.id != playlistId) {
                    pl
                } else {
                    val list = pl.trackKeys.toMutableList()
                    val idx = list.indexOf(trackKey)
                    val target = (idx + delta).coerceIn(0, list.lastIndex.coerceAtLeast(0))
                    if (idx >= 0 && target != idx) {
                        val moved = list.removeAt(idx)
                        list.add(target, moved)
                    }
                    pl.copy(trackKeys = list)
                }
            }
            state.copy(playlists = updated, sortMode = SortMode.CUSTOM)
        }
        persistCurrentState()
    }

    fun moveFolderOrder(folderName: String, delta: Int) {
        val current = orderedFolders().map { it.first }.toMutableList()
        val idx = current.indexOf(folderName)
        if (idx < 0) return
        val target = (idx + delta).coerceIn(0, current.lastIndex)
        if (target == idx) return
        val moved = current.removeAt(idx)
        current.add(target, moved)
        _ui.update { it.copy(folderOrder = current) }
        persistCurrentState()
    }

    fun movePlaylistOrder(playlistId: String, delta: Int) {
        _ui.update { state ->
            val list = state.playlists.toMutableList()
            val idx = list.indexOfFirst { it.id == playlistId }
            val target = (idx + delta).coerceIn(0, list.lastIndex.coerceAtLeast(0))
            if (idx >= 0 && target != idx) {
                val moved = list.removeAt(idx)
                list.add(target, moved)
            }
            state.copy(playlists = list)
        }
        persistCurrentState()
    }

    fun playTrack(track: Track, queue: List<Track>, sourceLabel: String = "All Songs") {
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

        val keys = effectiveQueue.map { it.relativeKey }
        hasRestoredLastPlayback = true
        savedLastTrackKey = track.relativeKey
        savedLastPositionMs = 0L
        savedLastQueueKeys = keys

        _ui.update {
            it.copy(
                currentTrackKey = track.relativeKey,
                activeQueueKeys = keys,
                queueSourceLabel = sourceLabel,
                durationMs = track.durationMs,
                positionMs = 0L,
                isPlaying = true,
            )
        }
        loadLyricsForTrackKey(track.relativeKey)
        persistCurrentState()
    }

    fun togglePlayPause() {
        val ctrl = controller ?: return
        if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
    }

    fun seekTo(positionMs: Long) {
        val ctrl = controller ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        ctrl.seekTo(clamped)
        savedLastPositionMs = clamped
        _ui.update { it.copy(positionMs = clamped) }
        persistCurrentState()
    }

    fun playNext(track: Track) {
        val ctrl = controller ?: return
        val item = MediaItem.Builder()
            .setMediaId(track.relativeKey)
            .setUri(Uri.parse(track.contentUri))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .build()
            )
            .build()
        if (ctrl.mediaItemCount == 0) {
            ctrl.setMediaItem(item)
            ctrl.prepare()
            ctrl.play()
            _ui.update { it.copy(activeQueueKeys = listOf(track.relativeKey)) }
        } else {
            val insertIndex = (ctrl.currentMediaItemIndex + 1).coerceIn(0, ctrl.mediaItemCount)
            ctrl.addMediaItem(insertIndex, item)
            _ui.update { state ->
                val cur = state.activeQueueKeys.toMutableList()
                val idx = insertIndex.coerceIn(0, cur.size)
                cur.add(idx, track.relativeKey)
                state.copy(activeQueueKeys = cur)
            }
        }
    }

    fun addToQueue(track: Track) {
        val ctrl = controller ?: return
        val item = MediaItem.Builder()
            .setMediaId(track.relativeKey)
            .setUri(Uri.parse(track.contentUri))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .build()
            )
            .build()
        if (ctrl.mediaItemCount == 0) {
            ctrl.setMediaItem(item)
            ctrl.prepare()
            ctrl.play()
            _ui.update { it.copy(activeQueueKeys = listOf(track.relativeKey)) }
        } else {
            ctrl.addMediaItem(item)
            _ui.update { state ->
                state.copy(activeQueueKeys = state.activeQueueKeys + track.relativeKey)
            }
        }
    }

    fun nextTrack() {
        val ctrl = controller ?: return
        ctrl.seekToNextMediaItem()
        ctrl.playWhenReady = true
        ctrl.play()
    }

    fun previousTrack() {
        val ctrl = controller ?: return
        if (ctrl.currentPosition > 3000L) {
            ctrl.seekTo(0L)
        } else {
            ctrl.seekToPreviousMediaItem()
        }
        ctrl.playWhenReady = true
        ctrl.play()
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

    fun createPlaylist(name: String, description: String = "", coverUri: Uri? = null) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val coverFileName = coverUri?.let {
                withContext(Dispatchers.IO) { store.saveCoverFromUri(it) }
            }
            val pl = Playlist(
                id = UUID.randomUUID().toString(),
                name = trimmed,
                description = description.trim(),
                coverFileName = coverFileName,
            )
            _ui.update { it.copy(playlists = it.playlists + pl) }
            persistCurrentState()
        }
    }

    fun updatePlaylistDetails(
        playlistId: String,
        name: String,
        description: String,
        newCoverUri: Uri? = null,
        removeCover: Boolean = false,
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val savedCover = if (!removeCover && newCoverUri != null) {
                withContext(Dispatchers.IO) { store.saveCoverFromUri(newCoverUri) }
            } else {
                null
            }
            _ui.update { state ->
                val updated = state.playlists.map { pl ->
                    if (pl.id != playlistId) {
                        pl
                    } else {
                        pl.copy(
                            name = trimmed,
                            description = description.trim(),
                            coverFileName = when {
                                removeCover -> null
                                savedCover != null -> savedCover
                                else -> pl.coverFileName
                            },
                        )
                    }
                }
                state.copy(playlists = updated)
            }
            persistCurrentState()
        }
    }

    fun addTracksToPlaylist(playlistId: String, trackKeys: List<String>) {
        if (trackKeys.isEmpty()) return
        _ui.update { state ->
            val updated = state.playlists.map { pl ->
                if (pl.id == playlistId) {
                    val merged = pl.trackKeys.toMutableList()
                    for (k in trackKeys) {
                        if (k !in merged) merged.add(k)
                    }
                    pl.copy(trackKeys = merged)
                } else {
                    pl
                }
            }
            state.copy(playlists = updated)
        }
        persistCurrentState()
    }

    fun removeTrackFromPlaylist(playlistId: String, trackKey: String) {
        _ui.update { state ->
            val updated = state.playlists.map { pl ->
                if (pl.id == playlistId) {
                    pl.copy(trackKeys = pl.trackKeys.filterNot { it == trackKey })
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
        val localSaved = _ui.value.localLyrics[relativeKey].orEmpty()
        val track = _ui.value.allTracks.find { it.relativeKey == relativeKey } ?: return
        if (track.lyricsLoaded) {
            _ui.update { it.copy(currentLyrics = mergeLyricEntries(track.lyricEntries, localSaved)) }
            return
        }
        viewModelScope.launch {
            val embedded = withContext(Dispatchers.IO) {
                EmbeddedTagReader.readLyrics(getApplication(), track.contentUri, track.format)
            }
            _ui.update { state ->
                val updatedTracks = state.allTracks.map { t ->
                    if (t.relativeKey == relativeKey) {
                        t.copy(lyricsLoaded = true, lyricEntries = embedded)
                    } else {
                        t
                    }
                }
                val merged = mergeLyricEntries(embedded, state.localLyrics[relativeKey].orEmpty())
                state.copy(
                    allTracks = updatedTracks,
                    currentLyrics = if (state.currentTrackKey == relativeKey) merged else state.currentLyrics,
                )
            }
        }
    }

    private fun mergeLyricEntries(embedded: List<LyricEntry>, local: List<LyricEntry>): List<LyricEntry> {
        if (local.isEmpty()) return embedded
        val byLang = LinkedHashMap<String, LyricEntry>()
        for (e in embedded) byLang[e.language.lowercase()] = e
        for (e in local) byLang[e.language.lowercase()] = e
        return byLang.values.toList()
    }

    fun searchOnlineLyrics(track: Track) {
        viewModelScope.launch {
            _ui.update {
                it.copy(
                    lyricsSearching = true,
                    lyricsSearchResults = emptyList(),
                    lyricsSearchError = null,
                )
            }
            try {
                val results = OnlineLyricsClient.search(track.title, track.artist)
                _ui.update {
                    it.copy(
                        lyricsSearching = false,
                        lyricsSearchResults = results,
                        lyricsSearchError = if (results.isEmpty()) "No online lyrics found for this song." else null,
                    )
                }
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        lyricsSearching = false,
                        lyricsSearchError = e.message ?: "Could not search LRCLIB right now.",
                    )
                }
            }
        }
    }

    fun saveOnlineLyricsForTrack(relativeKey: String, language: String, content: String) {
        val cleanLang = language.trim().ifEmpty { "Lyrics" }
        val cleanContent = content.trim()
        if (cleanContent.isEmpty()) return

        _ui.update { state ->
            val existingLocal = state.localLyrics[relativeKey].orEmpty().toMutableList()
            val idx = existingLocal.indexOfFirst { it.language.equals(cleanLang, ignoreCase = true) }
            if (idx >= 0) {
                existingLocal[idx] = LyricEntry(cleanLang, cleanContent)
            } else {
                existingLocal.add(LyricEntry(cleanLang, cleanContent))
            }
            val nextMap = state.localLyrics + (relativeKey to existingLocal)
            val embedded = state.allTracks.find { it.relativeKey == relativeKey }?.lyricEntries.orEmpty()
            val merged = mergeLyricEntries(embedded, existingLocal)
            state.copy(
                localLyrics = nextMap,
                currentLyrics = if (state.currentTrackKey == relativeKey) merged else state.currentLyrics,
            )
        }
        persistCurrentState()
    }

    // --- 1-Tap Wi-Fi Sync with Windows PC ---

    fun startPcDiscovery(forceRescan: Boolean = false) {
        if (!forceRescan && discoveryJob?.isActive == true) return
        discoveryJob?.cancel()
        val preferredIp = _ui.value.lastWifiIp.trim().ifEmpty { null }
        val onFound: (DiscoveredPc) -> Unit = { pc ->
            _ui.update { state ->
                val filtered = state.discoveredPcs.filterNot { it.ip == pc.ip }
                state.copy(discoveredPcs = listOf(pc) + filtered)
            }
        }
        discoveryJob = viewModelScope.launch {
            // 1. Passive UDP LAN broadcast listener
            launch {
                WifiSyncClient.listenForPcs(getApplication(), onFound)
            }
            // 2. Active parallel /24 subnet HTTP /ping fallback (works even if router/WSL drops UDP broadcasts!)
            launch {
                WifiSyncClient.scanSubnetForPcs(preferredIp = preferredIp, onPcFound = onFound)
            }
        }
    }

    fun stopPcDiscovery() {
        discoveryJob?.cancel()
        discoveryJob = null
    }

    fun syncFromWindowsPc(ip: String, port: Int, pin: String) {
        val (cleanIp, effectivePort) = WifiSyncClient.parseHostAndPort(ip, port)
        val cleanPin = pin.trim()
        if (cleanIp.isEmpty() || cleanPin.isEmpty()) {
            _ui.update {
                it.copy(
                    syncIsError = true,
                    syncMessage = "Tap your PC (or enter its IP address) and type the 4-digit code shown on Windows.",
                )
            }
            return
        }

        viewModelScope.launch {
            _ui.update {
                it.copy(
                    lastWifiIp = cleanIp,
                    lastWifiPin = cleanPin,
                    syncMessage = null,
                    syncIsError = false,
                    wifiSyncProgress = WifiSyncProgress(active = true, message = "Connecting to $cleanIp:$effectivePort...", 0, 1),
                )
            }
            persistCurrentState()

            try {
                val ctx = getApplication<Application>()
                val res = WifiSyncClient.syncFromWindowsPc(
                    context = ctx,
                    ip = cleanIp,
                    port = effectivePort,
                    pin = cleanPin,
                    existingTracks = _ui.value.allTracks,
                    onProgress = { msg, done, total ->
                        _ui.update {
                            it.copy(
                                wifiSyncProgress = WifiSyncProgress(
                                    active = true,
                                    message = msg,
                                    completed = done,
                                    total = total,
                                )
                            )
                        }
                    },
                )

                // Rescan device storage so newly saved songs are picked up immediately
                val freshTracksRaw = withContext(Dispatchers.IO) {
                    MediaScanner.scanDeviceAudio(ctx)
                }
                val freshTracks = applyOverridesToTracks(freshTracksRaw, _ui.value.trackOverrides)

                val currentPersisted = snapshotPersistedState()
                val (mergedState, mergeResult) = withContext(Dispatchers.IO) {
                    store.importSyncBundle(res.manifest.bundle, freshTracks, currentPersisted)
                }
                withContext(Dispatchers.IO) {
                    store.saveState(mergedState)
                }
                applyPersistedState(mergedState)
                _ui.update {
                    it.copy(
                        allTracks = freshTracks,
                        wifiSyncProgress = WifiSyncProgress(active = false),
                        syncIsError = false,
                        syncMessage = buildString {
                            append("Synced with ${res.manifest.pcName}! ")
                            if (res.downloadedCount > 0) append("${res.downloadedCount} new songs saved offline. ")
                            if (res.skippedCount > 0) append("${res.skippedCount} already up to date. ")
                            append("${mergeResult.playlistsMerged} playlists & ${mergeResult.favouritesRestored} favourites synced.")
                            if (res.failedCount > 0) append(" (${res.failedCount} failed)")
                        },
                    )
                }
            } catch (e: Exception) {
                val rawErr = e.message.orEmpty()
                val friendly = when {
                    rawErr.contains("timed out", ignoreCase = true) ||
                        rawErr.contains("ECONNREFUSED", ignoreCase = true) ||
                        rawErr.contains("EHOSTUNREACH", ignoreCase = true) ||
                        rawErr.contains("ENETUNREACH", ignoreCase = true) ->
                        "Could not reach $cleanIp:$effectivePort ($rawErr). Make sure Wi-Fi Sync is started on PC, Windows Firewall allows hamzahxvi, and your Wi-Fi router does not isolate devices."
                    rawErr.isNotBlank() -> rawErr
                    else -> "Could not connect to Windows PC. Check Wi-Fi & 4-digit code."
                }
                _ui.update {
                    it.copy(
                        wifiSyncProgress = WifiSyncProgress(active = false),
                        syncIsError = true,
                        syncMessage = friendly,
                    )
                }
            }
        }
    }

    fun pushChangesToWindowsPc(ip: String, port: Int, pin: String) {
        val (cleanIp, effectivePort) = WifiSyncClient.parseHostAndPort(ip, port)
        val cleanPin = pin.trim()
        if (cleanIp.isEmpty() || cleanPin.isEmpty()) {
            _ui.update {
                it.copy(syncIsError = true, syncMessage = "Select your PC (or enter its IP) and enter the 4-digit code first.")
            }
            return
        }
        viewModelScope.launch {
            _ui.update {
                it.copy(
                    wifiSyncProgress = WifiSyncProgress(active = true, message = "Sending playlists & favourites to PC...", 0, 1),
                    syncMessage = null,
                )
            }
            try {
                val bundleJson = withContext(Dispatchers.IO) {
                    store.exportSyncJson(snapshotPersistedState(), _ui.value.allTracks)
                }
                WifiSyncClient.pushBundleToWindowsPc(cleanIp, effectivePort, cleanPin, bundleJson)
                _ui.update {
                    it.copy(
                        wifiSyncProgress = WifiSyncProgress(active = false),
                        syncIsError = false,
                        syncMessage = "Sent your phone's playlists, favourites & custom order to Windows!",
                    )
                }
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        wifiSyncProgress = WifiSyncProgress(active = false),
                        syncIsError = true,
                        syncMessage = e.message ?: "Could not send changes to PC.",
                    )
                }
            }
        }
    }

    // --- Manual JSON Sync Fallback ---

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

                val (nextState, result) = withContext(Dispatchers.IO) {
                    store.importSyncJson(raw, _ui.value.allTracks, snapshotPersistedState())
                }

                withContext(Dispatchers.IO) { store.saveState(nextState) }
                applyPersistedState(nextState)
                _ui.update {
                    it.copy(
                        syncIsError = false,
                        syncMessage = "Synced! ${result.playlistsMerged} playlists, ${result.favouritesRestored} favourites, ${result.tracksMatched} songs matched.",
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
                withContext(Dispatchers.IO) {
                    val content = store.exportSyncJson(snapshotPersistedState(), _ui.value.allTracks)
                    getApplication<Application>().contentResolver
                        .openOutputStream(uri, "wt")
                        ?.bufferedWriter()
                        ?.use { it.write(content) }
                        ?: throw IllegalStateException("Could not write to selected location")
                }
                _ui.update {
                    it.copy(
                        syncIsError = false,
                        syncMessage = "Saved hamzahxvi-sync.json cleanly!",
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

    // --- Built-in MP3 Downloader (Same workflow as Windows!) ---

    fun searchSongsForDownload(query: String, avoidMvLiveCover: Boolean = true) {
        viewModelScope.launch {
            _ui.update {
                it.copy(
                    songSearching = true,
                    songSearchResult = null,
                    songSearchError = null,
                )
            }
            try {
                val res = Mp3Downloader.searchSongs(query, avoidMvLiveCover)
                _ui.update {
                    it.copy(
                        songSearching = false,
                        songSearchResult = res,
                        songSearchError = if (res.candidates.isEmpty()) {
                            "No clean audio tracks found (filtered out ${res.filteredOutCount} MV/Live/Cover results). Try adding \"audio\" or refining the song name."
                        } else {
                            null
                        },
                    )
                }
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        songSearching = false,
                        songSearchError = e.message ?: "Search failed. Check your internet connection.",
                    )
                }
            }
        }
    }

    fun dismissSongSearchResult() {
        stopSongPreview()
        _ui.update { it.copy(songSearchResult = null, songSearchError = null) }
    }

    fun toggleSongPreview(candidate: SongSearchCandidate) {
        if (_ui.value.previewCandidateId == candidate.id && (_ui.value.previewLoading || _ui.value.previewPlaying)) {
            stopSongPreview()
            return
        }
        stopSongPreview()
        // Pause main music player if currently playing so preview audio doesn't overlap
        if (controller?.isPlaying == true) {
            controller?.pause()
        }

        _ui.update {
            it.copy(
                previewCandidateId = candidate.id,
                previewLoading = true,
                previewPlaying = false,
                previewError = null,
            )
        }

        previewJob = viewModelScope.launch {
            try {
                val streamUrl = previewUrlCache[candidate.id] ?: Mp3Downloader.getPreviewAudioUrl(candidate.url).also {
                    previewUrlCache[candidate.id] = it
                }
                val player = ExoPlayer.Builder(getApplication()).build()
                previewPlayer = player
                player.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            _ui.update { it.copy(previewLoading = false, previewPlaying = true) }
                        } else if (playbackState == Player.STATE_ENDED) {
                            stopSongPreview()
                        }
                    }

                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        _ui.update {
                            it.copy(
                                previewLoading = false,
                                previewPlaying = false,
                                previewError = "Preview stream failed to play",
                            )
                        }
                    }
                })
                player.setMediaItem(MediaItem.fromUri(Uri.parse(streamUrl)))
                player.prepare()
                player.play()
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        previewLoading = false,
                        previewPlaying = false,
                        previewError = e.message ?: "Could not load preview",
                    )
                }
            }
        }
    }

    fun stopSongPreview() {
        previewJob?.cancel()
        previewJob = null
        try {
            previewPlayer?.stop()
            previewPlayer?.release()
        } catch (_: Exception) {
        }
        previewPlayer = null
        _ui.update {
            it.copy(
                previewCandidateId = null,
                previewLoading = false,
                previewPlaying = false,
                previewError = null,
            )
        }
    }

    fun saveTrackDetails(
        relativeKey: String,
        title: String,
        artist: String,
        album: String,
        genre: String,
        newCoverUri: Uri?,
        removeCover: Boolean,
        lyrics: List<LyricEntry>,
    ) {
        viewModelScope.launch {
            val existingTrack = _ui.value.allTracks.find { it.relativeKey == relativeKey }
            val existingOverride = _ui.value.trackOverrides[relativeKey]
            val savedCoverName = when {
                removeCover -> null
                newCoverUri != null -> withContext(Dispatchers.IO) { store.saveCoverFromUri(newCoverUri) }
                else -> existingOverride?.coverFileName
            }

            // Rename underlying audio file to "<Title>.<ext>" when title changed
            val renamed = if (existingTrack != null && title.isNotBlank() && title != existingTrack.title) {
                withContext(Dispatchers.IO) {
                    MediaScanner.renameTrackFileOnDevice(getApplication(), existingTrack, title)
                }
            } else {
                null
            }
            val finalKey = renamed?.first ?: relativeKey
            val finalFilePath = renamed?.second

            val nextOverride = TrackDetailsOverride(
                title = title,
                artist = artist,
                album = album,
                genre = genre.ifBlank { null },
                coverFileName = savedCoverName,
            )
            val coverPath = savedCoverName?.let { store.getPlaylistCoverFile(it)?.absolutePath }

            _ui.update { state ->
                val baseOverrides = if (finalKey != relativeKey) state.trackOverrides - relativeKey else state.trackOverrides
                val nextOverrides = baseOverrides + (finalKey to nextOverride)

                val baseLocalLyrics = if (finalKey != relativeKey) state.localLyrics - relativeKey else state.localLyrics
                val nextLocalLyrics = if (lyrics.isEmpty()) {
                    baseLocalLyrics - finalKey
                } else {
                    baseLocalLyrics + (finalKey to lyrics)
                }

                val nextFavs = if (finalKey != relativeKey && relativeKey in state.favourites) {
                    (state.favourites - relativeKey) + finalKey
                } else {
                    state.favourites
                }
                val nextPlaylists = if (finalKey != relativeKey) {
                    state.playlists.map { pl ->
                        pl.copy(trackKeys = pl.trackKeys.map { if (it == relativeKey) finalKey else it })
                    }
                } else {
                    state.playlists
                }
                val nextOrder = if (finalKey != relativeKey) {
                    state.customTrackOrder.map { if (it == relativeKey) finalKey else it }
                } else {
                    state.customTrackOrder
                }
                val nextOrderMap = nextOrder.withIndex().associate { (i, k) -> k to i }
                val nextLog = if (finalKey != relativeKey) {
                    state.listeningLog.map { entry ->
                        if (entry.trackKey == relativeKey) entry.copy(trackKey = finalKey) else entry
                    }
                } else {
                    state.listeningLog
                }

                val updatedTracks = state.allTracks.map { t ->
                    if (t.relativeKey == relativeKey) {
                        t.copy(
                            relativeKey = finalKey,
                            filePath = finalFilePath ?: t.filePath,
                            title = title,
                            artist = artist,
                            album = album,
                            genre = genre,
                            customCoverPath = coverPath,
                            lyricsLoaded = true,
                            lyricEntries = lyrics,
                        )
                    } else {
                        t
                    }
                }
                val wasCurrent = state.currentTrackKey == relativeKey
                if (wasCurrent && finalKey != relativeKey) {
                    savedLastTrackKey = finalKey
                }
                state.copy(
                    allTracks = updatedTracks,
                    favourites = nextFavs,
                    playlists = nextPlaylists,
                    customTrackOrder = nextOrder,
                    customOrderIndex = nextOrderMap,
                    listeningLog = nextLog,
                    trackOverrides = nextOverrides,
                    localLyrics = nextLocalLyrics,
                    currentTrackKey = if (wasCurrent) finalKey else state.currentTrackKey,
                    currentLyrics = if (wasCurrent) lyrics else state.currentLyrics,
                )
            }
            persistCurrentState()
        }
    }

    suspend fun loadMergedLyricsForEditor(track: Track): List<LyricEntry> {
        val local = _ui.value.localLyrics[track.relativeKey].orEmpty()
        val embedded = if (track.lyricsLoaded) {
            track.lyricEntries
        } else {
            withContext(Dispatchers.IO) {
                EmbeddedTagReader.readLyrics(getApplication(), track.contentUri, track.format)
            }
        }
        return mergeLyricEntries(embedded, local)
    }

    fun startMp3Download(url: String, displayTitle: String, qualityV0: Boolean = true) {
        val jobId = UUID.randomUUID().toString()
        val initial = AndroidDownloadJob(
            id = jobId,
            queryOrUrl = url,
            title = displayTitle.ifBlank { url },
            status = DownloadStatus.DOWNLOADING,
            progress = 0f,
            detail = "Starting download...",
        )
        _ui.update { it.copy(downloadJobs = listOf(initial) + it.downloadJobs) }

        viewModelScope.launch {
            try {
                val dl = Mp3Downloader.downloadMp3ToLibrary(
                    context = getApplication(),
                    url = url,
                    qualityV0 = qualityV0,
                    onProgress = { pct, detail ->
                        val st = if (detail.contains("Converting", ignoreCase = true) ||
                            detail.contains("Matching", ignoreCase = true)
                        ) {
                            DownloadStatus.CONVERTING
                        } else {
                            DownloadStatus.DOWNLOADING
                        }
                        _ui.update { state ->
                            state.copy(
                                downloadJobs = state.downloadJobs.map { j ->
                                    if (j.id == jobId) {
                                        j.copy(status = st, progress = pct, detail = detail)
                                    } else {
                                        j
                                    }
                                }
                            )
                        }
                    },
                )

                // Save accurate iTunes studio metadata + 600x600 square cover art override immediately
                val savedCoverName = dl.coverBytes?.let { bytes ->
                    withContext(Dispatchers.IO) {
                        val isPng = bytes.size >= 4 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte()
                        store.saveCoverBytes(bytes, if (isPng) "image/png" else "image/jpeg")
                    }
                }
                val enrichedOverride = TrackDetailsOverride(
                    title = dl.title,
                    artist = dl.artist,
                    album = dl.album,
                    genre = dl.genre.ifBlank { null },
                    coverFileName = savedCoverName,
                )

                _ui.update { state ->
                    state.copy(
                        hiddenFolders = state.hiddenFolders - Mp3Downloader.DEFAULT_DOWNLOAD_FOLDER,
                        trackOverrides = state.trackOverrides + (dl.relativeKey to enrichedOverride),
                        downloadJobs = state.downloadJobs.map { j ->
                            if (j.id == jobId) {
                                j.copy(
                                    title = dl.title,
                                    status = DownloadStatus.COMPLETED,
                                    progress = 1f,
                                    detail = "Saved to ${Mp3Downloader.DEFAULT_DOWNLOAD_FOLDER}/\"${dl.displayName}\"",
                                    savedRelativeKey = dl.relativeKey,
                                )
                            } else {
                                j
                            }
                        }
                    )
                }
                persistCurrentState()
                // Trigger MediaStore scan so files saved into Download/ appear immediately
                scanLibrary(triggerSystemScan = true)
            } catch (e: Exception) {
                _ui.update { state ->
                    state.copy(
                        downloadJobs = state.downloadJobs.map { j ->
                            if (j.id == jobId) {
                                j.copy(
                                    status = DownloadStatus.FAILED,
                                    detail = "Failed",
                                    error = e.message ?: "Download failed",
                                )
                            } else {
                                j
                            }
                        }
                    )
                }
            }
        }
    }

    fun clearFinishedDownloads() {
        _ui.update { state ->
            state.copy(
                downloadJobs = state.downloadJobs.filter {
                    it.status == DownloadStatus.QUEUED ||
                        it.status == DownloadStatus.DOWNLOADING ||
                        it.status == DownloadStatus.CONVERTING
                }
            )
        }
    }

    fun moveTrackToFolder(track: Track, targetFolder: String) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                MediaScanner.moveTrackToFolder(getApplication(), track, targetFolder)
            }
            if (ok) {
                scanLibrary(triggerSystemScan = false)
            }
        }
    }

    fun updateYtDlpEngine() {
        viewModelScope.launch {
            _ui.update { it.copy(ytDlpUpdating = true, ytDlpUpdateMessage = null) }
            try {
                val msg = Mp3Downloader.updateEngine(getApplication())
                _ui.update { it.copy(ytDlpUpdating = false, ytDlpUpdateMessage = msg) }
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        ytDlpUpdating = false,
                        ytDlpUpdateMessage = "Update failed: ${e.message ?: "Check connection"}",
                    )
                }
            }
        }
    }

    private var ytDlpAutoUpdated = false

    fun autoUpdateYtDlpEngineSilently() {
        if (ytDlpAutoUpdated) return
        ytDlpAutoUpdated = true
        viewModelScope.launch {
            try {
                Mp3Downloader.updateEngine(getApplication())
            } catch (_: Exception) {
                // Silent background check; ignore offline errors
            }
        }
    }

    override fun onCleared() {
        try {
            val ctrl = controller
            val curKey = _ui.value.currentTrackKey
            if (curKey != null) {
                savedLastTrackKey = curKey
                savedLastPositionMs = (ctrl?.currentPosition ?: _ui.value.positionMs).coerceAtLeast(0L)
            }
            store.saveState(snapshotPersistedState())
        } catch (_: Exception) {
        }
        mediaObserver?.let {
            try {
                getApplication<Application>().contentResolver.unregisterContentObserver(it)
            } catch (_: Exception) {
            }
        }
        mediaObserver = null
        autoRefreshJob?.cancel()
        stopSongPreview()
        stopPcDiscovery()
        controller?.release()
        controller = null
        super.onCleared()
    }
}
