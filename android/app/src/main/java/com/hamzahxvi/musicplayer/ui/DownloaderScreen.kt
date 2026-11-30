package com.hamzahxvi.musicplayer.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.hamzahxvi.musicplayer.data.Mp3Downloader
import com.hamzahxvi.musicplayer.model.AndroidDownloadJob
import com.hamzahxvi.musicplayer.model.DownloadStatus
import com.hamzahxvi.musicplayer.model.Track

@Composable
fun DownloaderScreen(
    viewModel: PlayerViewModel,
    ui: PlayerUiState,
    onPlayTrack: (Track, List<Track>) -> Unit,
) {
    val engineState by viewModel.downloaderEngineState.collectAsState()
    var inputText by remember { mutableStateOf("") }
    var avoidMvLiveCover by remember { mutableStateOf(true) }
    var qualityV0 by remember { mutableStateOf(true) }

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
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Engine status card
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppColors.Slate900)
                    .border(1.dp, AppColors.Slate800, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "MP3 Audio Downloader",
                            color = AppColors.Slate100,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = when {
                                engineState.initializing -> "Preparing yt-dlp & FFmpeg..."
                                engineState.ready -> "MP3 Only · Saves to Music/${Mp3Downloader.DEFAULT_DOWNLOAD_FOLDER}"
                                else -> engineState.error ?: "Downloader unavailable"
                            },
                            color = if (engineState.ready) AppColors.Teal400 else AppColors.Slate400,
                            fontSize = 11.sp,
                        )
                    }
                    OutlinedButton(
                        onClick = viewModel::updateYtDlpEngine,
                        enabled = engineState.ready && !ui.ytDlpUpdating,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        if (ui.ytDlpUpdating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = AppColors.Teal400,
                            )
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        }
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Update", fontSize = 11.sp)
                    }
                }

                if (ui.ytDlpUpdateMessage != null) {
                    Text(
                        text = ui.ytDlpUpdateMessage,
                        color = AppColors.Teal300,
                        fontSize = 11.sp,
                    )
                }

                // Song Name or URL input
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            "Type a song name (e.g. Never Ending Kalafina) or paste link...",
                            color = AppColors.Slate500,
                            fontSize = 12.sp,
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AppColors.Teal500,
                        unfocusedBorderColor = AppColors.Slate800,
                        focusedTextColor = AppColors.Slate100,
                        unfocusedTextColor = AppColors.Slate100,
                        focusedContainerColor = AppColors.Slate950,
                        unfocusedContainerColor = AppColors.Slate950,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Filter toggle + Quality toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { avoidMvLiveCover = !avoidMvLiveCover },
                    ) {
                        Checkbox(
                            checked = avoidMvLiveCover,
                            onCheckedChange = { avoidMvLiveCover = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = AppColors.Teal500,
                                checkmarkColor = AppColors.Slate950,
                            ),
                        )
                        Text(
                            text = "Avoid MV, Concert & Cover",
                            color = AppColors.Slate300,
                            fontSize = 12.sp,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(AppColors.Slate950)
                            .border(1.dp, AppColors.Slate800, RoundedCornerShape(8.dp))
                            .clickable { qualityV0 = !qualityV0 }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = if (qualityV0) "MP3 V0" else "MP3 320k",
                            color = AppColors.Teal300,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                val trimmed = inputText.trim()
                val looksLikeUrl = trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true)

                Button(
                    onClick = {
                        if (looksLikeUrl) {
                            val lines = trimmed.lines().map { it.trim() }.filter { it.startsWith("http") }.distinct()
                            lines.forEach { link ->
                                viewModel.startMp3Download(link, link, qualityV0)
                            }
                            inputText = ""
                        } else {
                            viewModel.searchSongsForDownload(trimmed, avoidMvLiveCover)
                        }
                    },
                    enabled = engineState.ready && trimmed.isNotEmpty() && !ui.songSearching,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.Teal500,
                        contentColor = AppColors.Slate950,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (ui.songSearching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = AppColors.Slate950,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Searching clean audio...", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    } else {
                        Icon(
                            imageVector = if (looksLikeUrl) Icons.Default.Download else Icons.Default.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (looksLikeUrl) "Download MP3 Now" else "Find Song & Confirm Download",
                            fontWeight = FontWeight.SemiBold,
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

        // Active & Recent Download Queue
        if (ui.downloadJobs.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "DOWNLOAD QUEUE (${ui.downloadJobs.size})",
                        color = AppColors.Slate400,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp,
                    )
                    TextButton(onClick = viewModel::clearFinishedDownloads) {
                        Text("Clear finished", color = AppColors.Teal400, fontSize = 11.sp)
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
                color = AppColors.Slate400,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        if (downloadedTracks.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AppColors.Slate900.copy(alpha = 0.6f))
                        .border(1.dp, AppColors.Slate800, RoundedCornerShape(10.dp))
                        .padding(18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Songs you download appear here automatically and can be moved to any folder.",
                        color = AppColors.Slate500,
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

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    // Confirmation Dialog when searching by Song Name
    val searchRes = ui.songSearchResult
    if (searchRes != null && searchRes.candidates.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = viewModel::dismissSongSearchResult,
            containerColor = AppColors.Slate900,
            title = {
                Column {
                    Text(
                        text = "Confirm MP3 Download",
                        color = AppColors.Slate100,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (searchRes.filteredOutCount > 0) {
                        Text(
                            text = "Filtered out ${searchRes.filteredOutCount} MV / Concert / Cover results",
                            color = AppColors.Teal400,
                            fontSize = 11.sp,
                        )
                    }
                }
            },
            text = {
                LazyColumn(
                    modifier = Modifier.height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(searchRes.candidates.take(6), key = { it.id }) { cand ->
                        val isThisPreview = ui.previewCandidateId == cand.id
                        val isPreviewLoading = isThisPreview && ui.previewLoading
                        val isPreviewPlaying = isThisPreview && ui.previewPlaying
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(AppColors.Slate950)
                                .border(
                                    1.dp,
                                    if (cand.isOfficialTopic) AppColors.Teal500.copy(alpha = 0.5f) else AppColors.Slate800,
                                    RoundedCornerShape(10.dp),
                                )
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = cand.title,
                                color = AppColors.Slate100,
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
                                    color = AppColors.Slate400,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (cand.durationSecs > 0) {
                                    Text(
                                        text = formatDuration(cand.durationSecs * 1000L),
                                        color = AppColors.Slate500,
                                        fontSize = 11.sp,
                                    )
                                }
                                if (cand.isOfficialTopic) {
                                    Text(
                                        text = "OFFICIAL AUDIO",
                                        color = AppColors.Teal300,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            if (isThisPreview && ui.previewError != null) {
                                Text(
                                    text = ui.previewError,
                                    color = AppColors.Rose400,
                                    fontSize = 11.sp,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // Song Preview button
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isPreviewPlaying) AppColors.Teal500.copy(alpha = 0.25f) else AppColors.Slate900)
                                        .border(
                                            1.dp,
                                            if (isPreviewPlaying) AppColors.Teal400 else AppColors.Slate700,
                                            RoundedCornerShape(8.dp),
                                        )
                                        .clickable { viewModel.toggleSongPreview(cand) }
                                        .padding(vertical = 7.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (isPreviewLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(13.dp),
                                            strokeWidth = 2.dp,
                                            color = AppColors.Teal400,
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Loading...", color = AppColors.Teal300, fontSize = 11.sp)
                                    } else if (isPreviewPlaying) {
                                        Icon(
                                            imageVector = Icons.Default.Stop,
                                            contentDescription = "Stop preview",
                                            tint = AppColors.Teal300,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Stop", color = AppColors.Teal300, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Preview song",
                                            tint = AppColors.Teal400,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Preview", color = AppColors.Slate200, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                    }
                                }

                                // Confirm & Download MP3 button
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(AppColors.Teal500)
                                        .clickable {
                                            viewModel.stopSongPreview()
                                            viewModel.startMp3Download(cand.url, cand.title, qualityV0)
                                            viewModel.dismissSongSearchResult()
                                            inputText = ""
                                        }
                                        .padding(vertical = 7.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Download,
                                        contentDescription = "Download MP3",
                                        tint = AppColors.Slate950,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Download",
                                        color = AppColors.Slate950,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissSongSearchResult) {
                    Text("Cancel", color = AppColors.Slate400)
                }
            },
        )
    }

    // Move to new folder dialog
    val movingTrack = customFolderMoveTrack
    if (movingTrack != null) {
        AlertDialog(
            onDismissRequest = { customFolderMoveTrack = null },
            containerColor = AppColors.Slate900,
            title = { Text("Move to New Folder", color = AppColors.Slate100, fontSize = 16.sp) },
            text = {
                OutlinedTextField(
                    value = customFolderName,
                    onValueChange = { customFolderName = it },
                    placeholder = { Text("Folder name (e.g. Japanese)", color = AppColors.Slate500) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AppColors.Teal500,
                        unfocusedBorderColor = AppColors.Slate700,
                        focusedTextColor = AppColors.Slate100,
                        unfocusedTextColor = AppColors.Slate100,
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
                    Text("Move", color = AppColors.Teal400, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { customFolderMoveTrack = null }) {
                    Text("Cancel", color = AppColors.Slate400)
                }
            },
        )
    }
}

@Composable
private fun DownloadJobCard(job: AndroidDownloadJob) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(AppColors.Slate900)
            .border(1.dp, AppColors.Slate800, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = job.title,
                color = AppColors.Slate100,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            when (job.status) {
                DownloadStatus.COMPLETED -> Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = AppColors.Teal400,
                    modifier = Modifier.size(16.dp),
                )

                DownloadStatus.FAILED -> Icon(
                    Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = AppColors.Rose400,
                    modifier = Modifier.size(16.dp),
                )

                else -> Text(
                    text = "${(job.progress * 100).toInt()}%",
                    color = AppColors.Teal400,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        if (job.status == DownloadStatus.DOWNLOADING || job.status == DownloadStatus.CONVERTING) {
            LinearProgressIndicator(
                progress = { job.progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = AppColors.Teal400,
                trackColor = AppColors.Slate800,
            )
        }

        Text(
            text = job.error ?: job.detail,
            color = if (job.status == DownloadStatus.FAILED) AppColors.Rose400 else AppColors.Slate400,
            fontSize = 11.sp,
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
            .clip(RoundedCornerShape(10.dp))
            .background(AppColors.Slate900)
            .border(1.dp, AppColors.Slate800, RoundedCornerShape(10.dp))
            .clickable(onClick = onPlay)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArtBox(contentUri = track.contentUri, size = 40.dp, cornerRadius = 6.dp, maxDecodePx = 128)
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = AppColors.Slate100,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${track.artist} · ${formatDuration(track.durationMs)}",
                color = AppColors.Slate400,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }

        Box {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(AppColors.Slate800)
                    .clickable { menuExpanded = true }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.DriveFileMove,
                    contentDescription = "Move to folder",
                    tint = AppColors.Teal400,
                    modifier = Modifier.size(14.dp),
                )
                Text("Move", color = AppColors.Slate200, fontSize = 11.sp)
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = AppColors.Slate900,
            ) {
                for (folder in otherFolders) {
                    DropdownMenuItem(
                        text = { Text(folder, color = AppColors.Slate100, fontSize = 13.sp) },
                        onClick = {
                            menuExpanded = false
                            onMoveToFolder(folder)
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("+ New Folder...", color = AppColors.Teal400, fontSize = 13.sp) },
                    onClick = {
                        menuExpanded = false
                        onMoveToNewFolder()
                    },
                )
            }
        }
    }
}
