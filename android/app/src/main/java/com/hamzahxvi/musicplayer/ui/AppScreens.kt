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
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.hamzahxvi.musicplayer.R
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.hamzahxvi.musicplayer.model.LyricEntry
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hamzahxvi.musicplayer.model.Playlist
import com.hamzahxvi.musicplayer.model.SortMode
import com.hamzahxvi.musicplayer.model.Track

private enum class BottomTab(val label: String) {
    HOME("Home"),
    ALL_SONGS("All Songs"),
    PLAYLIST("Playlist"),
    FOLDER("Folder"),
    DOWNLOAD("Download"),
    SYNC("Sync"),
}

@Composable
fun HamzahxviApp(
    viewModel: PlayerViewModel,
    hasAudioPermission: Boolean,
    onRequestPermission: () -> Unit,
) {
    val context = LocalContext.current
    val ui by viewModel.ui.collectAsState()
    var activeTab by remember { mutableStateOf(BottomTab.HOME) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var editingTrack by remember { mutableStateOf<Track?>(null) }
    var editingTrackLyrics by remember { mutableStateOf<List<LyricEntry>>(emptyList()) }
    var expandedTrack by remember { mutableStateOf<Track?>(null) }
    var expandedTrackQueue by remember { mutableStateOf<List<Track>>(emptyList()) }
    var expandedTrackLyrics by remember { mutableStateOf<List<LyricEntry>>(emptyList()) }
    var actionTrack by remember { mutableStateOf<Track?>(null) }
    var actionTrackRemoveCallback by remember { mutableStateOf<(() -> Unit)?>(null) }
    var confirmDeleteTrack by remember { mutableStateOf<Track?>(null) }
    var reorderSongsMode by remember { mutableStateOf(false) }
    var reorderFoldersMode by remember { mutableStateOf(false) }
    var reorderPlaylistsMode by remember { mutableStateOf(false) }
    var pendingDownloaderQuery by remember { mutableStateOf<String?>(null) }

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

    LaunchedEffect(expandedTrack?.relativeKey) {
        val t = expandedTrack
        expandedTrackLyrics = if (t != null) {
            viewModel.loadMergedLyricsForEditor(t)
        } else {
            emptyList()
        }
    }

    val currentTrack = remember(ui.allTracks, ui.currentTrackKey) {
        ui.allTracks.find { it.relativeKey == ui.currentTrackKey }
    }

    // Proper Android Back button navigation across the entire app (never unexpectedly exits to launcher!)
    val canNavigateBack = showSettingsDialog ||
        confirmDeleteTrack != null ||
        actionTrack != null ||
        editingTrack != null ||
        showNowPlaying ||
        selectedFolder != null ||
        selectedPlaylistId != null ||
        reorderSongsMode ||
        reorderFoldersMode ||
        reorderPlaylistsMode ||
        ui.searchQuery.isNotEmpty() ||
        activeTab != BottomTab.HOME

    BackHandler(enabled = canNavigateBack) {
        when {
            showSettingsDialog -> showSettingsDialog = false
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
            ui.searchQuery.isNotEmpty() -> viewModel.setSearchQuery("")
            activeTab != BottomTab.HOME -> activeTab = BottomTab.HOME
        }
    }

    if (showNowPlaying && currentTrack != null) {
        val currentIdx = remember(ui.allTracks, currentTrack.relativeKey) {
            ui.allTracks.indexOfFirst { it.relativeKey == currentTrack.relativeKey }
        }
        val upNext = remember(ui.allTracks, currentIdx) {
            if (currentIdx >= 0 && ui.allTracks.size > 1) {
                (1..4.coerceAtMost(ui.allTracks.size - 1)).map { offset ->
                    ui.allTracks[(currentIdx + offset) % ui.allTracks.size]
                }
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
            onClose = { showNowPlaying = false },
            onTogglePlayPause = viewModel::togglePlayPause,
            onPrevious = viewModel::previousTrack,
            onNext = viewModel::nextTrack,
            onSeek = viewModel::seekTo,
            onToggleShuffle = viewModel::toggleShuffle,
            onCycleRepeat = viewModel::cycleRepeatMode,
            onToggleFavourite = { viewModel.toggleFavourite(currentTrack.relativeKey) },
            trackNumber = if (currentIdx >= 0) currentIdx + 1 else 1,
            nextTrack = upNext.firstOrNull(),
            upNextTracks = upNext,
            onPlayQueueTrack = { t -> viewModel.playTrack(t, ui.allTracks) },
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

    Box(modifier = Modifier.fillMaxSize()) {
        AppBackdropLayer(currentTrack = currentTrack)
        DigitalEqualizerBackdrop(
            isPlaying = ui.isPlaying,
            seedKey = ui.currentTrackKey ?: "",
        )

        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (AppColors.IsRichBackdrop) Color(0x52090B10) else AppColors.Slate950)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.app_logo_mark),
                            contentDescription = "hamzahxvi logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, AppColors.Slate800, RoundedCornerShape(8.dp)),
                        )
                        Column {
                            Text(
                                text = activeTab.label,
                                color = AppColors.Slate100,
                                fontSize = 21.sp,
                                fontFamily = EditorialSerif,
                                fontWeight = FontWeight.Normal,
                            )
                            Text(
                                text = "${ui.tracks.size} tracks",
                                color = AppColors.Teal400,
                                fontSize = 10.sp,
                                letterSpacing = 1.2.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    // Single Settings gear icon (Background Color + Check for Updates; refresh is automatic!)
                    Box {
                        IconButton(onClick = { showSettingsDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = if (ui.availableUpdate != null) AppColors.Teal400 else AppColors.Slate300,
                            )
                        }
                        if (ui.availableUpdate != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 10.dp, end = 10.dp)
                                    .size(8.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(AppColors.Rose400),
                            )
                        }
                    }
                }

                if (activeTab == BottomTab.ALL_SONGS) {
                    Spacer(modifier = Modifier.height(8.dp))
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
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 8.dp),
            ) {
                AnimatedVisibility(
                    visible = currentTrack != null,
                    enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(tween(220)),
                    exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(tween(180)),
                ) {
                    if (currentTrack != null) {
                        MiniPlayerBar(
                            track = currentTrack,
                            isPlaying = ui.isPlaying,
                            positionMs = ui.positionMs,
                            durationMs = ui.durationMs,
                            onClick = { showNowPlaying = true },
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onNext = viewModel::nextTrack,
                            onSeek = viewModel::seekTo,
                        )
                    }
                }

                // Floating Pill Navigation Dock (Comic Ink, Glacial Cadence, or standard translucent pill)
                val isComicDock = AppColors.IsComicInk
                val isGlacialDock = AppColors.IsGlacialCadence
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isComicDock) {
                                    Modifier
                                        .comicHardShadow(
                                            cornerRadius = 999.dp,
                                            offsetX = 4.dp,
                                            offsetY = 4.dp,
                                            shadowColor = AppColors.ComicShadow,
                                        )
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(AppColors.Slate900)
                                        .border(2.5.dp, AppColors.Slate100, RoundedCornerShape(999.dp))
                                } else if (isGlacialDock) {
                                    Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xF00E1726))
                                        .border(1.dp, Color(0x40A5D8FF), RoundedCornerShape(14.dp))
                                } else {
                                    Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color(0xCC121316))
                                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                                },
                            )
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val items = listOf(
                            BottomTab.HOME to Icons.Default.Home,
                            BottomTab.ALL_SONGS to Icons.Default.LibraryMusic,
                            BottomTab.PLAYLIST to Icons.AutoMirrored.Filled.QueueMusic,
                            BottomTab.FOLDER to Icons.Default.Folder,
                            BottomTab.DOWNLOAD to Icons.Default.Download,
                            BottomTab.SYNC to Icons.Default.Sync,
                        )
                        for ((tab, icon) in items) {
                            val selected = activeTab == tab
                            val pillBg by animateColorAsState(
                                targetValue = when {
                                    isComicDock && selected -> AppColors.Slate100
                                    isComicDock -> Color.Transparent
                                    isGlacialDock && selected -> Color(0x2888CCF1)
                                    isGlacialDock -> Color.Transparent
                                    selected -> Color(0xFF282B33)
                                    else -> Color.Transparent
                                },
                                animationSpec = tween(220),
                                label = "dockPillBg",
                            )
                            val tintColor by animateColorAsState(
                                targetValue = when {
                                    isComicDock && selected -> AppColors.Slate900
                                    isComicDock -> AppColors.Slate100
                                    isGlacialDock && selected -> Color(0xFFB8E1FF)
                                    isGlacialDock -> Color(0xFF8FA3BF)
                                    selected -> Color(0xFFEDE2CF)
                                    else -> Color.White.copy(alpha = 0.72f)
                                },
                                animationSpec = tween(200),
                                label = "dockTint",
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(pillBg)
                                    .clickable {
                                        activeTab = tab
                                        selectedFolder = null
                                        selectedPlaylistId = null
                                        reorderSongsMode = false
                                        reorderFoldersMode = false
                                        reorderPlaylistsMode = false
                                    }
                                    .padding(
                                        vertical = if (ui.showDockLabels) 7.dp else 11.dp,
                                        horizontal = 2.dp,
                                    ),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = tab.label,
                                    tint = tintColor,
                                    modifier = Modifier.size(if (ui.showDockLabels) 20.dp else 22.dp),
                                )
                                AnimatedVisibility(
                                    visible = ui.showDockLabels,
                                    enter = fadeIn(tween(180)) + expandVertically(),
                                    exit = fadeOut(tween(140)) + shrinkVertically(),
                                ) {
                                    Text(
                                        text = if (tab == BottomTab.ALL_SONGS) "Songs" else tab.label,
                                        color = tintColor,
                                        fontSize = 9.5.sp,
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
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (!hasAudioPermission && activeTab != BottomTab.SYNC && activeTab != BottomTab.DOWNLOAD) {
                PermissionPrompt(onRequestPermission = onRequestPermission)
            } else {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        (fadeIn(tween(220)) togetherWith fadeOut(tween(160)))
                    },
                    label = "tabTransition",
                ) { currentTab ->
                when (currentTab) {
                    BottomTab.HOME -> {
                        HomeOverviewPane(
                            tracks = ui.tracks,
                            listeningLog = ui.listeningLog,
                            currentTrackKey = ui.currentTrackKey,
                            availableUpdate = ui.availableUpdate,
                            updateDownloadProgress = ui.updateDownloadProgress,
                            onInstallUpdate = {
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
                            },
                            onDismissUpdate = viewModel::dismissUpdateBanner,
                            onPlayTrack = { track, queue -> viewModel.playTrack(track, queue) },
                        )
                    }

                    BottomTab.ALL_SONGS -> {
                        val listenCounts = remember(ui.allTracks, ui.listeningLog) {
                            viewModel.listenCountsMap()
                        }
                        val tracks = remember(ui.tracks, ui.searchQuery, ui.sortMode, ui.customOrderIndex, ui.listeningLog) {
                            viewModel.sortedTracks(ui.tracks)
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
                                "No music files found.\nUse the Download tab or Sync with your Windows PC!"
                            },
                            searchQuery = ui.searchQuery,
                            onSearchInDownloader = { q ->
                                pendingDownloaderQuery = q
                                viewModel.setSearchQuery("")
                                activeTab = BottomTab.DOWNLOAD
                            },
                            onPlay = { t ->
                                expandedTrack = t
                                expandedTrackQueue = tracks
                            },
                            onToggleFavourite = viewModel::toggleFavourite,
                            onLongClickTrack = { t ->
                                actionTrack = t
                                actionTrackRemoveCallback = null
                            },
                            onMoveUp = { t -> viewModel.moveTrackCustomOrder(t.relativeKey, -1, tracks) },
                            onMoveDown = { t -> viewModel.moveTrackCustomOrder(t.relativeKey, +1, tracks) },
                        )
                    }

                    BottomTab.PLAYLIST -> {
                        PlaylistsScreen(
                            viewModel = viewModel,
                            ui = ui,
                            selectedPlaylistId = selectedPlaylistId,
                            onSelectPlaylist = { selectedPlaylistId = it },
                            reorderPlaylistsMode = reorderPlaylistsMode,
                            onToggleReorderPlaylists = { reorderPlaylistsMode = !reorderPlaylistsMode },
                            reorderSongsMode = reorderSongsMode,
                            onToggleReorderSongs = { reorderSongsMode = !reorderSongsMode },
                            onLongClickTrack = { t, removeCb ->
                                actionTrack = t
                                actionTrackRemoveCallback = removeCb
                            },
                        )
                    }

                    BottomTab.FOLDER -> {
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

                    BottomTab.DOWNLOAD -> {
                        DownloaderScreen(
                            viewModel = viewModel,
                            ui = ui,
                            onPlayTrack = { track, queue -> viewModel.playTrack(track, queue) },
                            initialSearchQuery = pendingDownloaderQuery,
                            onInitialSearchConsumed = { pendingDownloaderQuery = null },
                        )
                    }

                    BottomTab.SYNC -> {
                        SyncScreen(viewModel = viewModel, ui = ui)
                    }
                }
                }
            }
        }
    }
    }
    if (showSettingsDialog) {
        SettingsDialog(
            currentThemeId = ui.themeId,
            showDockLabels = ui.showDockLabels,
            checkingUpdate = ui.checkingUpdate,
            updateStatusMessage = ui.updateStatusMessage,
            onSelectTheme = viewModel::setThemeId,
            onToggleDockLabels = viewModel::setShowDockLabels,
            onCheckUpdates = { viewModel.checkForUpdates(manual = true) },
            onDismiss = { showSettingsDialog = false },
        )
    }
    expandedTrack?.let { expT ->
        ExpandableTrackCardDialog(
            track = expT,
            lyrics = expandedTrackLyrics,
            onPlay = {
                val queue = expandedTrackQueue.ifEmpty { ui.tracks }
                expandedTrack = null
                viewModel.playTrack(expT, queue)
            },
            onEdit = {
                expandedTrack = null
                editingTrack = expT
            },
            onDismiss = { expandedTrack = null },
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
        AlertDialog(
            onDismissRequest = {
                actionTrack = null
                actionTrackRemoveCallback = null
            },
            containerColor = AppColors.Slate900,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AlbumArtBox(
                        contentUri = selected.contentUri,
                        customCoverPath = selected.customCoverPath,
                        size = 40.dp,
                        cornerRadius = 8.dp,
                        maxDecodePx = 128,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selected.title,
                            color = AppColors.Slate100,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = selected.artist,
                            color = AppColors.Slate400,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AppColors.Slate950)
                            .border(1.dp, AppColors.Slate800, RoundedCornerShape(12.dp))
                            .clickable {
                                editingTrack = selected
                                actionTrack = null
                                actionTrackRemoveCallback = null
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            tint = AppColors.Teal400,
                            modifier = Modifier.size(19.dp),
                        )
                        Text(
                            text = "Edit Song Details",
                            color = AppColors.Slate100,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    if (removeCb != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(AppColors.Slate950)
                                .border(1.dp, AppColors.Slate800, RoundedCornerShape(12.dp))
                                .clickable {
                                    removeCb()
                                    actionTrack = null
                                    actionTrackRemoveCallback = null
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = null,
                                tint = AppColors.Slate300,
                                modifier = Modifier.size(19.dp),
                            )
                            Text(
                                text = "Remove from Playlist",
                                color = AppColors.Slate200,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AppColors.Rose400.copy(alpha = 0.10f))
                            .border(1.dp, AppColors.Rose400.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .clickable {
                                confirmDeleteTrack = selected
                                actionTrack = null
                                actionTrackRemoveCallback = null
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = AppColors.Rose400,
                            modifier = Modifier.size(19.dp),
                        )
                        Text(
                            text = "Delete Song",
                            color = AppColors.Rose400,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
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
                    Text("Cancel", color = AppColors.Slate400)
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
private fun SearchAndSortBar(
    query: String,
    onQueryChange: (String) -> Unit,
    sortMode: SortMode,
    onSelectSort: (SortMode) -> Unit,
    reorderMode: Boolean,
    onToggleReorderMode: () -> Unit,
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Search songs, artist, album...", color = AppColors.Slate500, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AppColors.Slate500, modifier = Modifier.size(18.dp)) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear", tint = AppColors.Slate400, modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AppColors.Teal500,
                unfocusedBorderColor = AppColors.Slate800,
                focusedTextColor = AppColors.Slate100,
                unfocusedTextColor = AppColors.Slate100,
                focusedContainerColor = AppColors.Slate900,
                unfocusedContainerColor = AppColors.Slate900,
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Sort Dropdown (Custom Order / Name / Recently Added)
            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(AppColors.Slate900)
                        .border(1.dp, AppColors.Slate800, RoundedCornerShape(8.dp))
                        .clickable { sortMenuExpanded = true }
                        .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Sort: ${sortMode.label}",
                        color = AppColors.Slate200,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = "Choose sort order",
                        tint = AppColors.Teal400,
                        modifier = Modifier.size(18.dp),
                    )
                }

                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                    modifier = Modifier.background(AppColors.Slate900),
                ) {
                    for (mode in SortMode.entries) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = mode.label,
                                    color = if (sortMode == mode) AppColors.Teal400 else AppColors.Slate200,
                                    fontSize = 12.sp,
                                    fontWeight = if (sortMode == mode) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                            trailingIcon = if (sortMode == mode) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = AppColors.Teal400,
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

            // Reorder Custom Order button
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (reorderMode) AppColors.Teal500 else AppColors.Slate900)
                    .border(
                        1.dp,
                        if (reorderMode) AppColors.Teal400 else AppColors.Slate800,
                        RoundedCornerShape(8.dp),
                    )
                    .clickable(onClick = onToggleReorderMode)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = if (reorderMode) Icons.Default.Check else Icons.Default.SwapVert,
                    contentDescription = "Reorder songs",
                    tint = if (reorderMode) AppColors.Slate950 else AppColors.Teal400,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = if (reorderMode) "Done" else "Reorder",
                    color = if (reorderMode) AppColors.Slate950 else AppColors.Teal300,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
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
                            text = "Search in Song Downloader",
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

    LazyColumn(modifier = Modifier.fillMaxSize()) {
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
            HorizontalDivider(color = AppColors.Slate900, thickness = 1.dp)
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
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppColors.Slate900)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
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

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "FOLDERS (${visibleFolders.size})",
                color = AppColors.Slate400,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(onClick = { showManageFoldersDialog = true }) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = AppColors.Teal400,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "Add / Manage",
                        color = AppColors.Teal400,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                TextButton(onClick = onToggleReorderFolders) {
                    Text(
                        text = if (reorderFoldersMode) "Done" else "Reorder",
                        color = AppColors.Slate300,
                        fontSize = 12.sp,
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
            LazyColumn(modifier = Modifier.fillMaxSize()) {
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

    val activePlaylist = ui.playlists.find { it.id == selectedPlaylistId }
    if (activePlaylist != null) {
        val trackMap = remember(ui.allTracks) { ui.allTracks.associateBy { it.relativeKey } }
        val playlistTracks = remember(activePlaylist.trackKeys, trackMap) {
            activePlaylist.trackKeys.mapNotNull { trackMap[it] }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Playlist Detail Header matching Windows
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppColors.Slate900)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { onSelectPlaylist(null) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AppColors.Slate200)
                    }
                    PlaylistCoverBox(
                        coverFile = viewModel.getCoverFile(activePlaylist.coverFileName),
                        size = 56.dp,
                        cornerRadius = 10.dp,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activePlaylist.name,
                            color = AppColors.Slate100,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (activePlaylist.description.isNotBlank()) {
                            Text(
                                text = activePlaylist.description,
                                color = AppColors.Slate400,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "${playlistTracks.size} songs",
                            color = AppColors.Teal400,
                            fontSize = 11.sp,
                        )
                    }
                }

                // Action buttons row: Play, + Add Music, Edit, Reorder, Delete
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (playlistTracks.isNotEmpty()) {
                        Button(
                            onClick = { viewModel.playTrack(playlistTracks.first(), playlistTracks) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.Teal500,
                                contentColor = AppColors.Slate950,
                            ),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Play", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    OutlinedButton(
                        onClick = { showAddSongsDialog = true },
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = AppColors.Teal400, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Music", color = AppColors.Teal300, fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = { editingPlaylist = activePlaylist },
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = AppColors.Slate300, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit", color = AppColors.Slate200, fontSize = 12.sp)
                    }

                    if (playlistTracks.size > 1) {
                        OutlinedButton(
                            onClick = onToggleReorderSongs,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = if (reorderSongsMode) "Done" else "Reorder",
                                color = AppColors.Teal300,
                                fontSize = 12.sp,
                            )
                        }
                    }

                    IconButton(
                        onClick = { confirmDeletePlaylist = activePlaylist },
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete playlist", tint = AppColors.Rose400)
                    }
                }
            }

            TrackListPane(
                tracks = playlistTracks,
                currentTrackKey = ui.currentTrackKey,
                favourites = ui.favourites,
                reorderMode = reorderSongsMode,
                emptyMessage = "This playlist is empty.\nTap '+ Add Music' above to pick songs.",
                onPlay = { t -> viewModel.playTrack(t, playlistTracks) },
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

    // Playlists overview list
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "PLAYLISTS (${ui.playlists.size})",
                color = AppColors.Slate400,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (ui.playlists.size > 1) {
                    TextButton(onClick = onToggleReorderPlaylists) {
                        Text(
                            text = if (reorderPlaylistsMode) "Done" else "Reorder",
                            color = AppColors.Slate300,
                            fontSize = 12.sp,
                        )
                    }
                }
                OutlinedButton(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = AppColors.Teal400)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New", color = AppColors.Teal300, fontSize = 12.sp)
                }
            }
        }

        if (ui.playlists.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No playlists yet.\nTap '+ New' above or Sync with your Windows PC.",
                    color = AppColors.Slate400,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(ui.playlists, key = { _, p -> p.id }) { idx, pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !reorderPlaylistsMode) { onSelectPlaylist(pl.id) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlaylistCoverBox(
                            coverFile = viewModel.getCoverFile(pl.coverFileName),
                            size = 50.dp,
                            cornerRadius = 8.dp,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pl.name,
                                color = AppColors.Slate100,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (pl.description.isNotBlank()) {
                                    "${pl.trackKeys.size} songs · ${pl.description}"
                                } else {
                                    "${pl.trackKeys.size} songs"
                                },
                                color = AppColors.Slate400,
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
                                    tint = if (idx > 0) AppColors.Teal400 else AppColors.Slate700,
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
                                    tint = if (idx < ui.playlists.lastIndex) AppColors.Teal400 else AppColors.Slate700,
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

