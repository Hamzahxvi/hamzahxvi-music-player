package com.hamzahxvi.musicplayer.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    FAVOURITES("Favourites"),
    FOLDERS("Folders"),
    PLAYLISTS("Playlists"),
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
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    var showNowPlaying by remember { mutableStateOf(false) }

    val currentTrack = remember(ui.tracks, ui.currentTrackKey) {
        ui.tracks.find { it.relativeKey == ui.currentTrackKey }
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
            onClose = { showNowPlaying = false },
            onTogglePlayPause = viewModel::togglePlayPause,
            onPrevious = viewModel::previousTrack,
            onNext = viewModel::nextTrack,
            onSeek = viewModel::seekTo,
            onToggleShuffle = viewModel::toggleShuffle,
            onCycleRepeat = viewModel::cycleRepeatMode,
            onToggleFavourite = { viewModel.toggleFavourite(currentTrack.relativeKey) },
        )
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
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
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
                    IconButton(onClick = viewModel::scanLibrary) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Rescan library",
                            tint = AppColors.Slate300,
                        )
                    }
                }

                if (activeTab == BottomTab.SONGS || activeTab == BottomTab.FAVOURITES) {
                    Spacer(modifier = Modifier.height(10.dp))
                    SearchAndSortBar(
                        query = ui.searchQuery,
                        onQueryChange = viewModel::setSearchQuery,
                        sortMode = ui.sortMode,
                        onSelectSort = viewModel::setSortMode,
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
                        BottomTab.FAVOURITES to Icons.Default.Favorite,
                        BottomTab.FOLDERS to Icons.Default.Folder,
                        BottomTab.PLAYLISTS to Icons.Default.QueueMusic,
                        BottomTab.SYNC to Icons.Default.Sync,
                    )
                    for ((tab, icon) in items) {
                        NavigationBarItem(
                            selected = activeTab == tab,
                            onClick = {
                                activeTab = tab
                                selectedFolder = null
                                selectedPlaylistId = null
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
            if (!hasAudioPermission) {
                PermissionPrompt(onRequestPermission = onRequestPermission)
            } else {
                when (activeTab) {
                    BottomTab.SONGS -> {
                        val tracks = remember(ui.tracks, ui.searchQuery, ui.sortMode, ui.customOrderIndex) {
                            viewModel.sortedTracks(ui.tracks)
                        }
                        TrackListPane(
                            tracks = tracks,
                            currentTrackKey = ui.currentTrackKey,
                            favourites = ui.favourites,
                            emptyMessage = if (ui.isScanning) "Scanning audio files..." else "No audio files found on device.\nSync your Music folder via Syncthing or Google Drive.",
                            onPlay = { t -> viewModel.playTrack(t, tracks) },
                            onToggleFavourite = viewModel::toggleFavourite,
                        )
                    }

                    BottomTab.FAVOURITES -> {
                        val favTracks = remember(ui.tracks, ui.favourites, ui.searchQuery, ui.sortMode, ui.customOrderIndex) {
                            viewModel.sortedTracks(ui.tracks.filter { it.relativeKey in ui.favourites })
                        }
                        TrackListPane(
                            tracks = favTracks,
                            currentTrackKey = ui.currentTrackKey,
                            favourites = ui.favourites,
                            emptyMessage = "No favourite songs yet.\nTap the heart icon on any song or import hamzahxvi-sync.json.",
                            onPlay = { t -> viewModel.playTrack(t, favTracks) },
                            onToggleFavourite = viewModel::toggleFavourite,
                        )
                    }

                    BottomTab.FOLDERS -> {
                        FoldersScreen(
                            tracks = ui.tracks,
                            selectedFolder = selectedFolder,
                            onSelectFolder = { selectedFolder = it },
                            currentTrackKey = ui.currentTrackKey,
                            favourites = ui.favourites,
                            viewModel = viewModel,
                        )
                    }

                    BottomTab.PLAYLISTS -> {
                        PlaylistsScreen(
                            playlists = ui.playlists,
                            allTracks = ui.tracks,
                            selectedPlaylistId = selectedPlaylistId,
                            onSelectPlaylist = { selectedPlaylistId = it },
                            currentTrackKey = ui.currentTrackKey,
                            favourites = ui.favourites,
                            viewModel = viewModel,
                        )
                    }

                    BottomTab.SYNC -> {
                        SyncScreen(
                            viewModel = viewModel,
                            syncMessage = ui.syncMessage,
                            syncIsError = ui.syncIsError,
                            trackCount = ui.tracks.size,
                            playlistCount = ui.playlists.size,
                            favouriteCount = ui.favourites.size,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchAndSortBar(
    query: String,
    onQueryChange: (String) -> Unit,
    sortMode: SortMode,
    onSelectSort: (SortMode) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Search title, artist, album...", color = AppColors.Slate500, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AppColors.Slate500, modifier = Modifier.size(18.dp)) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear", tint = AppColors.Slate400, modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = AppColors.Slate900,
                unfocusedContainerColor = AppColors.Slate900,
                focusedBorderColor = AppColors.Teal500,
                unfocusedBorderColor = AppColors.Slate800,
                focusedTextColor = AppColors.Slate100,
                unfocusedTextColor = AppColors.Slate100,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (mode in SortMode.entries) {
                val active = sortMode == mode
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) AppColors.Teal500.copy(alpha = 0.16f) else AppColors.Slate900)
                        .border(
                            1.dp,
                            if (active) AppColors.Teal500.copy(alpha = 0.45f) else AppColors.Slate800,
                            RoundedCornerShape(8.dp),
                        )
                        .clickable { onSelectSort(mode) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = mode.label,
                        color = if (active) AppColors.Teal300 else AppColors.Slate400,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    )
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
) {
    if (tracks.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = emptyMessage, color = AppColors.Slate500, fontSize = 13.sp, lineHeight = 20.sp)
        }
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(tracks, key = { it.id }) { track ->
            TrackRow(
                track = track,
                isCurrent = track.relativeKey == currentTrackKey,
                isFavourite = track.relativeKey in favourites,
                onPlay = { onPlay(track) },
                onToggleFavourite = { onToggleFavourite(track.relativeKey) },
            )
            HorizontalDivider(color = AppColors.Slate900, thickness = 1.dp)
        }
    }
}

@Composable
private fun FoldersScreen(
    tracks: List<Track>,
    selectedFolder: String?,
    onSelectFolder: (String?) -> Unit,
    currentTrackKey: String?,
    favourites: Set<String>,
    viewModel: PlayerViewModel,
) {
    if (selectedFolder != null) {
        val folderTracks = remember(tracks, selectedFolder) {
            viewModel.sortedTracks(tracks.filter { it.folderName == selectedFolder })
        }
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppColors.Slate900)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { onSelectFolder(null) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AppColors.Slate200)
                }
                Text(
                    text = "$selectedFolder (${folderTracks.size})",
                    color = AppColors.Slate100,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            TrackListPane(
                tracks = folderTracks,
                currentTrackKey = currentTrackKey,
                favourites = favourites,
                emptyMessage = "No tracks in this folder.",
                onPlay = { t -> viewModel.playTrack(t, folderTracks) },
                onToggleFavourite = viewModel::toggleFavourite,
            )
        }
        return
    }

    val grouped = remember(tracks) {
        tracks.groupBy { it.folderName }.entries.sortedBy { it.key.lowercase() }
    }
    if (grouped.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No music folders detected yet.", color = AppColors.Slate500, fontSize = 13.sp)
        }
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(grouped, key = { it.key }) { (folder, list) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectFolder(folder) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Folder, contentDescription = null, tint = AppColors.Teal400, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = folder,
                    color = AppColors.Slate100,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(text = "${list.size} songs", color = AppColors.Slate500, fontSize = 12.sp)
            }
            HorizontalDivider(color = AppColors.Slate900, thickness = 1.dp)
        }
    }
}

@Composable
private fun PlaylistsScreen(
    playlists: List<Playlist>,
    allTracks: List<Track>,
    selectedPlaylistId: String?,
    onSelectPlaylist: (String?) -> Unit,
    currentTrackKey: String?,
    favourites: Set<String>,
    viewModel: PlayerViewModel,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlName by remember { mutableStateOf("") }
    var newPlDesc by remember { mutableStateOf("") }
    var showAddTracksDialog by remember { mutableStateOf(false) }
    var confirmDeletePl by remember { mutableStateOf<Playlist?>(null) }

    val selectedPl = playlists.find { it.id == selectedPlaylistId }
    if (selectedPl != null) {
        val byKey = remember(allTracks) { allTracks.associateBy { it.relativeKey } }
        val plTracks = remember(selectedPl.trackKeys, byKey) {
            selectedPl.trackKeys.mapNotNull { byKey[it] }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Playlist Header with cover picture & description
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppColors.Slate900)
                    .padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onSelectPlaylist(null) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AppColors.Slate200)
                    }
                    PlaylistCoverBox(coverFile = viewModel.getCoverFile(selectedPl.coverFileName), size = 60.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(selectedPl.name, color = AppColors.Slate100, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (selectedPl.description.isNotBlank()) {
                            Text(selectedPl.description, color = AppColors.Slate400, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Text("${plTracks.size} tracks", color = AppColors.Teal400, fontSize = 11.sp)
                    }
                    IconButton(onClick = { confirmDeletePl = selectedPl }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete playlist", tint = AppColors.Rose400, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { plTracks.firstOrNull()?.let { viewModel.playTrack(it, plTracks) } },
                        enabled = plTracks.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Teal500, contentColor = AppColors.Slate950),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Play", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(onClick = { showAddTracksDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = AppColors.Teal400, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Music", color = AppColors.Teal300, fontSize = 12.sp)
                    }
                }
            }

            TrackListPane(
                tracks = plTracks,
                currentTrackKey = currentTrackKey,
                favourites = favourites,
                emptyMessage = "No songs in this playlist yet.\nTap Add Music above or import hamzahxvi-sync.json.",
                onPlay = { t -> viewModel.playTrack(t, plTracks) },
                onToggleFavourite = viewModel::toggleFavourite,
            )
        }

        if (showAddTracksDialog) {
            AlertDialog(
                onDismissRequest = { showAddTracksDialog = false },
                containerColor = AppColors.Slate900,
                title = { Text("Add Music to ${selectedPl.name}", color = AppColors.Slate100, fontSize = 15.sp) },
                text = {
                    LazyColumn(modifier = Modifier.height(340.dp)) {
                        items(allTracks, key = { it.id }) { t ->
                            val already = t.relativeKey in selectedPl.trackKeys
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !already) {
                                        viewModel.addTrackToPlaylist(selectedPl.id, t.relativeKey)
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.title, color = if (already) AppColors.Slate500 else AppColors.Slate100, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(t.artist, color = AppColors.Slate400, fontSize = 11.sp, maxLines = 1)
                                }
                                Text(
                                    text = if (already) "Added" else "+ Add",
                                    color = if (already) AppColors.Slate500 else AppColors.Teal400,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAddTracksDialog = false }) {
                        Text("Done", color = AppColors.Teal400)
                    }
                },
            )
        }

        confirmDeletePl?.let { target ->
            AlertDialog(
                onDismissRequest = { confirmDeletePl = null },
                containerColor = AppColors.Slate900,
                title = { Text("Delete Playlist?", color = AppColors.Slate100) },
                text = { Text("Delete \"${target.name}\"? Your audio files will not be deleted.", color = AppColors.Slate400, fontSize = 13.sp) },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.deletePlaylist(target.id)
                        confirmDeletePl = null
                        onSelectPlaylist(null)
                    }) {
                        Text("Delete", color = AppColors.Rose400)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDeletePl = null }) {
                        Text("Cancel", color = AppColors.Slate300)
                    }
                },
            )
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Playlists (${playlists.size})", color = AppColors.Slate300, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { showCreateDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = null, tint = AppColors.Teal400, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("New Playlist", color = AppColors.Teal400, fontSize = 12.sp)
            }
        }
        if (playlists.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "No playlists yet.\nCreate one or import hamzahxvi-sync.json from the Sync tab.",
                    color = AppColors.Slate500,
                    fontSize = 13.sp,
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(playlists, key = { it.id }) { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectPlaylist(pl.id) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlaylistCoverBox(coverFile = viewModel.getCoverFile(pl.coverFileName), size = 50.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pl.name, color = AppColors.Slate100, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (pl.description.isNotBlank()) {
                                Text(pl.description, color = AppColors.Slate400, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("${pl.trackKeys.size} tracks", color = AppColors.Slate500, fontSize = 11.sp)
                        }
                    }
                    HorizontalDivider(color = AppColors.Slate900, thickness = 1.dp)
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = AppColors.Slate900,
            title = { Text("New Playlist", color = AppColors.Slate100) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newPlName,
                        onValueChange = { newPlName = it },
                        label = { Text("Name") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = newPlDesc,
                        onValueChange = { newPlDesc = it },
                        label = { Text("Description (optional)") },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newPlName.isNotBlank()) {
                        viewModel.createPlaylist(newPlName, newPlDesc)
                        newPlName = ""
                        newPlDesc = ""
                        showCreateDialog = false
                    }
                }) {
                    Text("Create", color = AppColors.Teal400)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = AppColors.Slate400)
                }
            },
        )
    }
}

