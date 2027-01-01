package com.hamzahxvi.musicplayer.ui

import android.app.Activity
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.hamzahxvi.musicplayer.model.LyricEntry
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hamzahxvi.musicplayer.model.Playlist
import com.hamzahxvi.musicplayer.model.SortMode
import com.hamzahxvi.musicplayer.model.Track
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

private fun formatSongCount(count: Int): String = if (count == 1) "1 song" else "$count songs"

private fun formatPlaylistCount(count: Int): String = if (count == 1) "1 playlist" else "$count playlists"

private enum class MainTab(val label: String) {
    HOME("Home"),
    LIBRARY("Library"),
    YOU("You"),
}

private enum class LibraryDestination {
    ROOT,
    ALL_SONGS,
    FOLDERS,
    DOWNLOADER,
}

private enum class YouDestination {
    ROOT,
    SYNC,
    SETTINGS,
}

private class ChromeScrollState {
    var isCollapsed by mutableStateOf(false)
    private var lastIndex = 0
    private var lastOffset = 0

    fun onScroll(firstVisibleIndex: Int, firstVisibleOffset: Int) {
        if (firstVisibleIndex == 0 && firstVisibleOffset < 24) {
            isCollapsed = false
        } else {
            val scrollingDown = firstVisibleIndex > lastIndex ||
                (firstVisibleIndex == lastIndex && firstVisibleOffset > lastOffset + 18)
            val scrollingUp = firstVisibleIndex < lastIndex ||
                (firstVisibleIndex == lastIndex && firstVisibleOffset < lastOffset - 18)
            if (scrollingDown) isCollapsed = true
            else if (scrollingUp) isCollapsed = false
        }
        lastIndex = firstVisibleIndex
        lastOffset = firstVisibleOffset
    }

    fun onScrollPx(scrollPx: Int) {
        if (scrollPx < 24) {
            isCollapsed = false
        } else if (scrollPx > lastOffset + 18) {
            isCollapsed = true
        } else if (scrollPx < lastOffset - 18) {
            isCollapsed = false
        }
        lastIndex = 0
        lastOffset = scrollPx
    }

    fun reset() {
        isCollapsed = false
        lastIndex = 0
        lastOffset = 0
    }
}

