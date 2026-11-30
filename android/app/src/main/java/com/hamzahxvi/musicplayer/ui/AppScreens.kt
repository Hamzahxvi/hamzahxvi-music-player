package com.hamzahxvi.musicplayer.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hamzahxvi.musicplayer.model.Playlist
import com.hamzahxvi.musicplayer.model.SortMode
import com.hamzahxvi.musicplayer.model.Track

private enum class BottomTab(val label: String) {
    SONGS("Songs"),
    FOLDERS("Folders"),
    PLAYLISTS("Playlists"),
    DOWNLOAD("Download"),
    SYNC("Sync"),
}

@Composable
fun HamzahxviApp(
    viewModel: PlayerViewModel,
    hasAudioPermission: Boolean,
    onRequestPermission: () -> Unit,
) {
    val ui by viewModel.ui.collectAsState()
    var activeTab by remember { mutableStateOf(BottomTab.SONGS) }
    var favouritesOnly by remember { mutableStateOf(false) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var editingTrack by remember { mutableStateOf<Track?>(null) }
    var editingTrackLyrics by remember { mutableStateOf<List<LyricEntry>>(emptyList()) }
    var reorderSongsMode by remember { mutableStateOf(false) }
    var reorderFoldersMode by remember { mutableStateOf(false) }
    var reorderPlaylistsMode by remember { mutableStateOf(false) }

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
    val canNavigateBack = editingTrack != null ||
        showNowPlaying ||
        selectedFolder != null ||
        selectedPlaylistId != null ||
        reorderSongsMode ||
        reorderFoldersMode ||
        reorderPlaylistsMode ||
        ui.searchQuery.isNotEmpty() ||
        favouritesOnly ||
        activeTab != BottomTab.SONGS

    BackHandler(enabled = canNavigateBack) {
        when {
            editingTrack != null -> editingTrack = null
            showNowPlaying -> showNowPlaying = false
            reorderSongsMode -> reorderSongsMode = false
            reorderFoldersMode -> reorderFoldersMode = false
            reorderPlaylistsMode -> reorderPlaylistsMode = false
            selectedFolder != null -> selectedFolder = null
            selectedPlaylistId != null -> selectedPlaylistId = null
            ui.searchQuery.isNotEmpty() -> viewModel.setSearchQuery("")
            favouritesOnly -> favouritesOnly = false
            activeTab != BottomTab.SONGS -> activeTab = BottomTab.SONGS
        }
    }

    if (showNowPlaying && currentTrack != null) {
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
        )
        editingTrack?.let { editT ->
            EditTrackDetailsDialog(
                track = editT,
                initialLyrics = editingTrackLyrics,
                onDismiss = { editingTrack = null },
                onSave = { title, artist, album, coverUri, removeCover, lyrics ->
                    viewModel.saveTrackDetails(
                        relativeKey = editT.relativeKey,
                        title = title,
                        artist = artist,
                        album = album,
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

    Scaffold(
        containerColor = AppColors.Slate950,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppColors.Slate950)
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
                                text = "hamzahxvi",
                                color = AppColors.Slate100,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "MUSIC PLAYER · ${ui.tracks.size} tracks",
                                color = AppColors.Teal400,
                                fontSize = 10.sp,
                                letterSpacing = 1.2.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    IconButton(onClick = { viewModel.scanLibrary(triggerSystemScan = true) }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Rescan library",
                            tint = AppColors.Slate300,
                        )
                    }
                }

                if (activeTab == BottomTab.SONGS) {
                    Spacer(modifier = Modifier.height(8.dp))
                    SearchAndSortBar(
                        query = ui.searchQuery,
                        onQueryChange = viewModel::setSearchQuery,
                        sortMode = ui.sortMode,
                        onSelectSort = { mode ->
                            viewModel.setSortMode(mode)
                            if (mode != SortMode.CUSTOM) reorderSongsMode = false
                        },
                        favouritesOnly = favouritesOnly,
                        favouritesCount = ui.tracks.count { it.relativeKey in ui.favourites },
                        onToggleFavouritesOnly = { favouritesOnly = it },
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
            Column(modifier = Modifier.navigationBarsPadding()) {
                if (currentTrack != null) {
                    MiniPlayerBar(
                        track = currentTrack,
                        isPlaying = ui.isPlaying,
                        positionMs = ui.positionMs,
                        durationMs = ui.durationMs,
                        onClick = { showNowPlaying = true },
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onNext = viewModel::nextTrack,
                    )
                }
                HorizontalDivider(color = AppColors.Slate800, thickness = 1.dp)
                NavigationBar(
                    containerColor = AppColors.Slate900,
                    tonalElevation = 0.dp,
                ) {
                    val items = listOf(
                        BottomTab.SONGS to Icons.Default.LibraryMusic,
                        BottomTab.FOLDERS to Icons.Default.Folder,
                        BottomTab.PLAYLISTS to Icons.AutoMirrored.Filled.QueueMusic,
                        BottomTab.DOWNLOAD to Icons.Default.Download,
                        BottomTab.SYNC to Icons.Default.Sync,
                    )
                    for ((tab, icon) in items) {
                        NavigationBarItem(
                            selected = activeTab == tab,
                            onClick = {
                                activeTab = tab
                                selectedFolder = null
                                selectedPlaylistId = null
                                reorderSongsMode = false
                                reorderFoldersMode = false
                                reorderPlaylistsMode = false
                            },
                            icon = { Icon(icon, contentDescription = tab.label, modifier = Modifier.size(20.dp)) },
                            label = { Text(tab.label, fontSize = 10.sp, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = AppColors.Teal400,
                                selectedTextColor = AppColors.Teal400,
                                unselectedIconColor = AppColors.Slate500,
                                unselectedTextColor = AppColors.Slate500,
                                indicatorColor = AppColors.Teal500.copy(alpha = 0.15f),
                            ),
                        )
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
                when (activeTab) {
                    BottomTab.SONGS -> {
                        val baseTracks = remember(ui.tracks, favouritesOnly, ui.favourites) {
                            if (favouritesOnly) {
                                ui.tracks.filter { it.relativeKey in ui.favourites }
                            } else {
                                ui.tracks
                            }
                        }
                        val tracks = remember(baseTracks, ui.searchQuery, ui.sortMode, ui.customOrderIndex) {
                            viewModel.sortedTracks(baseTracks)
                        }
                        TrackListPane(
                            tracks = tracks,
                            currentTrackKey = ui.currentTrackKey,
                            favourites = ui.favourites,
                            reorderMode = reorderSongsMode && ui.searchQuery.isBlank(),
                            emptyMessage = when {
                                ui.isScanning -> "Scanning music files..."
                                favouritesOnly -> "No favourite songs yet.\nTap the heart icon on any song."
                                else -> "No music files found.\nUse the Download tab or Sync with your Windows PC!"
                            },
                            onPlay = { t -> viewModel.playTrack(t, tracks) },
                            onToggleFavourite = viewModel::toggleFavourite,
                            onEditTrack = { t -> editingTrack = t },
                            onMoveUp = { t -> viewModel.moveTrackCustomOrder(t.relativeKey, -1, tracks) },
                            onMoveDown = { t -> viewModel.moveTrackCustomOrder(t.relativeKey, +1, tracks) },
                        )
                    }

                    BottomTab.FOLDERS -> {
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
                            onEditTrack = { t -> editingTrack = t },
                        )
                    }

                    BottomTab.PLAYLISTS -> {
                        PlaylistsScreen(
                            viewModel = viewModel,
                            ui = ui,
                            selectedPlaylistId = selectedPlaylistId,
                            onSelectPlaylist = { selectedPlaylistId = it },
                            reorderPlaylistsMode = reorderPlaylistsMode,
                            onToggleReorderPlaylists = { reorderPlaylistsMode = !reorderPlaylistsMode },
                            reorderSongsMode = reorderSongsMode,
                            onToggleReorderSongs = { reorderSongsMode = !reorderSongsMode },
                            onEditTrack = { t -> editingTrack = t },
                        )
                    }

                    BottomTab.DOWNLOAD -> {
                        DownloaderScreen(
                            viewModel = viewModel,
                            ui = ui,
                            onPlayTrack = { track, queue -> viewModel.playTrack(track, queue) },
                        )
                    }

                    BottomTab.SYNC -> {
                        SyncScreen(viewModel = viewModel, ui = ui)
                    }
                }
            }
        }
    }
    editingTrack?.let { editT ->
        EditTrackDetailsDialog(
            track = editT,
            initialLyrics = editingTrackLyrics,
            onDismiss = { editingTrack = null },
            onSave = { title, artist, album, coverUri, removeCover, lyrics ->
                viewModel.saveTrackDetails(
                    relativeKey = editT.relativeKey,
                    title = title,
                    artist = artist,
                    album = album,
                    newCoverUri = coverUri,
                    removeCover = removeCover,
                    lyrics = lyrics,
                )
                editingTrack = null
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
            text = "hamzahxvi music player needs permission to read audio files stored on your phone so you can play everything offline.",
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
    favouritesOnly: Boolean,
    favouritesCount: Int,
    onToggleFavouritesOnly: (Boolean) -> Unit,
    reorderMode: Boolean,
    onToggleReorderMode: () -> Unit,
) {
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
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // All / Favourites quick toggle
            ChipPill(
                label = "♥ Favs ($favouritesCount)",
                selected = favouritesOnly,
                onClick = { onToggleFavouritesOnly(!favouritesOnly) },
            )

            // Sort pills
            for (mode in SortMode.entries) {
                ChipPill(
                    label = mode.label,
                    selected = sortMode == mode && !reorderMode,
                    onClick = { onSelectSort(mode) },
                )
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
private fun ChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) AppColors.Teal500.copy(alpha = 0.2f) else AppColors.Slate900)
            .border(
                1.dp,
                if (selected) AppColors.Teal500.copy(alpha = 0.55f) else AppColors.Slate800,
                RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            color = if (selected) AppColors.Teal300 else AppColors.Slate400,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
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
    onEditTrack: ((Track) -> Unit)? = null,
    reorderMode: Boolean = false,
    onMoveUp: ((Track) -> Unit)? = null,
    onMoveDown: ((Track) -> Unit)? = null,
    onRemoveFromPlaylist: ((Track) -> Unit)? = null,
) {
    if (tracks.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = emptyMessage,
                color = AppColors.Slate400,
                fontSize = 13.sp,
                lineHeight = 20.sp,
            )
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
                onEditTrack = onEditTrack?.let { { it(track) } },
                reorderMode = reorderMode,
                canMoveUp = idx > 0,
                canMoveDown = idx < tracks.lastIndex,
                onMoveUp = onMoveUp?.let { { it(track) } },
                onMoveDown = onMoveDown?.let { { it(track) } },
                onRemoveFromPlaylist = onRemoveFromPlaylist?.let { { it(track) } },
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
    onEditTrack: (Track) -> Unit,
) {
    if (selectedFolder != null) {
        val folderTracks = remember(ui.allTracks, selectedFolder, ui.sortMode, ui.customOrderIndex, ui.searchQuery) {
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
                onEditTrack = onEditTrack,
                onMoveUp = { t -> viewModel.moveTrackCustomOrder(t.relativeKey, -1, folderTracks) },
                onMoveDown = { t -> viewModel.moveTrackCustomOrder(t.relativeKey, +1, folderTracks) },
            )
        }
        return
    }

    val folders = remember(ui.allTracks, ui.folderOrder) { viewModel.orderedFolders() }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "FOLDERS (${folders.size})",
                color = AppColors.Slate400,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
            )
            TextButton(onClick = onToggleReorderFolders) {
                Text(
                    text = if (reorderFoldersMode) "Done" else "Reorder Folders",
                    color = AppColors.Teal400,
                    fontSize = 12.sp,
                )
            }
        }

        if (folders.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No music folders found yet.", color = AppColors.Slate400, fontSize = 13.sp)
            }
            return
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            itemsIndexed(folders, key = { _, (name, _) -> name }) { idx, (name, count) ->
                val isHidden = name in ui.hiddenFolders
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
                            tint = if (isHidden) AppColors.Slate500 else AppColors.Teal400,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = name,
                            color = if (isHidden) AppColors.Slate500 else AppColors.Slate100,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = if (isHidden) "$count songs · Hidden from Songs tab" else "$count songs",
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
                            enabled = idx < folders.lastIndex,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                Icons.Default.ArrowDownward,
                                contentDescription = "Move down",
                                tint = if (idx < folders.lastIndex) AppColors.Teal400 else AppColors.Slate700,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        IconButton(onClick = { viewModel.toggleFolderHidden(name) }) {
                            Icon(
                                imageVector = if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (isHidden) "Show folder in Songs" else "Hide folder from Songs",
                                tint = if (isHidden) AppColors.Rose400 else AppColors.Slate500,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
                HorizontalDivider(color = AppColors.Slate900)
            }
        }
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
    onEditTrack: (Track) -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var showAddSongsDialog by remember { mutableStateOf(false) }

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
                        onClick = {
                            viewModel.deletePlaylist(activePlaylist.id)
                            onSelectPlaylist(null)
                        },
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
                onEditTrack = onEditTrack,
                onMoveUp = { t -> viewModel.moveTrackInPlaylist(activePlaylist.id, t.relativeKey, -1) },
                onMoveDown = { t -> viewModel.moveTrackInPlaylist(activePlaylist.id, t.relativeKey, +1) },
                onRemoveFromPlaylist = { t -> viewModel.removeTrackFromPlaylist(activePlaylist.id, t.relativeKey) },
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
    var removeCover by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri != null) {
            pickedCoverUri = uri
            removeCover = false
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