@Composable
private fun SyncScreen(
    viewModel: PlayerViewModel,
    syncMessage: String?,
    syncIsError: Boolean,
    trackCount: Int,
    playlistCount: Int,
    favouriteCount: Int,
) {
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.importSyncFileUri(uri)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportSyncFileUri(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(AppColors.Slate900)
                .border(1.dp, AppColors.Slate800, RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Windows ↔ Android Portable Sync",
                color = AppColors.Slate100,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "All songs play 100% offline even when your Windows PC is turned off. " +
                    "Sync your Music folder using Syncthing, Google Drive, or OneDrive — your cover art and multi-language lyrics are embedded inside each MP3 automatically.",
                color = AppColors.Slate400,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
            Text(
                text = "On this phone: $trackCount tracks · $playlistCount playlists · $favouriteCount favourites",
                color = AppColors.Teal400,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Teal500, contentColor = AppColors.Slate950),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Import hamzahxvi-sync.json", fontWeight = FontWeight.SemiBold)
            }

            OutlinedButton(
                onClick = { exportLauncher.launch("hamzahxvi-sync.json") },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Upload, contentDescription = null, tint = AppColors.Teal400, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Export Sync File to Send to Windows", color = AppColors.Teal300)
            }

            OutlinedButton(
                onClick = viewModel::scanLibrary,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = AppColors.Slate300, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Rescan Device Music Files", color = AppColors.Slate200)
            }
        }

        if (syncMessage != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (syncIsError) AppColors.Rose400.copy(alpha = 0.14f) else AppColors.Teal500.copy(alpha = 0.14f))
                    .border(
                        1.dp,
                        if (syncIsError) AppColors.Rose400.copy(alpha = 0.4f) else AppColors.Teal500.copy(alpha = 0.4f),
                        RoundedCornerShape(10.dp),
                    )
                    .padding(12.dp),
            ) {
                Text(
                    text = syncMessage,
                    color = if (syncIsError) AppColors.Rose400 else AppColors.Teal300,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(AppColors.Slate900)
                .border(1.dp, AppColors.Slate800, RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Quick Setup with Syncthing (Free, No Cloud)", color = AppColors.Slate200, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("1. Install Syncthing on Windows and Android and pair both devices.", color = AppColors.Slate400, fontSize = 12.sp)
            Text("2. Share your Windows Music folder to Android's Music folder.", color = AppColors.Slate400, fontSize = 12.sp)
            Text("3. On Windows, click the Sync icon → Export Sync File into your Music folder.", color = AppColors.Slate400, fontSize = 12.sp)
            Text("4. On Android, tap Rescan Device Music Files, then Import hamzahxvi-sync.json.", color = AppColors.Slate400, fontSize = 12.sp)
        }
    }
}

@Composable
private fun PermissionPrompt(onRequestPermission: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = AppColors.Teal400, modifier = Modifier.size(56.dp))
        Spacer(modifier = Modifier.height(16.dp))
        Text("Audio Permission Needed", color = AppColors.Slate100, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "Allow access to your local music files so hamzahxvi music player can scan and play your offline MP3/FLAC songs.",
            color = AppColors.Slate400,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onRequestPermission,
            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Teal500, contentColor = AppColors.Slate950),
        ) {
            Text("Allow Audio Access", fontWeight = FontWeight.SemiBold)
        }
    }
}
