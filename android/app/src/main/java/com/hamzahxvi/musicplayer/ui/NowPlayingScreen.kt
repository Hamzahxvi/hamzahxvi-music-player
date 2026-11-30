package com.hamzahxvi.musicplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hamzahxvi.musicplayer.model.LyricEntry
import com.hamzahxvi.musicplayer.model.RepeatMode
import com.hamzahxvi.musicplayer.model.Track
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun NowPlayingScreen(
    track: Track,
    isPlaying: Boolean,
    isFavourite: Boolean,
    positionMs: Long,
    durationMs: Long,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    lyrics: List<LyricEntry>,
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavourite: () -> Unit,
) {
    var showLyricsView by remember { mutableStateOf(false) }
    var sideBySide by remember { mutableStateOf(false) }
    var syncScroll by remember { mutableStateOf(true) }
    var selectedLang by remember(track.relativeKey, lyrics) {
        mutableStateOf(lyrics.firstOrNull()?.language ?: "")
    }
    var leftLang by remember(track.relativeKey, lyrics) {
        mutableStateOf(lyrics.firstOrNull()?.language ?: "")
    }
    var rightLang by remember(track.relativeKey, lyrics) {
        mutableStateOf(lyrics.getOrNull(1)?.language ?: lyrics.firstOrNull()?.language ?: "")
    }

    val totalMs = if (durationMs > 0L) durationMs else track.durationMs
    var draggingPos by remember { mutableFloatStateOf(-1f) }
    val displayPos = if (draggingPos >= 0f) draggingPos.toLong() else positionMs

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Slate950)
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Minimize player",
                    tint = AppColors.Slate200,
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    text = if (showLyricsView) "LYRICS" else "NOW PLAYING",
                    color = AppColors.Teal400,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.5.sp,
                )
                if (showLyricsView) {
                    Text(
                        text = track.title,
                        color = AppColors.Slate200,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Toggle Lyrics View
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (showLyricsView) AppColors.Teal500.copy(alpha = 0.2f) else AppColors.Slate900)
                    .border(
                        1.dp,
                        if (showLyricsView) AppColors.Teal500.copy(alpha = 0.5f) else AppColors.Slate800,
                        RoundedCornerShape(8.dp),
                    )
                    .clickable { showLyricsView = !showLyricsView }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(
                        imageVector = Icons.Default.Lyrics,
                        contentDescription = "Toggle Lyrics",
                        tint = if (showLyricsView) AppColors.Teal300 else AppColors.Slate400,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Lyrics",
                        color = if (showLyricsView) AppColors.Teal300 else AppColors.Slate300,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (showLyricsView) {
            // Multi-Language Lyrics Viewer (Single or Side-by-Side with Sync Scroll)
            MultiLanguageLyricsPane(
                lyrics = lyrics,
                sideBySide = sideBySide,
                onToggleSideBySide = { sideBySide = it },
                syncScroll = syncScroll,
                onToggleSyncScroll = { syncScroll = !syncScroll },
                selectedLang = selectedLang,
                onSelectLang = { selectedLang = it },
                leftLang = leftLang,
                onSelectLeftLang = { leftLang = it },
                rightLang = rightLang,
                onSelectRightLang = { rightLang = it },
                modifier = Modifier.weight(1f),
            )
        } else {
            // Album Art & Track Info
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                AlbumArtBox(
                    contentUri = track.contentUri,
                    size = 270.dp,
                    cornerRadius = 16.dp,
                    maxDecodePx = 640,
                )
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            color = AppColors.Slate100,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${track.artist} · ${track.album}",
                            color = AppColors.Slate400,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onToggleFavourite) {
                        Icon(
                            imageVector = if (isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favourite",
                            tint = if (isFavourite) AppColors.Teal400 else AppColors.Slate400,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Seek Slider + Timestamps
        Slider(
            value = displayPos.toFloat().coerceIn(0f, totalMs.coerceAtLeast(1L).toFloat()),
            onValueChange = { draggingPos = it },
            onValueChangeFinished = {
                if (draggingPos >= 0f) {
                    onSeek(draggingPos.toLong())
                    draggingPos = -1f
                }
            },
            valueRange = 0f..totalMs.coerceAtLeast(1L).toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = AppColors.Teal400,
                activeTrackColor = AppColors.Teal400,
                inactiveTrackColor = AppColors.Slate800,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = formatDuration(displayPos), color = AppColors.Slate400, fontSize = 11.sp)
            Text(text = formatDuration(totalMs), color = AppColors.Slate400, fontSize = 11.sp)
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Transport Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    imageVector = Icons.Default.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (shuffleEnabled) AppColors.Teal400 else AppColors.Slate500,
                )
            }
            IconButton(onClick = onPrevious) {
                Icon(
                    imageVector = Icons.Default.SkipPrevious,
                    contentDescription = "Previous",
                    tint = AppColors.Slate100,
                    modifier = Modifier.size(34.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(AppColors.Teal500)
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = AppColors.Slate950,
                    modifier = Modifier.size(34.dp),
                )
            }
            IconButton(onClick = onNext) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = "Next",
                    tint = AppColors.Slate100,
                    modifier = Modifier.size(34.dp),
                )
            }
            IconButton(onClick = onCycleRepeat) {
                Icon(
                    imageVector = if (repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                    contentDescription = "Repeat",
                    tint = if (repeatMode != RepeatMode.OFF) AppColors.Teal400 else AppColors.Slate500,
                )
            }
        }
    }
}