@Composable
fun HamzahxviApp(
    viewModel: PlayerViewModel,
    hasAudioPermission: Boolean,
    onRequestPermission: () -> Unit,
) {
    val context = LocalContext.current
    val ui by viewModel.ui.collectAsState()
    var activeTab by remember { mutableStateOf(MainTab.HOME) }
    var libraryDest by remember { mutableStateOf(LibraryDestination.ROOT) }
    var youDest by remember { mutableStateOf(YouDestination.ROOT) }
    var showSearchOverlay by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    var showFavouritesDetail by remember { mutableStateOf(false) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var nowPlayingInitialTab by remember { mutableStateOf(NowPlayingTab.DETAILS) }
    var editingTrack by remember { mutableStateOf<Track?>(null) }
    var editingTrackLyrics by remember { mutableStateOf<List<LyricEntry>>(emptyList()) }
    var actionTrack by remember { mutableStateOf<Track?>(null) }
    var actionTrackRemoveCallback by remember { mutableStateOf<(() -> Unit)?>(null) }
    var confirmDeleteTrack by remember { mutableStateOf<Track?>(null) }
    var reorderSongsMode by remember { mutableStateOf(false) }
    var reorderFoldersMode by remember { mutableStateOf(false) }
    var reorderPlaylistsMode by remember { mutableStateOf(false) }
    var pendingDownloaderQuery by remember { mutableStateOf<String?>(null) }
    val chromeScroll = remember { ChromeScrollState() }

    LaunchedEffect(
        activeTab,
        libraryDest,
        youDest,
        selectedFolder,
        selectedPlaylistId,
        showFavouritesDetail,
        showSearchOverlay,
    ) {
        chromeScroll.reset()
    }

    val deleteSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        viewModel.onSystemDeleteResult(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(ui.pendingDeleteIntentSender) {
        val sender = ui.pendingDeleteIntentSender ?: return@LaunchedEffect
        deleteSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }

    LaunchedEffect(ui.deleteFeedback) {
        val msg = ui.deleteFeedback ?: return@LaunchedEffect
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        viewModel.clearDeleteFeedback()
    }

    LaunchedEffect(editingTrack?.relativeKey) {
        val t = editingTrack
        editingTrackLyrics = if (t != null) {
            viewModel.loadMergedLyricsForEditor(t)
        } else {
            emptyList()
        }
    }

    val currentTrack = remember(ui.allTracks, ui.currentTrackKey) {
        ui.allTracks.find { it.relativeKey == ui.currentTrackKey }
    }

    // Proper Android Back button navigation across the entire app (never unexpectedly exits to launcher!)
    val canNavigateBack = showSearchOverlay ||
        showCreatePlaylistDialog ||
        confirmDeleteTrack != null ||
        actionTrack != null ||
        editingTrack != null ||
        showNowPlaying ||
        selectedFolder != null ||
        selectedPlaylistId != null ||
        showFavouritesDetail ||
        reorderSongsMode ||
        reorderFoldersMode ||
        reorderPlaylistsMode ||
        ui.searchQuery.isNotEmpty() ||
        libraryDest != LibraryDestination.ROOT ||
        youDest != YouDestination.ROOT ||
        activeTab != MainTab.HOME

    BackHandler(enabled = canNavigateBack) {
        when {
            showSearchOverlay -> showSearchOverlay = false
            showCreatePlaylistDialog -> showCreatePlaylistDialog = false
            confirmDeleteTrack != null -> confirmDeleteTrack = null
            actionTrack != null -> {
                actionTrack = null
                actionTrackRemoveCallback = null
            }
            editingTrack != null -> editingTrack = null
            showNowPlaying -> showNowPlaying = false
            reorderSongsMode -> reorderSongsMode = false
            reorderFoldersMode -> reorderFoldersMode = false
            reorderPlaylistsMode -> reorderPlaylistsMode = false
            selectedFolder != null -> selectedFolder = null
            selectedPlaylistId != null -> selectedPlaylistId = null
            showFavouritesDetail -> showFavouritesDetail = false
            ui.searchQuery.isNotEmpty() -> viewModel.setSearchQuery("")
            libraryDest != LibraryDestination.ROOT -> libraryDest = LibraryDestination.ROOT
            youDest != YouDestination.ROOT -> youDest = YouDestination.ROOT
            activeTab != MainTab.HOME -> activeTab = MainTab.HOME
        }
    }

    if (showNowPlaying && currentTrack != null) {
        val trackByKey = remember(ui.allTracks) { ui.allTracks.associateBy { it.relativeKey } }
        val activeQueueTracks = remember(ui.activeQueueKeys, ui.allTracks, trackByKey) {
            val resolved = ui.activeQueueKeys.mapNotNull { trackByKey[it] }
            if (resolved.isNotEmpty()) resolved else ui.allTracks
        }
        val currentIdx = remember(activeQueueTracks, currentTrack.relativeKey) {
            activeQueueTracks.indexOfFirst { it.relativeKey == currentTrack.relativeKey }
        }
        val upNext = remember(activeQueueTracks, currentIdx) {
            if (currentIdx >= 0 && activeQueueTracks.size > 1) {
                activeQueueTracks.drop(currentIdx + 1)
            } else {
                emptyList()
            }
        }
        NowPlayingScreen(
            track = currentTrack,
            isPlaying = ui.isPlaying,
            isFavourite = currentTrack.relativeKey in ui.favourites,
            positionMs = ui.positionMs,
            durationMs = ui.durationMs,
            shuffleEnabled = ui.shuffleEnabled,
            repeatMode = ui.repeatMode,
            lyrics = ui.currentLyrics,
            lyricsSearching = ui.lyricsSearching,
            lyricsSearchResults = ui.lyricsSearchResults,
            lyricsSearchError = ui.lyricsSearchError,
            onSearchOnlineLyrics = { viewModel.searchOnlineLyrics(currentTrack) },
            onSaveOnlineLyrics = { lang, content ->
                viewModel.saveOnlineLyricsForTrack(currentTrack.relativeKey, lang, content)
            },
            onEditDetails = { editingTrack = currentTrack },
            onClose = {
                showNowPlaying = false
                nowPlayingInitialTab = NowPlayingTab.DETAILS
            },
            onTogglePlayPause = viewModel::togglePlayPause,
            onPrevious = viewModel::previousTrack,
            onNext = viewModel::nextTrack,
            onSeek = viewModel::seekTo,
            onToggleShuffle = viewModel::toggleShuffle,
            onCycleRepeat = viewModel::cycleRepeatMode,
            onToggleFavourite = { viewModel.toggleFavourite(currentTrack.relativeKey) },
            initialTab = nowPlayingInitialTab,
            queueSourceLabel = ui.queueSourceLabel,
            trackNumber = if (currentIdx >= 0) currentIdx + 1 else 1,
            nextTrack = upNext.firstOrNull(),
            upNextTracks = upNext,
            onPlayQueueTrack = { t -> viewModel.playTrack(t, activeQueueTracks, ui.queueSourceLabel) },
        )
        editingTrack?.let { editT ->
            EditTrackDetailsDialog(
                track = editT,
                initialLyrics = editingTrackLyrics,
                onDismiss = { editingTrack = null },
                onDeleteTrack = {
                    viewModel.deleteTrack(editT)
                    editingTrack = null
                    if (editT.relativeKey == currentTrack.relativeKey) {
                        showNowPlaying = false
                    }
                },
                onSave = { title, artist, album, genre, coverUri, removeCover, lyrics ->
                    viewModel.saveTrackDetails(
                        relativeKey = editT.relativeKey,
                        title = title,
                        artist = artist,
                        album = album,
                        genre = genre,
                        newCoverUri = coverUri,
                        removeCover = removeCover,
                        lyrics = lyrics,
                    )
                    editingTrack = null
                },
            )
        }
        return
    }

    val hazeState = remember { HazeState() }
    val shuffleAllAction = {
        if (ui.allTracks.isNotEmpty()) {
            val shuffled = ui.allTracks.shuffled()
            viewModel.playTrack(shuffled.first(), shuffled, "All Songs")
        }
    }
    val installUpdateAction = {
        viewModel.downloadAndInstallUpdate { installIntent ->
            try {
                context.startActivity(installIntent)
            } catch (_: Exception) {
                Toast.makeText(
                    context,
                    "Allow installing unknown apps in Settings to finish updating.",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Everything inside this Box is the live Haze blur source for the floating Mini Player & Bottom Dock
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState),
        ) {
            AppBackdropLayer(currentTrack = currentTrack)
            DigitalEqualizerBackdrop(
                isPlaying = ui.isPlaying,
                seedKey = ui.currentTrackKey ?: "",
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds(),
            ) {
                if (showSearchOverlay) {
                    DedicatedSearchScreen(
                        ui = ui,
                        onPlayTrack = { t, q -> viewModel.playTrack(t, q, "Search") },
                        onToggleFavourite = viewModel::toggleFavourite,
                        onLongClickTrack = { t ->
                            actionTrack = t
                            actionTrackRemoveCallback = null
                        },
                        onOpenPlaylist = { pid ->
                            showSearchOverlay = false
                            activeTab = MainTab.LIBRARY
                            libraryDest = LibraryDestination.ROOT
                            selectedPlaylistId = pid
                            showFavouritesDetail = false
                        },
                        onSearchInDownloader = { q ->
                            showSearchOverlay = false
                            pendingDownloaderQuery = q
                            activeTab = MainTab.LIBRARY
                            libraryDest = LibraryDestination.DOWNLOADER
                            selectedPlaylistId = null
                            showFavouritesDetail = false
                        },
                        onCancel = { showSearchOverlay = false },
                        coverFileProvider = viewModel::getCoverFile,
                    )
                } else if (!hasAudioPermission &&
                    activeTab != MainTab.YOU &&
                    !(activeTab == MainTab.LIBRARY && libraryDest == LibraryDestination.DOWNLOADER)
                ) {
                    PermissionPrompt(onRequestPermission = onRequestPermission)
                } else {
                    AnimatedContent(
                        targetState = activeTab,
                        transitionSpec = {
                            (fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.985f)) togetherWith
                                fadeOut(tween(140))
                        },
                        label = "mainTabTransition",
                    ) { currentTab ->
                        when (currentTab) {
                            MainTab.HOME -> {
                                MusicHomePane(
                                    tracks = ui.allTracks,
                                    listeningLog = ui.listeningLog,
                                    playlists = ui.playlists,
                                    favourites = ui.favourites,
                                    currentTrackKey = ui.currentTrackKey,
                                    onPlayTrack = { track, queue, source ->
                                        viewModel.playTrack(track, queue, source)
                                    },
                                    onShuffleAll = shuffleAllAction,
                                    onOpenPlaylist = { pid ->
                                        activeTab = MainTab.LIBRARY
                                        libraryDest = LibraryDestination.ROOT
                                        selectedPlaylistId = pid
                                        showFavouritesDetail = false
                                    },
                                    onOpenFavourites = {
                                        activeTab = MainTab.LIBRARY
                                        libraryDest = LibraryDestination.ROOT
                                        selectedPlaylistId = null
                                        showFavouritesDetail = true
                                    },
                                    onOpenDownloader = {
                                        activeTab = MainTab.LIBRARY
                                        libraryDest = LibraryDestination.DOWNLOADER
                                    },
                                    onScroll = chromeScroll::onScroll,
                                    coverFileProvider = viewModel::getCoverFile,
                                    hazeState = hazeState,
                                )
                            }

                            MainTab.LIBRARY -> {
                                if (selectedPlaylistId != null || showFavouritesDetail) {
                                    PlaylistsScreen(
                                        viewModel = viewModel,
                                        ui = ui,
                                        selectedPlaylistId = selectedPlaylistId,
                                        onSelectPlaylist = {
                                            selectedPlaylistId = it
                                            if (it != null) showFavouritesDetail = false
                                        },
                                        showFavouritesDetail = showFavouritesDetail,
                                        onSelectFavourites = {
                                            showFavouritesDetail = it
                                            if (it) selectedPlaylistId = null
                                        },
                                        reorderPlaylistsMode = reorderPlaylistsMode,
                                        onToggleReorderPlaylists = { reorderPlaylistsMode = !reorderPlaylistsMode },
                                        reorderSongsMode = reorderSongsMode,
                                        onToggleReorderSongs = { reorderSongsMode = !reorderSongsMode },
                                        onLongClickTrack = { t, removeCb ->
                                            actionTrack = t
                                            actionTrackRemoveCallback = removeCb
                                        },
                                    )
                                } else {
                                    when (libraryDest) {
                                        LibraryDestination.ROOT -> {
                                            ConsolidatedLibraryRootPane(
                                                ui = ui,
                                                onOpenAllSongs = { libraryDest = LibraryDestination.ALL_SONGS },
                                                onPlayAllSongs = {
                                                    val sorted = viewModel.sortedTracks(ui.allTracks)
                                                    if (sorted.isNotEmpty()) {
                                                        viewModel.playTrack(sorted.first(), sorted, "All Songs")
                                                    }
                                                },
                                                onShuffleAllSongs = shuffleAllAction,
                                                onOpenFolders = { libraryDest = LibraryDestination.FOLDERS },
                                                onOpenDownloader = { libraryDest = LibraryDestination.DOWNLOADER },
                                                onOpenFavourites = { showFavouritesDetail = true },
                                                onOpenPlaylist = { pid -> selectedPlaylistId = pid },
                                                onCreatePlaylist = { showCreatePlaylistDialog = true },
                                                onScroll = chromeScroll::onScroll,
                                                coverFileProvider = viewModel::getCoverFile,
                                                hazeState = hazeState,
                                            )
                                        }

                                        LibraryDestination.ALL_SONGS -> {
                                            val listenCounts = remember(ui.allTracks, ui.listeningLog) {
                                                viewModel.listenCountsMap()
                                            }
                                            val tracks = remember(ui.tracks, ui.searchQuery, ui.sortMode, ui.customOrderIndex, ui.listeningLog) {
                                                viewModel.sortedTracks(ui.tracks)
                                            }
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .statusBarsPadding(),
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(36.dp)
                                                                .pressScale()
                                                                .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
                                                                .clickable {
                                                                    viewModel.setSearchQuery("")
                                                                    reorderSongsMode = false
                                                                    libraryDest = LibraryDestination.ROOT
                                                                },
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                                contentDescription = "Back to Library",
                                                                tint = Color.White,
                                                                modifier = Modifier.size(18.dp),
                                                            )
                                                        }
                                                        Text(
                                                            text = "All Songs",
                                                            color = Color.White,
                                                            fontSize = 26.sp,
                                                            fontFamily = EditorialSerif,
                                                            fontWeight = FontWeight.Bold,
                                                            letterSpacing = (-0.5).sp,
                                                        )
                                                    }
                                                    SearchAndSortBar(
                                                        query = ui.searchQuery,
                                                        onQueryChange = viewModel::setSearchQuery,
                                                        sortMode = ui.sortMode,
                                                        onSelectSort = { mode ->
                                                            viewModel.setSortMode(mode)
                                                            if (mode != SortMode.CUSTOM) reorderSongsMode = false
                                                        },
                                                        reorderMode = reorderSongsMode,
                                                        onToggleReorderMode = {
                                                            reorderSongsMode = !reorderSongsMode
                                                            if (reorderSongsMode) {
                                                                viewModel.setSortMode(SortMode.CUSTOM)
                                                            }
                                                        },
                                                    )
                                                }
                                                TrackListPane(
                                                    tracks = tracks,
                                                    currentTrackKey = ui.currentTrackKey,
                                                    favourites = ui.favourites,
                                                    listenCounts = listenCounts,
                                                    showListenCount = ui.sortMode == SortMode.LISTEN_COUNT,
                                                    reorderMode = reorderSongsMode && ui.searchQuery.isBlank(),
                                                    emptyMessage = if (ui.isScanning) {
                                                        "Scanning music files..."
                                                    } else {
                                                        "No music files found.\nUse the Downloader or Sync with your Windows PC!"
                                                    },
                                                    searchQuery = ui.searchQuery,
                                                    onSearchInDownloader = { q ->
                                                        pendingDownloaderQuery = q
                                                        viewModel.setSearchQuery("")
                                                        libraryDest = LibraryDestination.DOWNLOADER
                                                    },
                                                    onPlay = { t -> viewModel.playTrack(t, tracks, "All Songs") },
                                                    onToggleFavourite = viewModel::toggleFavourite,
                                                    onLongClickTrack = { t ->
                                                        actionTrack = t
                                                        actionTrackRemoveCallback = null
                                                    },
                                                    onMoveUp = { t -> viewModel.moveTrackCustomOrder(t.relativeKey, -1, tracks) },
                                                    onMoveDown = { t -> viewModel.moveTrackCustomOrder(t.relativeKey, +1, tracks) },
                                                    onScroll = chromeScroll::onScroll,
                                                )
                                            }
                                        }

                                        LibraryDestination.FOLDERS -> {
                                            Column(modifier = Modifier.fillMaxSize()) {
                                                if (selectedFolder == null) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .statusBarsPadding()
                                                            .clickable {
                                                                reorderFoldersMode = false
                                                                libraryDest = LibraryDestination.ROOT
                                                            }
                                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(34.dp)
                                                                .pressScale()
                                                                .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder),
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                                contentDescription = "Back to Library",
                                                                tint = Color.White,
                                                                modifier = Modifier.size(18.dp),
                                                            )
                                                        }
                                                        Text(
                                                            text = "Library",
                                                            color = Color.White.copy(alpha = 0.78f),
                                                            fontSize = 13.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                        )
                                                    }
                                                }
                                                FoldersScreen(
                                                    viewModel = viewModel,
                                                    ui = ui,
                                                    selectedFolder = selectedFolder,
                                                    onSelectFolder = { selectedFolder = it },
                                                    reorderFoldersMode = reorderFoldersMode,
                                                    onToggleReorderFolders = { reorderFoldersMode = !reorderFoldersMode },
                                                    reorderSongsMode = reorderSongsMode,
                                                    onToggleReorderSongs = {
                                                        reorderSongsMode = !reorderSongsMode
                                                        if (reorderSongsMode) viewModel.setSortMode(SortMode.CUSTOM)
                                                    },
                                                    onLongClickTrack = { t ->
                                                        actionTrack = t
                                                        actionTrackRemoveCallback = null
                                                    },
                                                )
                                            }
                                        }

                                        LibraryDestination.DOWNLOADER -> {
                                            Column(modifier = Modifier.fillMaxSize()) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .statusBarsPadding()
                                                        .clickable { libraryDest = LibraryDestination.ROOT }
                                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .pressScale()
                                                            .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                            contentDescription = "Back to Library",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                    Text(
                                                        text = "Library",
                                                        color = Color.White.copy(alpha = 0.78f),
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                }
                                                DownloaderScreen(
                                                    viewModel = viewModel,
                                                    ui = ui,
                                                    onPlayTrack = { track, queue -> viewModel.playTrack(track, queue, "Downloader") },
                                                    initialSearchQuery = pendingDownloaderQuery,
                                                    onInitialSearchConsumed = { pendingDownloaderQuery = null },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            MainTab.YOU -> {
                                when (youDest) {
                                    YouDestination.ROOT -> {
                                        YouTabPane(
                                            tracks = ui.allTracks,
                                            listeningLog = ui.listeningLog,
                                            currentTrackKey = ui.currentTrackKey,
                                            availableUpdate = ui.availableUpdate,
                                            updateDownloadProgress = ui.updateDownloadProgress,
                                            onPlayTrack = { track, queue -> viewModel.playTrack(track, queue, "Listening Recap") },
                                            onOpenSync = { youDest = YouDestination.SYNC },
                                            onOpenSettings = { youDest = YouDestination.SETTINGS },
                                            onInstallUpdate = installUpdateAction,
                                            onDismissUpdate = viewModel::dismissUpdateBanner,
                                            onScrollPx = chromeScroll::onScrollPx,
                                            hazeState = hazeState,
                                        )
                                    }

                                    YouDestination.SYNC -> {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .statusBarsPadding(),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { youDest = YouDestination.ROOT }
                                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .pressScale()
                                                        .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                        contentDescription = "Back to You",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                                Text(
                                                    text = "Back to You",
                                                    color = Color.White,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                            SyncScreen(viewModel = viewModel, ui = ui)
                                        }
                                    }

                                    YouDestination.SETTINGS -> {
                                        SettingsPane(
                                            currentThemeId = ui.themeId,
                                            showDockLabels = ui.showDockLabels,
                                            availableUpdate = ui.availableUpdate,
                                            updateDownloadProgress = ui.updateDownloadProgress,
                                            checkingUpdate = ui.checkingUpdate,
                                            updateStatusMessage = ui.updateStatusMessage,
                                            onSelectTheme = viewModel::setThemeId,
                                            onOpenSync = { youDest = YouDestination.SYNC },
                                            onToggleDockLabels = viewModel::setShowDockLabels,
                                            onCheckUpdates = { viewModel.checkForUpdates(manual = true) },
                                            onInstallUpdate = installUpdateAction,
                                            onDismissUpdate = viewModel::dismissUpdateBanner,
                                            onBack = { youDest = YouDestination.ROOT },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Scroll-Collapsing Floating Bottom Chrome (hidden cleanly while Search is open)
        val dockItems = remember {
            listOf(
                MainTab.HOME to Icons.Default.Home,
                MainTab.LIBRARY to Icons.Default.LibraryMusic,
                MainTab.YOU to Icons.Default.Person,
            )
        }
        val activeTabIcon = dockItems.firstOrNull { it.first == activeTab }?.second ?: Icons.Default.Home
        val isChromeCollapsed = chromeScroll.isCollapsed && currentTrack != null

        AnimatedVisibility(
            visible = !showSearchOverlay,
            enter = slideInVertically(
                animationSpec = liquidSpring(response = 0.36f),
                initialOffsetY = { it / 2 },
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                animationSpec = liquidSpring(response = 0.36f),
                targetOffsetY = { it / 2 },
            ) + fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 10.dp),
        ) {
            AnimatedContent(
                targetState = isChromeCollapsed,
                transitionSpec = {
                    (fadeIn(tween(200)) + slideInVertically(
                        animationSpec = liquidSpring(response = 0.36f),
                        initialOffsetY = { if (targetState) it / 4 else -it / 4 },
                    )) togetherWith (fadeOut(tween(150)) + slideOutVertically(
                        animationSpec = liquidSpring(response = 0.36f),
                        targetOffsetY = { if (targetState) -it / 4 else it / 4 },
                    ))
                },
                label = "collapsingBottomChrome",
            ) { collapsed ->
                if (collapsed && currentTrack != null) {
                    // Collapsed single-row chrome: compact active-tab circle + inline Mini Player
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .pressScale(0.92f)
                                .frostedCapsule(
                                    fillColor = GlassColors.SurfaceFill,
                                    hazeState = hazeState,
                                    hazeStyle = GlassColors.DockHazeStyle,
                                )
                                .clickable { chromeScroll.isCollapsed = false },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = activeTabIcon,
                                contentDescription = activeTab.label,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                            if (activeTab == MainTab.YOU && ui.availableUpdate != null) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(12.dp)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(GlassColors.HeartPink),
                                )
                            }
                        }

                        MiniPlayerBar(
                            track = currentTrack,
                            isPlaying = ui.isPlaying,
                            isFavourite = currentTrack.relativeKey in ui.favourites,
                            positionMs = ui.positionMs,
                            durationMs = ui.durationMs,
                            onClick = {
                                nowPlayingInitialTab = NowPlayingTab.DETAILS
                                showNowPlaying = true
                            },
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onNext = viewModel::nextTrack,
                            onPrevious = viewModel::previousTrack,
                            onSeek = viewModel::seekTo,
                            hazeState = hazeState,
                            horizontalPadding = 0.dp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    // Expanded stacked chrome: Mini Player above 3-Tab Glass Pill + Detached 56.dp Search Circle
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AnimatedVisibility(
                            visible = currentTrack != null,
                            enter = slideInVertically(
                                animationSpec = liquidSpring(response = 0.36f),
                                initialOffsetY = { it / 2 },
                            ) + fadeIn(tween(MotionTokens.QUICK_FADE_MS)),
                            exit = slideOutVertically(
                                animationSpec = liquidSpring(response = 0.36f),
                                targetOffsetY = { it / 2 },
                            ) + fadeOut(tween(MotionTokens.QUICK_FADE_MS)),
                        ) {
                            if (currentTrack != null) {
                                MiniPlayerBar(
                                    track = currentTrack,
                                    isPlaying = ui.isPlaying,
                                    isFavourite = currentTrack.relativeKey in ui.favourites,
                                    positionMs = ui.positionMs,
                                    durationMs = ui.durationMs,
                                    onClick = {
                                        nowPlayingInitialTab = NowPlayingTab.DETAILS
                                        showNowPlaying = true
                                    },
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onNext = viewModel::nextTrack,
                                    onPrevious = viewModel::previousTrack,
                                    onSeek = viewModel::seekTo,
                                    hazeState = hazeState,
                                )
                            }
                        }

                        val selectedTabIndex = dockItems.indexOfFirst { it.first == activeTab }.coerceAtLeast(0)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            // 3-Tab Frosted Glass Capsule with Coupled travelingLensPill
                            BoxWithConstraints(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(56.dp)
                                    .frostedCapsule(
                                        fillColor = GlassColors.SurfaceFill,
                                        hazeState = hazeState,
                                        hazeStyle = GlassColors.DockHazeStyle,
                                    )
                                    .padding(4.dp),
                            ) {
                                val itemWidth = maxWidth / dockItems.size
                                val (pillStart, pillEnd) = rememberCoupledTabPillBounds(selectedTabIndex, dockItems.size)
                                val pillOffset = itemWidth * pillStart
                                val pillWidth = itemWidth * (pillEnd - pillStart).coerceAtLeast(1f)
                                val stretchDelta = (pillEnd - pillStart - 1f).coerceAtLeast(0f)

                                Box(
                                    modifier = Modifier
                                        .offset(x = pillOffset)
                                        .width(pillWidth)
                                        .fillMaxHeight()
                                        .travelingLensPill(stretchDelta),
                                )

                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    for ((tab, icon) in dockItems) {
                                        val selected = activeTab == tab
                                        val tintColor by animateColorAsState(
                                            targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.56f),
                                            animationSpec = tween(180),
                                            label = "dockTint",
                                        )
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .clip(CircleShape)
                                                .clickable {
                                                    if (activeTab == tab) {
                                                        // Tapping active tab pops back to its root
                                                        libraryDest = LibraryDestination.ROOT
                                                        youDest = YouDestination.ROOT
                                                        selectedFolder = null
                                                        selectedPlaylistId = null
                                                        showFavouritesDetail = false
                                                    } else {
                                                        activeTab = tab
                                                        libraryDest = LibraryDestination.ROOT
                                                        youDest = YouDestination.ROOT
                                                        selectedFolder = null
                                                        selectedPlaylistId = null
                                                        showFavouritesDetail = false
                                                    }
                                                    reorderSongsMode = false
                                                    reorderFoldersMode = false
                                                    reorderPlaylistsMode = false
                                                },
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                        ) {
                                            Box {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = tab.label,
                                                    tint = tintColor,
                                                    modifier = Modifier.size(if (ui.showDockLabels) 19.dp else 22.dp),
                                                )
                                                if (tab == MainTab.YOU && ui.availableUpdate != null) {
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .size(7.dp)
                                                            .clip(CircleShape)
                                                            .background(GlassColors.HeartPink),
                                                    )
                                                }
                                            }
                                            AnimatedVisibility(
                                                visible = ui.showDockLabels,
                                                enter = fadeIn(tween(180)) + expandVertically(),
                                                exit = fadeOut(tween(140)) + shrinkVertically(),
                                            ) {
                                                Text(
                                                    text = tab.label,
                                                    color = tintColor,
                                                    fontSize = 10.sp,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Detached 56.dp Circular Glass Search Button
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .pressScale(0.92f)
                                    .frostedCapsule(
                                        fillColor = GlassColors.SurfaceFill,
                                        hazeState = hazeState,
                                        hazeStyle = GlassColors.DockHazeStyle,
                                    )
                                    .clickable { showSearchOverlay = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = Color.White.copy(alpha = 0.90f),
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        PlaylistEditorDialog(
            title = "New Playlist",
            initialName = "",
            initialDescription = "",
            initialCoverFile = null,
            onDismiss = { showCreatePlaylistDialog = false },
            onSave = { name, desc, coverUri, _ ->
                viewModel.createPlaylist(name, desc, coverUri)
                showCreatePlaylistDialog = false
            },
        )
    }

    editingTrack?.let { editT ->
        EditTrackDetailsDialog(
            track = editT,
            initialLyrics = editingTrackLyrics,
            onDismiss = { editingTrack = null },
            onDeleteTrack = {
                viewModel.deleteTrack(editT)
                editingTrack = null
            },
            onSave = { title, artist, album, genre, coverUri, removeCover, lyrics ->
                viewModel.saveTrackDetails(
                    relativeKey = editT.relativeKey,
                    title = title,
                    artist = artist,
                    album = album,
                    genre = genre,
                    newCoverUri = coverUri,
                    removeCover = removeCover,
                    lyrics = lyrics,
                )
                editingTrack = null
            },
        )
    }

    actionTrack?.let { selected ->
        val removeCb = actionTrackRemoveCallback
        val isFav = selected.relativeKey in ui.favourites
        var showPlaylistPicker by remember(selected.relativeKey) { mutableStateOf(false) }
        var playlistSearch by remember(selected.relativeKey) { mutableStateOf("") }
        var creatingPlaylistInline by remember(selected.relativeKey) { mutableStateOf(false) }
        var newPlaylistName by remember(selected.relativeKey) { mutableStateOf("") }

        val filteredPlaylists = remember(ui.playlists, playlistSearch) {
            val q = playlistSearch.trim().lowercase()
            if (q.isEmpty()) ui.playlists
            else ui.playlists.filter { it.name.lowercase().contains(q) }
        }

        AlertDialog(
            onDismissRequest = {
                actionTrack = null
                actionTrackRemoveCallback = null
            },
            containerColor = GlassColors.ModalFill,
            shape = RoundedCornerShape(28.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AlbumArtBox(
                        contentUri = selected.contentUri,
                        customCoverPath = selected.customCoverPath,
                        size = 44.dp,
                        cornerRadius = 11.dp,
                        maxDecodePx = 128,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selected.title,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = selected.artist,
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Play
                    SongSheetRow(
                        icon = Icons.Default.PlayArrow,
                        label = "Play",
                        onClick = {
                            viewModel.playTrack(selected, ui.tracks, "All Songs")
                            actionTrack = null
                            actionTrackRemoveCallback = null
                        },
                    )
                    // Play next
                    SongSheetRow(
                        icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                        label = "Play next",
                        onClick = {
                            viewModel.playNext(selected)
                            Toast.makeText(context, "Playing next: ${selected.title}", Toast.LENGTH_SHORT).show()
                            actionTrack = null
                            actionTrackRemoveCallback = null
                        },
                    )

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    // Add to playlist (expandable with search + create)
                    SongSheetRow(
                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                        label = "Add to playlist",
                        onClick = { showPlaylistPicker = !showPlaylistPicker },
                    )

                    if (showPlaylistPicker) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .frostedGlass(cornerRadius = 16.dp, fillColor = Color.White.copy(alpha = 0.04f))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OutlinedTextField(
                                value = playlistSearch,
                                onValueChange = { playlistSearch = it },
                                placeholder = {
                                    Text("Search playlists", color = Color.White.copy(alpha = 0.42f), fontSize = 12.sp)
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.50f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color.White.copy(alpha = 0.30f),
                                    unfocusedBorderColor = GlassColors.SubtleBorder,
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedContainerColor = GlassColors.FieldFill,
                                    unfocusedContainerColor = GlassColors.FieldFill,
                                ),
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            if (creatingPlaylistInline) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    OutlinedTextField(
                                        value = newPlaylistName,
                                        onValueChange = { newPlaylistName = it },
                                        placeholder = { Text("Playlist name", color = Color.White.copy(alpha = 0.42f), fontSize = 12.sp) },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = Color.White.copy(alpha = 0.30f),
                                            unfocusedBorderColor = GlassColors.SubtleBorder,
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedContainerColor = GlassColors.FieldFill,
                                            unfocusedContainerColor = GlassColors.FieldFill,
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .frostedPill(active = true)
                                            .clickable {
                                                val clean = newPlaylistName.trim()
                                                if (clean.isNotEmpty()) {
                                                    viewModel.createPlaylist(clean)
                                                    Toast.makeText(context, "Created playlist $clean", Toast.LENGTH_SHORT).show()
                                                    newPlaylistName = ""
                                                    creatingPlaylistInline = false
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                    ) {
                                        Text("Add", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { creatingPlaylistInline = true }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Text("Create playlist", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            if (filteredPlaylists.isEmpty()) {
                                Text(
                                    text = if (ui.playlists.isEmpty()) "No playlists yet" else "No matching playlists",
                                    color = Color.White.copy(alpha = 0.45f),
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            } else {
                                filteredPlaylists.forEach { pl ->
                                    val alreadyIn = selected.relativeKey in pl.trackKeys
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                if (!alreadyIn) {
                                                    viewModel.addTracksToPlaylist(pl.id, listOf(selected.relativeKey))
                                                    Toast.makeText(context, "Added to ${pl.name}", Toast.LENGTH_SHORT).show()
                                                }
                                                actionTrack = null
                                                actionTrackRemoveCallback = null
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = pl.name,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (alreadyIn) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Add to / Remove from Favourite
                    SongSheetRow(
                        icon = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        label = if (isFav) "Remove from Favourite" else "Add to Favourite",
                        iconTint = if (isFav) GlassColors.HeartPink else Color.White.copy(alpha = 0.82f),
                        onClick = {
                            viewModel.toggleFavourite(selected.relativeKey)
                            actionTrack = null
                            actionTrackRemoveCallback = null
                        },
                    )

                    // Add to queue
                    SongSheetRow(
                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                        label = "Add to queue",
                        onClick = {
                            viewModel.addToQueue(selected)
                            Toast.makeText(context, "Added to queue: ${selected.title}", Toast.LENGTH_SHORT).show()
                            actionTrack = null
                            actionTrackRemoveCallback = null
                        },
                    )

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    // Edit metadata
                    SongSheetRow(
                        icon = Icons.Default.Edit,
                        label = "Edit metadata",
                        onClick = {
                            editingTrack = selected
                            actionTrack = null
                            actionTrackRemoveCallback = null
                        },
                    )

                    // View lyrics
                    SongSheetRow(
                        icon = Icons.Default.Lyrics,
                        label = "View lyrics",
                        onClick = {
                            if (ui.currentTrackKey != selected.relativeKey) {
                                viewModel.playTrack(selected, ui.tracks, "All Songs")
                            }
                            nowPlayingInitialTab = NowPlayingTab.LYRICS
                            showNowPlaying = true
                            actionTrack = null
                            actionTrackRemoveCallback = null
                        },
                    )

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    if (removeCb != null) {
                        SongSheetRow(
                            icon = Icons.Default.Delete,
                            label = "Remove from playlist",
                            iconTint = GlassColors.DestructiveRed,
                            textColor = GlassColors.DestructiveRed,
                            onClick = {
                                removeCb()
                                actionTrack = null
                                actionTrackRemoveCallback = null
                            },
                        )
                    } else {
                        SongSheetRow(
                            icon = Icons.Default.Delete,
                            label = "Remove from library",
                            iconTint = GlassColors.DestructiveRed,
                            textColor = GlassColors.DestructiveRed,
                            onClick = {
                                confirmDeleteTrack = selected
                                actionTrack = null
                                actionTrackRemoveCallback = null
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        actionTrack = null
                        actionTrackRemoveCallback = null
                    },
                ) {
                    Text("Close", color = Color.White.copy(alpha = 0.72f))
                }
            },
        )
    }

    confirmDeleteTrack?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDeleteTrack = null },
            containerColor = AppColors.Slate900,
            title = {
                Text(
                    text = "Delete Song?",
                    color = AppColors.Slate100,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "Permanently delete \"${target.title}\" from your device?",
                    color = AppColors.Slate300,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteTrack(target)
                        confirmDeleteTrack = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.Rose400,
                        contentColor = Color(0xFF0A0C10),
                    ),
                ) {
                    Text("Delete", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteTrack = null }) {
                    Text("Cancel", color = AppColors.Slate400)
                }
            },
        )
    }
}

@Composable
private fun PermissionPrompt(onRequestPermission: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Allow Music Access",
            color = AppColors.Slate100,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "This app needs permission to read audio files stored on your phone so you can play everything offline.",
            color = AppColors.Slate400,
            fontSize = 13.sp,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onRequestPermission,
            colors = ButtonDefaults.buttonColors(
                containerColor = AppColors.Teal500,
                contentColor = AppColors.Slate950,
            ),
        ) {
            Text("Grant Permission", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SongSheetRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    iconTint: Color = Color.White.copy(alpha = 0.82f),
    textColor: Color = Color.White,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(19.dp),
        )
        Text(
            text = label,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SearchAndSortBar(
    query: String,
    onQueryChange: (String) -> Unit,
    sortMode: SortMode,
    onSelectSort: (SortMode) -> Unit,
    reorderMode: Boolean,
    onToggleReorderMode: () -> Unit,
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Borderless 44.dp pill search well
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(CircleShape)
                .background(GlassColors.FieldFill)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.52f),
                modifier = Modifier.size(18.dp),
            )
            androidx.compose.foundation.text.BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontFamily = ManropeFont,
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Search songs, artists, albums...",
                                color = Color.White.copy(alpha = 0.42f),
                                fontSize = 13.5.sp,
                            )
                        }
                        inner()
                    }
                },
                modifier = Modifier.weight(1f),
            )
            if (query.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Clear",
                    tint = Color.White.copy(alpha = 0.60f),
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onQueryChange("") },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Compact 34.dp Frosted Sort Pill
            Box {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .pressScale()
                        .frostedPill(active = false)
                        .clickable { sortMenuExpanded = true }
                        .padding(start = 13.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = sortMode.label,
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = "Choose sort order",
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(17.dp),
                    )
                }

                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                    containerColor = GlassColors.ModalFill,
                    shape = RoundedCornerShape(18.dp),
                ) {
                    for (mode in SortMode.entries) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = mode.label,
                                    color = if (sortMode == mode) Color.White else Color.White.copy(alpha = 0.72f),
                                    fontSize = 12.5.sp,
                                    fontWeight = if (sortMode == mode) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            trailingIcon = if (sortMode == mode) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = {
                                onSelectSort(mode)
                                sortMenuExpanded = false
                            },
                        )
                    }
                }
            }

            // Compact 34.dp Frosted Reorder Pill
            Row(
                modifier = Modifier
                    .height(34.dp)
                    .pressScale()
                    .frostedPill(active = reorderMode)
                    .clickable(onClick = onToggleReorderMode)
                    .padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = if (reorderMode) Icons.Default.Check else Icons.Default.SwapVert,
                    contentDescription = "Reorder songs",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = if (reorderMode) "Done" else "Reorder",
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun ConsolidatedLibraryRootPane(
    ui: PlayerUiState,
    onOpenAllSongs: () -> Unit,
    onPlayAllSongs: () -> Unit,
    onShuffleAllSongs: () -> Unit,
    onOpenFolders: () -> Unit,
    onOpenDownloader: () -> Unit,
    onOpenFavourites: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onCreatePlaylist: () -> Unit,
    onScroll: (Int, Int) -> Unit,
    coverFileProvider: (String?) -> java.io.File? = { null },
    hazeState: HazeState? = null,
) {
    val listState = rememberLazyListState()
    var scrolledPastHeader by remember { mutableStateOf(false) }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (idx, off) ->
                scrolledPastHeader = idx > 0 || off > 76
                onScroll(idx, off)
            }
    }

    val headerFade by animateFloatAsState(
        targetValue = if (scrolledPastHeader) 0.12f else 1f,
        animationSpec = tween(200),
        label = "libraryHeaderFade",
    )

    val visibleFolderCount = remember(ui.allTracks, ui.hiddenFolders) {
        ui.allTracks.map { it.folderName }.distinct().count { it !in ui.hiddenFolders }
    }
    val activeDownloads = remember(ui.downloadJobs) {
        ui.downloadJobs.count {
            it.status == com.hamzahxvi.musicplayer.model.DownloadStatus.QUEUED ||
                it.status == com.hamzahxvi.musicplayer.model.DownloadStatus.DOWNLOADING ||
                it.status == com.hamzahxvi.musicplayer.model.DownloadStatus.CONVERTING
        }
    }
    val downloadedCount = remember(ui.allTracks) {
        ui.allTracks.count {
            it.folderName.equals(com.hamzahxvi.musicplayer.data.Mp3Downloader.DEFAULT_DOWNLOAD_FOLDER, ignoreCase = true)
        }
    }
    val trackByKey = remember(ui.allTracks) { ui.allTracks.associateBy { it.relativeKey } }
    val firstTrack = ui.allTracks.firstOrNull()
    val tonalCardFill = Color(0xFF141519)
    val tonalCardBorder = Color.White.copy(alpha = 0.07f)

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Editorial Header: Bold 32.sp "Library" + Frosted "+" Pill
            item(key = "lib_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(headerFade),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Library",
                        color = Color.White,
                        fontSize = 32.sp,
                        fontFamily = EditorialSerif,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp,
                    )
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .pressScale()
                            .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
                            .clickable(onClick = onCreatePlaylist),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "New Playlist",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Consolidated Library Card (All Songs + Play/Shuffle + Folders + Downloader)
            item(key = "lib_consolidated_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(tonalCardFill)
                        .border(0.5.dp, tonalCardBorder, RoundedCornerShape(24.dp)),
                ) {
                    // All Songs Hero Row
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenAllSongs)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (firstTrack != null) {
                                AlbumArtBox(
                                    contentUri = firstTrack.contentUri,
                                    customCoverPath = firstTrack.customCoverPath,
                                    size = 56.dp,
                                    cornerRadius = 14.dp,
                                    maxDecodePx = 160,
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White.copy(alpha = 0.08f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LibraryMusic,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.72f),
                                        modifier = Modifier.size(26.dp),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "All Songs",
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontFamily = EditorialSerif,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = formatSongCount(ui.allTracks.size),
                                    color = Color.White.copy(alpha = 0.54f),
                                    fontSize = 12.5.sp,
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "Open All Songs",
                                tint = Color.White.copy(alpha = 0.42f),
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        // Equal Play & Shuffle Pill Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .pressScale()
                                    .clip(CircleShape)
                                    .background(if (ui.allTracks.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.16f))
                                    .clickable(enabled = ui.allTracks.isNotEmpty(), onClick = onPlayAllSongs),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = if (ui.allTracks.isNotEmpty()) Color(0xFF0A0B0E) else Color.White.copy(alpha = 0.45f),
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Play",
                                    color = if (ui.allTracks.isNotEmpty()) Color(0xFF0A0B0E) else Color.White.copy(alpha = 0.45f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .pressScale()
                                    .frostedPill(active = false)
                                    .clickable(enabled = ui.allTracks.isNotEmpty(), onClick = onShuffleAllSongs),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Shuffle,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Shuffle",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    // Hairline divider
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(0.5.dp)
                            .background(Color.White.copy(alpha = 0.07f)),
                    )

                    // Folders Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenFolders)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(Color.White.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Folders",
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (visibleFolderCount == 1) "1 folder" else "$visibleFolderCount folders",
                                color = Color.White.copy(alpha = 0.50f),
                                fontSize = 12.sp,
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.42f),
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    // Hairline divider
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 66.dp, end = 16.dp)
                            .height(0.5.dp)
                            .background(Color.White.copy(alpha = 0.07f)),
                    )

                    // Downloader Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenDownloader)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(Color.White.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Downloader",
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (activeDownloads > 0) {
                                    "$activeDownloads downloading…"
                                } else {
                                    "${formatSongCount(downloadedCount)} downloaded"
                                },
                                color = if (activeDownloads > 0) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.50f),
                                fontSize = 12.sp,
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.42f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Playlists & Favourites Section
            item(key = "lib_playlists_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Playlists",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontFamily = EditorialSerif,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                    )
                    Text(
                        text = formatPlaylistCount(ui.playlists.size),
                        color = Color.White.copy(alpha = 0.48f),
                        fontSize = 12.sp,
                    )
                }
            }

            item(key = "lib_playlists_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(tonalCardFill)
                        .border(0.5.dp, tonalCardBorder, RoundedCornerShape(24.dp)),
                ) {
                    // Favourites Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenFavourites)
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(GlassColors.HeartPink.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Favorite,
                                contentDescription = null,
                                tint = GlassColors.HeartPink,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Favourites",
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = formatSongCount(ui.favourites.size),
                                color = Color.White.copy(alpha = 0.50f),
                                fontSize = 12.sp,
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.42f),
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    ui.playlists.forEach { playlist ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 74.dp, end = 16.dp)
                                .height(0.5.dp)
                                .background(Color.White.copy(alpha = 0.07f)),
                        )
                        val plTracks = remember(playlist.trackKeys, trackByKey) {
                            playlist.trackKeys.mapNotNull { trackByKey[it] }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenPlaylist(playlist.id) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PlaylistCoverBox(
                                coverFile = coverFileProvider(playlist.coverFileName),
                                size = 46.dp,
                                cornerRadius = 12.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    color = Color.White,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = formatSongCount(plTracks.size),
                                    color = Color.White.copy(alpha = 0.50f),
                                    fontSize = 12.sp,
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.42f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    if (ui.playlists.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 74.dp, end = 16.dp)
                                .height(0.5.dp)
                                .background(Color.White.copy(alpha = 0.07f)),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onCreatePlaylist)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.07f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.80f),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Create Playlist",
                                    color = Color.White.copy(alpha = 0.90f),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Organize your favourite songs",
                                    color = Color.White.copy(alpha = 0.48f),
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "lib_bottom_spacer") {
                Spacer(modifier = Modifier.height(168.dp))
            }
        }

        CollapsingEditorialTopBar(
            title = "Library",
            visible = scrolledPastHeader,
            hazeState = hazeState,
            trailing = {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .pressScale()
                        .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
                        .clickable(onClick = onCreatePlaylist),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "New Playlist",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun DedicatedSearchScreen(
    ui: PlayerUiState,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavourite: (String) -> Unit,
    onLongClickTrack: (Track) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onSearchInDownloader: (String) -> Unit,
    onCancel: () -> Unit,
    coverFileProvider: (String?) -> java.io.File? = { null },
) {
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    val trimmed = query.trim()
    val matchedTracks = remember(trimmed, ui.allTracks) {
        if (trimmed.isEmpty()) {
            emptyList()
        } else {
            ui.allTracks.filter {
                it.title.contains(trimmed, ignoreCase = true) ||
                    it.artist.contains(trimmed, ignoreCase = true) ||
                    it.album.contains(trimmed, ignoreCase = true) ||
                    it.folderName.contains(trimmed, ignoreCase = true)
            }
        }
    }
    val matchedPlaylists = remember(trimmed, ui.playlists) {
        if (trimmed.isEmpty()) emptyList()
        else ui.playlists.filter { it.name.contains(trimmed, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding(),
    ) {
        // Focused Frosted Search Bar + Cancel Action
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .frostedCapsule(fillColor = GlassColors.FieldFill, borderColor = GlassColors.SubtleBorder)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.56f),
                    modifier = Modifier.size(18.dp),
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search songs, artists, playlists…",
                            color = Color.White.copy(alpha = 0.42f),
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear",
                        tint = Color.White.copy(alpha = 0.62f),
                        modifier = Modifier
                            .size(17.dp)
                            .clickable { query = "" },
                    )
                }
            }

            TextButton(
                onClick = {
                    keyboardController?.hide()
                    onCancel()
                },
            ) {
                Text(
                    text = "Cancel",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        if (trimmed.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.24f),
                        modifier = Modifier.size(40.dp),
                    )
                    Text(
                        text = "Search your library",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 15.sp,
                        fontFamily = EditorialSerif,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Find songs, artists, albums, or playlists",
                        color = Color.White.copy(alpha = 0.42f),
                        fontSize = 12.5.sp,
                    )
                }
            }
        } else if (matchedTracks.isEmpty() && matchedPlaylists.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "\"$trimmed\" was not found in your library.",
                        color = Color.White.copy(alpha = 0.76f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Row(
                        modifier = Modifier
                            .height(40.dp)
                            .pressScale()
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable {
                                keyboardController?.hide()
                                onSearchInDownloader(trimmed)
                            }
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            tint = Color(0xFF0A0B0E),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Search in Downloader",
                            color = Color(0xFF0A0B0E),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 48.dp),
            ) {
                if (matchedPlaylists.isNotEmpty()) {
                    item(key = "search_pl_hdr") {
                        Text(
                            text = "PLAYLISTS",
                            color = Color.White.copy(alpha = 0.48f),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    itemsIndexed(matchedPlaylists, key = { _, p -> "spl_${p.id}" }) { _, pl ->
                        val plTracks = remember(pl.trackKeys, ui.allTracks) {
                            val byKey = ui.allTracks.associateBy { it.relativeKey }
                            pl.trackKeys.mapNotNull { byKey[it] }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    keyboardController?.hide()
                                    onOpenPlaylist(pl.id)
                                }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PlaylistCoverBox(
                                coverFile = coverFileProvider(pl.coverFileName),
                                size = 44.dp,
                                cornerRadius = 11.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pl.name,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = formatSongCount(plTracks.size),
                                    color = Color.White.copy(alpha = 0.50f),
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }

                if (matchedTracks.isNotEmpty()) {
                    item(key = "search_tr_hdr") {
                        Text(
                            text = "SONGS",
                            color = Color.White.copy(alpha = 0.48f),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    itemsIndexed(matchedTracks, key = { _, t -> "str_${t.relativeKey}" }) { _, track ->
                        TrackRow(
                            track = track,
                            isCurrent = track.relativeKey == ui.currentTrackKey,
                            isFavourite = track.relativeKey in ui.favourites,
                            onPlay = {
                                keyboardController?.hide()
                                onPlayTrack(track, matchedTracks)
                            },
                            onToggleFavourite = { onToggleFavourite(track.relativeKey) },
                            onLongClick = { onLongClickTrack(track) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackListPane(
    tracks: List<Track>,
    currentTrackKey: String?,
    favourites: Set<String>,
    emptyMessage: String,
    onPlay: (Track) -> Unit,
    onToggleFavourite: (String) -> Unit,
    onLongClickTrack: ((Track) -> Unit)? = null,
    listenCounts: Map<String, Int> = emptyMap(),
    showListenCount: Boolean = false,
    reorderMode: Boolean = false,
    onMoveUp: ((Track) -> Unit)? = null,
    onMoveDown: ((Track) -> Unit)? = null,
    searchQuery: String = "",
    onSearchInDownloader: ((String) -> Unit)? = null,
    onScroll: ((Int, Int) -> Unit)? = null,
) {
    if (tracks.isEmpty()) {
        val trimmedQuery = searchQuery.trim()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (trimmedQuery.isNotEmpty() && onSearchInDownloader != null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "\"$trimmedQuery\" was not found in your library.",
                        color = AppColors.Slate300,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Button(
                        onClick = { onSearchInDownloader(trimmedQuery) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppColors.Teal500,
                            contentColor = Color(0xFF0A0C10),
                        ),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Search in Downloader",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            } else {
                Text(
                    text = emptyMessage,
                    color = AppColors.Slate400,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                )
            }
        }
        return
    }

    val listState = rememberLazyListState()
    if (onScroll != null) {
        LaunchedEffect(listState) {
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                .collect { (idx, off) -> onScroll(idx, off) }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 176.dp),
    ) {
        itemsIndexed(tracks, key = { _, t -> t.relativeKey }) { idx, track ->
            TrackRow(
                track = track,
                isCurrent = track.relativeKey == currentTrackKey,
                isFavourite = track.relativeKey in favourites,
                onPlay = { onPlay(track) },
                onToggleFavourite = { onToggleFavourite(track.relativeKey) },
                onLongClick = onLongClickTrack?.let { { it(track) } },
                listenCount = listenCounts[track.relativeKey],
                showListenCount = showListenCount,
                reorderMode = reorderMode,
                canMoveUp = idx > 0,
                canMoveDown = idx < tracks.lastIndex,
                onMoveUp = onMoveUp?.let { { it(track) } },
                onMoveDown = onMoveDown?.let { { it(track) } },
            )
        }
    }
}

@Composable
private fun FoldersScreen(
    viewModel: PlayerViewModel,
    ui: PlayerUiState,
    selectedFolder: String?,
    onSelectFolder: (String?) -> Unit,
    reorderFoldersMode: Boolean,
    onToggleReorderFolders: () -> Unit,
    reorderSongsMode: Boolean,
    onToggleReorderSongs: () -> Unit,
    onLongClickTrack: (Track) -> Unit,
) {
    if (selectedFolder != null) {
        val folderTracks = remember(ui.allTracks, selectedFolder, ui.sortMode, ui.customOrderIndex, ui.searchQuery, ui.listeningLog) {
            viewModel.sortedTracks(ui.allTracks.filter { it.folderName == selectedFolder })
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = { onSelectFolder(null) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AppColors.Slate200)
                    }
                    Text(
                        text = "$selectedFolder (${folderTracks.size})",
                        color = AppColors.Slate100,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(onClick = onToggleReorderSongs) {
                    Text(
                        text = if (reorderSongsMode) "Done" else "Reorder",
                        color = AppColors.Teal400,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            TrackListPane(
                tracks = folderTracks,
                currentTrackKey = ui.currentTrackKey,
                favourites = ui.favourites,
                reorderMode = reorderSongsMode,
                emptyMessage = "No tracks in this folder.",
                onPlay = { t -> viewModel.playTrack(t, folderTracks) },
                onToggleFavourite = viewModel::toggleFavourite,
                onLongClickTrack = onLongClickTrack,
                onMoveUp = { t -> viewModel.moveTrackCustomOrder(t.relativeKey, -1, folderTracks) },
                onMoveDown = { t -> viewModel.moveTrackCustomOrder(t.relativeKey, +1, folderTracks) },
            )
        }
        return
    }

    val visibleFolders = remember(ui.allTracks, ui.folderOrder, ui.hiddenFolders) {
        viewModel.visibleOrderedFolders()
    }
    val allDeviceFolders = remember(ui.allTracks, ui.folderOrder) {
        viewModel.orderedFolders()
    }
    var showManageFoldersDialog by remember { mutableStateOf(false) }
    var confirmRemoveFolder by remember { mutableStateOf<String?>(null) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            viewModel.addFolderFromTreeUri(treeUri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Folders",
                color = Color.White,
                fontSize = 28.sp,
                fontFamily = EditorialSerif,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .pressScale()
                        .frostedPill(active = false)
                        .clickable { showManageFoldersDialog = true }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "Manage",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .pressScale()
                        .frostedPill(active = reorderFoldersMode)
                        .clickable(onClick = onToggleReorderFolders)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (reorderFoldersMode) "Done" else "Reorder",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        if (visibleFolders.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "No active music folders selected.",
                        color = AppColors.Slate400,
                        fontSize = 13.sp,
                    )
                    Button(
                        onClick = { showManageFoldersDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppColors.Teal500,
                            contentColor = Color(0xFF0A0C10),
                        ),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Choose Music Folders", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 176.dp),
            ) {
                itemsIndexed(visibleFolders, key = { _, (name, _) -> name }) { idx, (name, count) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !reorderFoldersMode) { onSelectFolder(name) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(AppColors.Slate900)
                                .border(1.dp, AppColors.Slate800, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.Folder,
                                contentDescription = null,
                                tint = AppColors.Teal400,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = name,
                                color = AppColors.Slate100,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "$count songs",
                                color = AppColors.Slate400,
                                fontSize = 12.sp,
                            )
                        }

                        if (reorderFoldersMode) {
                            IconButton(
                                onClick = { viewModel.moveFolderOrder(name, -1) },
                                enabled = idx > 0,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    Icons.Default.ArrowUpward,
                                    contentDescription = "Move up",
                                    tint = if (idx > 0) AppColors.Teal400 else AppColors.Slate700,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = { viewModel.moveFolderOrder(name, +1) },
                                enabled = idx < visibleFolders.lastIndex,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    Icons.Default.ArrowDownward,
                                    contentDescription = "Move down",
                                    tint = if (idx < visibleFolders.lastIndex) AppColors.Teal400 else AppColors.Slate700,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            IconButton(onClick = { confirmRemoveFolder = name }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove folder from library",
                                    tint = AppColors.Slate400,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = AppColors.Slate900)
                }
            }
        }
    }

    if (showManageFoldersDialog) {
        AlertDialog(
            onDismissRequest = { showManageFoldersDialog = false },
            containerColor = AppColors.Slate900,
            title = {
                Text(
                    text = "Manage Music Folders",
                    color = AppColors.Slate100,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { folderPicker.launch(null) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = AppColors.Teal400,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Add Folder from Phone Storage",
                            color = AppColors.Teal300,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    if (allDeviceFolders.isEmpty()) {
                        Text(
                            text = "No audio folders detected yet. Tap above to pick a folder from storage.",
                            color = AppColors.Slate400,
                            fontSize = 12.sp,
                        )
                    } else {
                        Text(
                            text = "Select folders to include in your library:",
                            color = AppColors.Slate400,
                            fontSize = 11.5.sp,
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            itemsIndexed(allDeviceFolders, key = { _, (name, _) -> name }) { _, (name, count) ->
                                val included = name !in ui.hiddenFolders
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AppColors.Slate950)
                                        .border(1.dp, AppColors.Slate800, RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (included) {
                                                viewModel.removeFolderFromLibrary(name)
                                            } else {
                                                viewModel.restoreFolderToLibrary(name)
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = included,
                                        onCheckedChange = { checked ->
                                            if (checked) {
                                                viewModel.restoreFolderToLibrary(name)
                                            } else {
                                                viewModel.removeFolderFromLibrary(name)
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = AppColors.Teal500,
                                            checkmarkColor = Color(0xFF0A0C10),
                                        ),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = name,
                                            color = AppColors.Slate100,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "$count songs",
                                            color = AppColors.Slate400,
                                            fontSize = 11.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showManageFoldersDialog = false }) {
                    Text("Done", color = AppColors.Teal400, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }

    confirmRemoveFolder?.let { folderToRemove ->
        AlertDialog(
            onDismissRequest = { confirmRemoveFolder = null },
            containerColor = AppColors.Slate900,
            title = {
                Text(
                    text = "Remove Folder?",
                    color = AppColors.Slate100,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "Remove \"$folderToRemove\" from your library? Your audio files on the phone will NOT be deleted — you can add it back anytime via Add / Manage.",
                    color = AppColors.Slate300,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removeFolderFromLibrary(folderToRemove)
                        confirmRemoveFolder = null
                    },
                ) {
                    Text("Remove", color = AppColors.Rose400, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveFolder = null }) {
                    Text("Cancel", color = AppColors.Slate400)
                }
            },
        )
    }
}

@Composable
private fun PlaylistsScreen(
    viewModel: PlayerViewModel,
    ui: PlayerUiState,
    selectedPlaylistId: String?,
    onSelectPlaylist: (String?) -> Unit,
    showFavouritesDetail: Boolean,
    onSelectFavourites: (Boolean) -> Unit,
    reorderPlaylistsMode: Boolean,
    onToggleReorderPlaylists: () -> Unit,
    reorderSongsMode: Boolean,
    onToggleReorderSongs: () -> Unit,
    onLongClickTrack: (Track, (() -> Unit)?) -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var showAddSongsDialog by remember { mutableStateOf(false) }
    var confirmDeletePlaylist by remember { mutableStateOf<Playlist?>(null) }

    if (showFavouritesDetail) {
        val favTracksAll = remember(ui.allTracks, ui.favourites, ui.sortMode, ui.customOrderIndex, ui.listeningLog) {
            viewModel.sortedTracks(ui.allTracks.filter { it.relativeKey in ui.favourites })
        }
        val genrePills = remember(favTracksAll) {
            val dynamicGenres = favTracksAll
                .map { it.genre.trim() }
                .filter { it.isNotEmpty() && !it.equals("Music", ignoreCase = true) }
                .distinctBy { it.lowercase() }
                .take(8)
            listOf("All", "Music") + dynamicGenres
        }
        var selectedFilter by remember { mutableStateOf("All") }
        var sortMenuExpanded by remember { mutableStateOf(false) }

        val filteredFavs = remember(favTracksAll, selectedFilter) {
            when (selectedFilter) {
                "All", "Music" -> favTracksAll
                else -> favTracksAll.filter { it.genre.equals(selectedFilter, ignoreCase = true) }
            }
        }
        val isPlayingFavs = ui.isPlaying && filteredFavs.any { it.relativeKey == ui.currentTrackKey }
        val listenCounts = remember(ui.allTracks, ui.listeningLog) { viewModel.listenCountsMap() }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
                            .clickable { onSelectFavourites(false) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    // Smooth indigo-lavender gradient heart tile
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(GlassColors.FavouriteTileGradient)
                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(20.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Favourite",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontFamily = EditorialSerif,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = formatSongCount(filteredFavs.size),
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 12.sp,
                        )
                    }
                }

                // Circular white Play/Pause + clean borderless Shuffle + frosted Sort pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(if (filteredFavs.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.16f))
                                .clickable(enabled = filteredFavs.isNotEmpty()) {
                                    if (isPlayingFavs) {
                                        viewModel.togglePlayPause()
                                    } else {
                                        viewModel.playTrack(filteredFavs.first(), filteredFavs, "Favourite")
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isPlayingFavs) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlayingFavs) "Pause" else "Play",
                                tint = if (filteredFavs.isNotEmpty()) Color(0xFF0A0B0E) else Color.White.copy(alpha = 0.4f),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        IconButton(
                            onClick = { viewModel.toggleShuffle() },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (ui.shuffleEnabled) Color.White else Color.White.copy(alpha = 0.58f),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    Box {
                        Row(
                            modifier = Modifier
                                .frostedPill(active = false)
                                .clickable { sortMenuExpanded = true }
                                .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = ui.sortMode.label,
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = "Sort",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false },
                            containerColor = GlassColors.ModalFill,
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            for (mode in SortMode.entries) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = mode.label,
                                            color = if (ui.sortMode == mode) Color.White else Color.White.copy(alpha = 0.72f),
                                            fontSize = 12.5.sp,
                                            fontWeight = if (ui.sortMode == mode) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    trailingIcon = if (ui.sortMode == mode) {
                                        { Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp)) }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        viewModel.setSortMode(mode)
                                        sortMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }

                // Translucent frosted grey filter pills (All, Music, + genres)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (pill in genrePills) {
                        val active = selectedFilter == pill
                        Box(
                            modifier = Modifier
                                .frostedPill(active = active)
                                .clickable { selectedFilter = pill }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = pill,
                                color = if (active) Color.White else Color.White.copy(alpha = 0.65f),
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            TrackListPane(
                tracks = filteredFavs,
                currentTrackKey = ui.currentTrackKey,
                favourites = ui.favourites,
                listenCounts = listenCounts,
                showListenCount = ui.sortMode == SortMode.LISTEN_COUNT,
                emptyMessage = "No favourite songs yet.\nTap the heart icon on any song to add it here.",
                onPlay = { t -> viewModel.playTrack(t, filteredFavs, "Favourite") },
                onToggleFavourite = viewModel::toggleFavourite,
                onLongClickTrack = { t -> onLongClickTrack(t, null) },
            )
        }
        return
    }

    val activePlaylist = ui.playlists.find { it.id == selectedPlaylistId }
    if (activePlaylist != null) {
        val trackMap = remember(ui.allTracks) { ui.allTracks.associateBy { it.relativeKey } }
        val playlistTracks = remember(activePlaylist.trackKeys, trackMap) {
            activePlaylist.trackKeys.mapNotNull { trackMap[it] }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // Frosted Playlist Detail Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
                            .clickable { onSelectPlaylist(null) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    PlaylistCoverBox(
                        coverFile = viewModel.getCoverFile(activePlaylist.coverFileName),
                        size = 62.dp,
                        cornerRadius = 16.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activePlaylist.name,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontFamily = EditorialSerif,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (activePlaylist.description.isNotBlank()) {
                            Text(
                                text = activePlaylist.description,
                                color = Color.White.copy(alpha = 0.58f),
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = formatSongCount(playlistTracks.size),
                            color = Color.White.copy(alpha = 0.50f),
                            fontSize = 11.5.sp,
                        )
                    }
                }

                // Action buttons row: Play / Pause, Shuffle, More options (...)
                var moreMenuExpanded by remember { mutableStateOf(false) }
                val isPlayingThisPlaylist = ui.isPlaying && playlistTracks.any { it.relativeKey == ui.currentTrackKey }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(if (playlistTracks.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.16f))
                            .clickable(enabled = playlistTracks.isNotEmpty()) {
                                if (isPlayingThisPlaylist) {
                                    viewModel.togglePlayPause()
                                } else {
                                    viewModel.playTrack(playlistTracks.first(), playlistTracks, activePlaylist.name)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isPlayingThisPlaylist) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlayingThisPlaylist) "Pause" else "Play",
                            tint = if (playlistTracks.isNotEmpty()) Color(0xFF0A0B0E) else Color.White.copy(alpha = 0.4f),
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    IconButton(
                        onClick = { viewModel.toggleShuffle() },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (ui.shuffleEnabled) Color.White else Color.White.copy(alpha = 0.58f),
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    Box {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
                                .clickable { moreMenuExpanded = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreHoriz,
                                contentDescription = "More options",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        DropdownMenu(
                            expanded = moreMenuExpanded,
                            onDismissRequest = { moreMenuExpanded = false },
                            containerColor = GlassColors.ModalFill,
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            DropdownMenuItem(
                                text = { Text("Add music", color = Color.White, fontSize = 13.sp) },
                                leadingIcon = {
                                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    moreMenuExpanded = false
                                    showAddSongsDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Edit", color = Color.White, fontSize = 13.sp) },
                                leadingIcon = {
                                    Icon(Icons.Default.Edit, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    moreMenuExpanded = false
                                    editingPlaylist = activePlaylist
                                },
                            )
                            if (playlistTracks.size > 1) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (reorderSongsMode) "Done reordering" else "Reorder songs",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.SwapVert, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                                    },
                                    onClick = {
                                        moreMenuExpanded = false
                                        onToggleReorderSongs()
                                    },
                                )
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                            DropdownMenuItem(
                                text = { Text("Remove from library", color = GlassColors.DestructiveRed, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                                leadingIcon = {
                                    Icon(Icons.Default.Delete, contentDescription = null, tint = GlassColors.DestructiveRed, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    moreMenuExpanded = false
                                    confirmDeletePlaylist = activePlaylist
                                },
                            )
                        }
                    }
                }
            }

            TrackListPane(
                tracks = playlistTracks,
                currentTrackKey = ui.currentTrackKey,
                favourites = ui.favourites,
                reorderMode = reorderSongsMode,
                emptyMessage = "This playlist is empty.\nTap 'More options' above to add songs.",
                onPlay = { t -> viewModel.playTrack(t, playlistTracks, activePlaylist.name) },
                onToggleFavourite = viewModel::toggleFavourite,
                onLongClickTrack = { t ->
                    onLongClickTrack(t) { viewModel.removeTrackFromPlaylist(activePlaylist.id, t.relativeKey) }
                },
                onMoveUp = { t -> viewModel.moveTrackInPlaylist(activePlaylist.id, t.relativeKey, -1) },
                onMoveDown = { t -> viewModel.moveTrackInPlaylist(activePlaylist.id, t.relativeKey, +1) },
            )
        }

        if (showAddSongsDialog) {
            AddMusicToPlaylistDialog(
                allTracks = ui.tracks,
                alreadyInPlaylist = activePlaylist.trackKeys.toSet(),
                onDismiss = { showAddSongsDialog = false },
                onAddSelected = { selectedKeys ->
                    viewModel.addTracksToPlaylist(activePlaylist.id, selectedKeys)
                    showAddSongsDialog = false
                },
            )
        }

        editingPlaylist?.let { pl ->
            PlaylistEditorDialog(
                title = "Edit Playlist Details",
                initialName = pl.name,
                initialDescription = pl.description,
                initialCoverFile = viewModel.getCoverFile(pl.coverFileName),
                onDismiss = { editingPlaylist = null },
                onSave = { name, desc, coverUri, removeCover ->
                    viewModel.updatePlaylistDetails(pl.id, name, desc, coverUri, removeCover)
                    editingPlaylist = null
                },
            )
        }

        confirmDeletePlaylist?.let { plToDelete ->
            AlertDialog(
                onDismissRequest = { confirmDeletePlaylist = null },
                containerColor = AppColors.Slate900,
                title = {
                    Text(
                        text = "Delete Playlist?",
                        color = AppColors.Slate100,
                        fontSize = 16.sp,
                        fontFamily = EditorialSerif,
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Text(
                        text = "Are you sure you want to delete \"${plToDelete.name}\"? Your audio files on your phone will not be deleted.",
                        color = AppColors.Slate300,
                        fontSize = 13.sp,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.deletePlaylist(plToDelete.id)
                            confirmDeletePlaylist = null
                            onSelectPlaylist(null)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppColors.Rose400,
                            contentColor = AppColors.Slate950,
                        ),
                    ) {
                        Text("Delete", fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDeletePlaylist = null }) {
                        Text("Cancel", color = AppColors.Slate400)
                    }
                },
            )
        }
        return
    }

    // Playlists overview list with clean editorial header
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Playlists",
                color = Color.White,
                fontSize = 28.sp,
                fontFamily = EditorialSerif,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (ui.playlists.size > 1) {
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .pressScale()
                            .frostedPill(active = reorderPlaylistsMode)
                            .clickable(onClick = onToggleReorderPlaylists)
                            .padding(horizontal = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (reorderPlaylistsMode) "Done" else "Reorder",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .pressScale()
                        .frostedPill(active = false)
                        .clickable { showCreateDialog = true }
                        .padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = Color.White,
                    )
                    Text(
                        text = "New",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Unified Tier 1 Borderless Card List: Favourite + User Playlists
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 164.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "__favourite__") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressScale(0.98f)
                        .restingGlassCard(cornerRadius = 20.dp)
                        .clickable { onSelectFavourites(true) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(GlassColors.FavouriteTileGradient),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Favourite",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = formatSongCount(ui.favourites.size),
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                        )
                    }
                }
            }

            if (ui.playlists.isEmpty()) {
                item(key = "__empty_playlists__") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No playlists yet.\nTap '+ New' above or Sync with your Windows PC.",
                            color = Color.White.copy(alpha = 0.48f),
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                        )
                    }
                }
            } else {
                itemsIndexed(ui.playlists, key = { _, p -> p.id }) { idx, pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressScale(0.98f)
                            .restingGlassCard(cornerRadius = 20.dp)
                            .clickable(enabled = !reorderPlaylistsMode) { onSelectPlaylist(pl.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PlaylistCoverBox(
                            coverFile = viewModel.getCoverFile(pl.coverFileName),
                            size = 52.dp,
                            cornerRadius = 14.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pl.name,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (pl.description.isNotBlank()) {
                                    "${formatSongCount(pl.trackKeys.size)} · ${pl.description}"
                                } else {
                                    formatSongCount(pl.trackKeys.size)
                                },
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (reorderPlaylistsMode) {
                            IconButton(
                                onClick = { viewModel.movePlaylistOrder(pl.id, -1) },
                                enabled = idx > 0,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    Icons.Default.ArrowUpward,
                                    contentDescription = "Move up",
                                    tint = if (idx > 0) Color.White else AppColors.Slate700,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = { viewModel.movePlaylistOrder(pl.id, +1) },
                                enabled = idx < ui.playlists.lastIndex,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    Icons.Default.ArrowDownward,
                                    contentDescription = "Move down",
                                    tint = if (idx < ui.playlists.lastIndex) Color.White else AppColors.Slate700,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        PlaylistEditorDialog(
            title = "New Playlist",
            initialName = "",
            initialDescription = "",
            initialCoverFile = null,
            onDismiss = { showCreateDialog = false },
            onSave = { name, desc, coverUri, _ ->
                viewModel.createPlaylist(name, desc, coverUri)
                showCreateDialog = false
            },
        )
    }
}

@Composable
private fun PlaylistEditorDialog(
    title: String,
    initialName: String,
    initialDescription: String,
    initialCoverFile: java.io.File?,
    onDismiss: () -> Unit,
    onSave: (name: String, description: String, coverUri: Uri?, removeCover: Boolean) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var desc by remember { mutableStateOf(initialDescription) }
    var pickedCoverUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var removeCover by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri != null) {
            pendingCropUri = uri
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.Slate900,
        title = { Text(title, color = AppColors.Slate100, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PlaylistCoverBox(
                        coverFile = if (removeCover) null else initialCoverFile,
                        previewUri = if (removeCover) null else pickedCoverUri,
                        size = 56.dp,
                        cornerRadius = 10.dp,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = { imagePicker.launch("image/*") },
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(15.dp), tint = AppColors.Teal400)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (pickedCoverUri != null) "Cover Selected ✓" else "Choose Cover Photo",
                                color = AppColors.Teal300,
                                fontSize = 11.sp,
                            )
                        }
                        if ((initialCoverFile != null || pickedCoverUri != null) && !removeCover) {
                            Text(
                                text = "Remove cover",
                                color = AppColors.Rose400,
                                fontSize = 11.sp,
                                modifier = Modifier.clickable {
                                    pickedCoverUri = null
                                    removeCover = true
                                },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Playlist name", color = AppColors.Slate500) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AppColors.Teal500,
                        unfocusedBorderColor = AppColors.Slate700,
                        focusedTextColor = AppColors.Slate100,
                        unfocusedTextColor = AppColors.Slate100,
                    ),
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    placeholder = { Text("Description (optional)", color = AppColors.Slate500) },
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AppColors.Teal500,
                        unfocusedBorderColor = AppColors.Slate700,
                        focusedTextColor = AppColors.Slate100,
                        unfocusedTextColor = AppColors.Slate100,
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(name.trim(), desc.trim(), pickedCoverUri, removeCover)
                    }
                },
            ) {
                Text("Save", color = AppColors.Teal400, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = AppColors.Slate400)
            }
        },
    )

    pendingCropUri?.let { cropSource ->
        ImageCropDialog(
            sourceUri = cropSource,
            title = "Crop Playlist Cover",
            onConfirm = { croppedUri ->
                pickedCoverUri = croppedUri
                removeCover = false
                pendingCropUri = null
            },
            onCancel = { pendingCropUri = null },
        )
    }
}

@Composable
private fun AddMusicToPlaylistDialog(
    allTracks: List<Track>,
    alreadyInPlaylist: Set<String>,
    onDismiss: () -> Unit,
    onAddSelected: (List<String>) -> Unit,
) {
    var filter by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }

    val available = remember(allTracks, alreadyInPlaylist, filter) {
        val q = filter.trim().lowercase()
        allTracks.filter { t ->
            t.relativeKey !in alreadyInPlaylist &&
                (q.isEmpty() ||
                    t.title.lowercase().contains(q) ||
                    t.artist.lowercase().contains(q))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.Slate900,
        title = {
            Text(
                text = "Add Music to Playlist",
                color = AppColors.Slate100,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text("Search songs...", color = AppColors.Slate500, fontSize = 12.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AppColors.Teal500,
                        unfocusedBorderColor = AppColors.Slate800,
                        focusedTextColor = AppColors.Slate100,
                        unfocusedTextColor = AppColors.Slate100,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (available.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No more songs available to add.", color = AppColors.Slate400, fontSize = 12.sp)
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        itemsIndexed(available, key = { _, t -> t.relativeKey }) { _, track ->
                            val isChecked = track.relativeKey in selected
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selected = if (isChecked) {
                                            selected - track.relativeKey
                                        } else {
                                            selected + track.relativeKey
                                        }
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        selected = if (checked) {
                                            selected + track.relativeKey
                                        } else {
                                            selected - track.relativeKey
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = AppColors.Teal500,
                                        checkmarkColor = AppColors.Slate950,
                                    ),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        color = AppColors.Slate100,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = track.artist,
                                        color = AppColors.Slate400,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAddSelected(selected.toList()) },
                enabled = selected.isNotEmpty(),
            ) {
                Text(
                    text = "Add (${selected.size})",
                    color = if (selected.isNotEmpty()) AppColors.Teal400 else AppColors.Slate500,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = AppColors.Slate400)
            }
        },
    )
}

