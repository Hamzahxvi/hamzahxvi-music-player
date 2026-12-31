package com.hamzahxvi.musicplayer.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hamzahxvi.musicplayer.data.Mp3Downloader
import com.hamzahxvi.musicplayer.model.AndroidDownloadJob
import com.hamzahxvi.musicplayer.model.DownloadStatus
import com.hamzahxvi.musicplayer.model.Track

@Composable
fun DownloaderScreen(
    viewModel: PlayerViewModel,
    ui: PlayerUiState,
    onPlayTrack: (Track, List<Track>) -> Unit,
    initialSearchQuery: String? = null,
    onInitialSearchConsumed: () -> Unit = {},
) {
    val engineState by viewModel.downloaderEngineState.collectAsState()
    var inputText by remember { mutableStateOf("") }
    var avoidMvLiveCover by remember { mutableStateOf(true) }

    LaunchedEffect(engineState.ready) {
        if (engineState.ready) {
            viewModel.autoUpdateYtDlpEngineSilently()
        }
    }

    LaunchedEffect(initialSearchQuery, engineState.ready) {
        val q = initialSearchQuery?.trim().orEmpty()
        if (q.isNotEmpty()) {
            inputText = q
            if (engineState.ready) {
                viewModel.searchSongsForDownload(q, avoidMvLiveCover)
                onInitialSearchConsumed()
            }
        }
    }

    val downloadedTracks = remember(ui.allTracks) {
        ui.allTracks.filter {
            it.folderName.equals(Mp3Downloader.DEFAULT_DOWNLOAD_FOLDER, ignoreCase = true)
        }
    }
    val otherFolders = remember(ui.allTracks) {
        ui.allTracks.map { it.folderName }
            .distinct()
            .filterNot { it.equals(Mp3Downloader.DEFAULT_DOWNLOAD_FOLDER, ignoreCase = true) }
            .sorted()
    }

    var customFolderMoveTrack by remember { mutableStateOf<Track?>(null) }
    var customFolderName by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Editorial Screen Header
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Song Downloader",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontFamily = EditorialSerif,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                )
                Text(
                    text = when {
                        engineState.initializing -> "Preparing downloader…"
                        engineState.ready -> "Saves to ${Mp3Downloader.DEFAULT_DOWNLOAD_FOLDER}"
                        else -> engineState.error ?: "Downloader unavailable"
                    },
                    color = if (engineState.ready) Color.White.copy(alpha = 0.56f) else AppColors.Rose400,
                    fontSize = 12.sp,
                )
            }
        }

        // Tier-1 Translucent Glass Input Well
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .restingGlassCard(cornerRadius = 22.dp)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            "Type a song name or paste a link…",
                            color = Color.White.copy(alpha = 0.42f),
                            fontSize = 13.sp,
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White.copy(alpha = 0.36f),
                        unfocusedBorderColor = GlassColors.SubtleBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = GlassColors.FieldFill,
                        unfocusedContainerColor = GlassColors.FieldFill,
                        cursorColor = Color.White,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Filter toggle (quality is always best automatically)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { avoidMvLiveCover = !avoidMvLiveCover },
                ) {
                    Checkbox(
                        checked = avoidMvLiveCover,
                        onCheckedChange = { avoidMvLiveCover = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = Color.White,
                            checkmarkColor = Color(0xFF0A0B0E),
                            uncheckedColor = Color.White.copy(alpha = 0.45f),
                        ),
                    )
                    Text(
                        text = "Avoid MV, Concert & Cover",
                        color = Color.White.copy(alpha = 0.80f),
                        fontSize = 12.5.sp,
                    )
                }

                val trimmed = inputText.trim()
                val looksLikeUrl = trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true)
                val canSubmit = engineState.ready && trimmed.isNotEmpty() && !ui.songSearching

                // White Primary Capsule Action
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .pressScale()
                        .clip(CircleShape)
                        .background(if (canSubmit) Color.White else Color.White.copy(alpha = 0.16f))
                        .clickable(enabled = canSubmit) {
                            if (looksLikeUrl) {
                                val lines = trimmed.lines().map { it.trim() }.filter { it.startsWith("http") }.distinct()
                                lines.forEach { link ->
                                    viewModel.startMp3Download(link, link, true)
                                }
                                inputText = ""
                            } else {
                                viewModel.searchSongsForDownload(trimmed, avoidMvLiveCover)
                            }
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val fg = if (canSubmit) Color(0xFF0A0B0E) else Color.White.copy(alpha = 0.45f)
                    if (ui.songSearching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = fg,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Searching clean audio…", color = fg, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    } else {
                        Icon(
                            imageVector = if (looksLikeUrl) Icons.Default.Download else Icons.Default.Search,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (looksLikeUrl) "Download Song" else "Find & Download Song",
                            color = fg,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                    }
                }

                if (ui.songSearchError != null) {
                    Text(
                        text = ui.songSearchError,
                        color = AppColors.Rose400,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        // Active Download Queue
        if (ui.downloadJobs.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "DOWNLOAD QUEUE (${ui.downloadJobs.size})",
                        color = Color.White.copy(alpha = 0.50f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp,
                    )
                    Box(
                        modifier = Modifier
                            .pressScale()
                            .frostedPill(active = false)
                            .clickable { viewModel.clearFinishedDownloads() }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text("Clear finished", color = Color.White.copy(alpha = 0.80f), fontSize = 11.sp)
                    }
                }
            }

            items(ui.downloadJobs, key = { it.id }) { job ->
                DownloadJobCard(job = job)
            }
        }

        // Downloaded Songs with "Move to..." folder selector
        item {
            Text(
                text = "DOWNLOADED SONGS (${downloadedTracks.size})",
                color = Color.White.copy(alpha = 0.50f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp),
            )
        }

        if (downloadedTracks.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .restingGlassCard(cornerRadius = 18.dp)
                        .padding(18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Songs you download appear here automatically and can be moved to any folder.",
                        color = Color.White.copy(alpha = 0.52f),
                        fontSize = 12.sp,
                    )
                }
            }
        } else {
            items(downloadedTracks, key = { it.relativeKey }) { track ->
                DownloadedTrackRow(
                    track = track,
                    otherFolders = otherFolders,
                    onPlay = { onPlayTrack(track, downloadedTracks) },
                    onMoveToFolder = { folder -> viewModel.moveTrackToFolder(track, folder) },
                    onMoveToNewFolder = {
                        customFolderMoveTrack = track
                        customFolderName = ""
                    },
                )
            }
        }

        // Generous bottom clearance so content glides smoothly behind the blurred Mini Player & Bottom Dock
        item { Spacer(modifier = Modifier.height(168.dp)) }
    }

    // Confirmation Dialog when searching by Song Name (Clear Liquid Glass Tier 2)
    val searchRes = ui.songSearchResult
    if (searchRes != null && searchRes.candidates.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = viewModel::dismissSongSearchResult,
            modifier = Modifier.frostedGlass(
                cornerRadius = 26.dp,
                fillColor = GlassColors.ModalFill,
                elevated = true,
            ),
            containerColor = Color.Transparent,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Select Song to Download",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontFamily = EditorialSerif,
                        fontWeight = FontWeight.Bold,
                    )
                    if (searchRes.filteredOutCount > 0) {
                        Text(
                            text = "Filtered out ${searchRes.filteredOutCount} MV / Concert / Cover results",
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 11.5.sp,
                        )
                    }
                }
            },
            text = {
                LazyColumn(
                    modifier = Modifier.height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(searchRes.candidates.take(6), key = { it.id }) { cand ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .restingGlassCard(
                                    cornerRadius = 16.dp,
                                    fillColor = if (cand.isOfficialTopic) GlassColors.ActivePillFill else GlassColors.FieldFill,
                                )
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = cand.title,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = cand.channel,
                                    color = Color.White.copy(alpha = 0.60f),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (cand.durationSecs > 0) {
                                    Text(
                                        text = formatDuration(cand.durationSecs * 1000L),
                                        color = Color.White.copy(alpha = 0.45f),
                                        fontSize = 11.sp,
                                    )
                                }
                                if (cand.isOfficialTopic) {
                                    Box(
                                        modifier = Modifier
                                            .frostedCapsule(fillColor = GlassColors.ActivePillFill, borderColor = GlassColors.SubtleBorder)
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = "OFFICIAL",
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.6.sp,
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(36.dp)
                                    .pressScale()
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .clickable {
                                        viewModel.startMp3Download(cand.url, cand.title, true)
                                        viewModel.dismissSongSearchResult()
                                        inputText = ""
                                    },
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "Download Song",
                                    tint = Color(0xFF0A0B0E),
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Download Song",
                                    color = Color(0xFF0A0B0E),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissSongSearchResult) {
                    Text("Cancel", color = Color.White.copy(alpha = 0.72f))
                }
            },
        )
    }

    // Move to new folder dialog (Clear Liquid Glass Tier 2)
    val movingTrack = customFolderMoveTrack
    if (movingTrack != null) {
        AlertDialog(
            onDismissRequest = { customFolderMoveTrack = null },
            modifier = Modifier.frostedGlass(
                cornerRadius = 24.dp,
                fillColor = GlassColors.ModalFill,
                elevated = true,
            ),
            containerColor = Color.Transparent,
            title = {
                Text(
                    text = "Move to New Folder",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontFamily = EditorialSerif,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                OutlinedTextField(
                    value = customFolderName,
                    onValueChange = { customFolderName = it },
                    placeholder = { Text("Folder name (e.g. Japanese)", color = Color.White.copy(alpha = 0.42f)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White.copy(alpha = 0.36f),
                        unfocusedBorderColor = GlassColors.SubtleBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = GlassColors.FieldFill,
                        unfocusedContainerColor = GlassColors.FieldFill,
                        cursorColor = Color.White,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (customFolderName.isNotBlank()) {
                            viewModel.moveTrackToFolder(movingTrack, customFolderName.trim())
                            customFolderMoveTrack = null
                        }
                    },
                ) {
                    Text("Move", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { customFolderMoveTrack = null }) {
                    Text("Cancel", color = Color.White.copy(alpha = 0.65f))
                }
            },
        )
    }
}

@Composable
private fun DownloadJobCard(job: AndroidDownloadJob) {
    val animatedProgress by animateFloatAsState(
        targetValue = job.progress.coerceIn(0f, 1f),
        animationSpec = tween(220),
        label = "dlProgress",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .restingGlassCard(cornerRadius = 18.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = job.title,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            when (job.status) {
                DownloadStatus.COMPLETED -> Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )

                DownloadStatus.FAILED -> Icon(
                    Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = AppColors.Rose400,
                    modifier = Modifier.size(16.dp),
                )

                else -> Text(
                    text = "${(animatedProgress * 100).toInt()}%",
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        if (job.status == DownloadStatus.DOWNLOADING || job.status == DownloadStatus.CONVERTING) {
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.14f),
            )
        }

        Text(
            text = job.error ?: job.detail,
            color = if (job.status == DownloadStatus.FAILED) AppColors.Rose400 else Color.White.copy(alpha = 0.56f),
            fontSize = 11.5.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DownloadedTrackRow(
    track: Track,
    otherFolders: List<String>,
    onPlay: () -> Unit,
    onMoveToFolder: (String) -> Unit,
    onMoveToNewFolder: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale()
            .restingGlassCard(cornerRadius = 18.dp)
            .clickable(onClick = onPlay)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArtBox(contentUri = track.contentUri, size = 44.dp, cornerRadius = 10.dp, maxDecodePx = 128)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${track.artist} · ${formatDuration(track.durationMs)}",
                color = Color.White.copy(alpha = 0.56f),
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box {
            Row(
                modifier = Modifier
                    .pressScale()
                    .frostedPill(active = false)
                    .clickable { menuExpanded = true }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.DriveFileMove,
                    contentDescription = "Move to folder",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(14.dp),
                )
                Text("Move", color = Color.White.copy(alpha = 0.90f), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = GlassColors.ModalFill,
            ) {
                for (folder in otherFolders) {
                    DropdownMenuItem(
                        text = { Text(folder, color = Color.White, fontSize = 13.sp) },
                        onClick = {
                            menuExpanded = false
                            onMoveToFolder(folder)
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("+ New Folder…", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                    onClick = {
                        menuExpanded = false
                        onMoveToNewFolder()
                    },
                )
            }
        }
    }
}