@Composable
private fun MultiLanguageLyricsPane(
    lyrics: List<LyricEntry>,
    sideBySide: Boolean,
    onToggleSideBySide: (Boolean) -> Unit,
    syncScroll: Boolean,
    onToggleSyncScroll: () -> Unit,
    selectedLang: String,
    onSelectLang: (String) -> Unit,
    leftLang: String,
    onSelectLeftLang: (String) -> Unit,
    rightLang: String,
    onSelectRightLang: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (lyrics.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = "No embedded lyrics found in this audio file.\nAdd multi-language lyrics in the Windows app and sync your MP3.",
                color = AppColors.Slate500,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp,
            )
        }
        return
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Controls row: Single vs Side-by-Side + Sync Scroll
        if (lyrics.size >= 2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ModeChip(
                    label = "Single",
                    active = !sideBySide,
                    onClick = { onToggleSideBySide(false) },
                )
                ModeChip(
                    label = "Side by Side",
                    active = sideBySide,
                    icon = {
                        Icon(
                            imageVector = Icons.Default.ViewColumn,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (sideBySide) AppColors.Teal300 else AppColors.Slate400,
                        )
                    },
                    onClick = { onToggleSideBySide(true) },
                )
                Spacer(modifier = Modifier.weight(1f))
                if (sideBySide) {
                    ModeChip(
                        label = "Sync",
                        active = syncScroll,
                        icon = {
                            Icon(
                                imageVector = if (syncScroll) Icons.Default.Link else Icons.Default.LinkOff,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = if (syncScroll) AppColors.Teal300 else AppColors.Slate400,
                            )
                        },
                        onClick = onToggleSyncScroll,
                    )
                }
            }
        }

        if (!sideBySide || lyrics.size < 2) {
            // Language selector pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (entry in lyrics) {
                    ModeChip(
                        label = entry.language,
                        active = entry.language == selectedLang,
                        onClick = { onSelectLang(entry.language) },
                    )
                }
            }
            val active = lyrics.find { it.language == selectedLang } ?: lyrics.first()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppColors.Slate900)
                    .border(1.dp, AppColors.Slate800, RoundedCornerShape(12.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                Text(
                    text = active.content,
                    color = AppColors.Slate100,
                    fontSize = 15.sp,
                    lineHeight = 26.sp,
                )
            }
        } else {
            // Side-by-Side synced columns
            val leftScroll = rememberScrollState()
            val rightScroll = rememberScrollState()
            var syncingFromLeft by remember { mutableStateOf(false) }
            var syncingFromRight by remember { mutableStateOf(false) }

            LaunchedEffect(syncScroll) {
                if (!syncScroll) return@LaunchedEffect
                snapshotFlow { leftScroll.value }
                    .distinctUntilChanged()
                    .collect { pos ->
                        if (syncingFromRight) return@collect
                        val maxL = leftScroll.maxValue
                        val maxR = rightScroll.maxValue
                        if (maxL > 0 && maxR > 0) {
                            syncingFromLeft = true
                            val target = ((pos.toFloat() / maxL.toFloat()) * maxR).toInt()
                            rightScroll.scrollTo(target)
                            syncingFromLeft = false
                        }
                    }
            }

            LaunchedEffect(syncScroll) {
                if (!syncScroll) return@LaunchedEffect
                snapshotFlow { rightScroll.value }
                    .distinctUntilChanged()
                    .collect { pos ->
                        if (syncingFromLeft) return@collect
                        val maxL = leftScroll.maxValue
                        val maxR = rightScroll.maxValue
                        if (maxL > 0 && maxR > 0) {
                            syncingFromRight = true
                            val target = ((pos.toFloat() / maxR.toFloat()) * maxL).toInt()
                            leftScroll.scrollTo(target)
                            syncingFromRight = false
                        }
                    }
            }

            // Cycle left / right language headers on tap
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val nextLeft = {
                    val idx = lyrics.indexOfFirst { it.language == leftLang }.coerceAtLeast(0)
                    onSelectLeftLang(lyrics[(idx + 1) % lyrics.size].language)
                }
                val nextRight = {
                    val idx = lyrics.indexOfFirst { it.language == rightLang }.coerceAtLeast(0)
                    onSelectRightLang(lyrics[(idx + 1) % lyrics.size].language)
                }
                ModeChip(
                    label = leftLang,
                    active = true,
                    onClick = nextLeft,
                    modifier = Modifier.weight(1f),
                )
                ModeChip(
                    label = rightLang,
                    active = true,
                    onClick = nextRight,
                    modifier = Modifier.weight(1f),
                )
            }

            val leftEntry = lyrics.find { it.language == leftLang } ?: lyrics.first()
            val rightEntry = lyrics.find { it.language == rightLang } ?: lyrics.last()

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppColors.Slate900)
                    .border(1.dp, AppColors.Slate800, RoundedCornerShape(12.dp)),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(leftScroll)
                        .padding(12.dp),
                ) {
                    Text(
                        text = leftEntry.content,
                        color = AppColors.Slate100,
                        fontSize = 13.sp,
                        lineHeight = 23.sp,
                    )
                }
                VerticalDivider(color = AppColors.Slate800, thickness = 1.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rightScroll)
                        .padding(12.dp),
                ) {
                    Text(
                        text = rightEntry.content,
                        color = AppColors.Slate200,
                        fontSize = 13.sp,
                        lineHeight = 23.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) AppColors.Teal500.copy(alpha = 0.16f) else AppColors.Slate900)
            .border(
                1.dp,
                if (active) AppColors.Teal500.copy(alpha = 0.45f) else AppColors.Slate800,
                RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            icon()
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(
            text = label,
            color = if (active) AppColors.Teal300 else AppColors.Slate400,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
