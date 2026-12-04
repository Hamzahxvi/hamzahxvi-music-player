package com.hamzahxvi.musicplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hamzahxvi.musicplayer.model.LyricEntry
import com.hamzahxvi.musicplayer.model.OnlineLyricResult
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
    lyricsSearching: Boolean,
    lyricsSearchResults: List<OnlineLyricResult>,
    lyricsSearchError: String?,
    onSearchOnlineLyrics: () -> Unit,
    onSaveOnlineLyrics: (language: String, content: String) -> Unit,
    onEditDetails: () -> Unit,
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
    var showOnlineLyricsDialog by remember { mutableStateOf(false) }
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

    // System back button closes Online Lyrics dialog -> closes Lyrics view -> minimizes Now Playing
    BackHandler(enabled = true) {
        when {
            showOnlineLyricsDialog -> showOnlineLyricsDialog = false
            showLyricsView -> showLyricsView = false
            else -> onClose()
        }
    }

    val totalMs = if (durationMs > 0L) durationMs else track.durationMs
    var scrubPreviewMs by remember { mutableStateOf<Long?>(null) }
    val displayPos = scrubPreviewMs ?: positionMs

    Box(modifier = Modifier.fillMaxSize()) {
        AppBackdropLayer(currentTrack = track)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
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

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = onEditDetails, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit song details",
                        tint = AppColors.Slate300,
                        modifier = Modifier.size(18.dp),
                    )
                }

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
        }

        Spacer(modifier = Modifier.height(12.dp))

        AnimatedContent(
            targetState = showLyricsView,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "nowPlayingBody",
        ) { lyricsVisible ->
        if (lyricsVisible) {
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
                onFindOnlineLyrics = {
                    showOnlineLyricsDialog = true
                    onSearchOnlineLyrics()
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { showLyricsView = true },
                ) {
                    AlbumArtBox(
                        contentUri = track.contentUri,
                        customCoverPath = track.customCoverPath,
                        size = 270.dp,
                        cornerRadius = 16.dp,
                        maxDecodePx = 640,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Tap cover for lyrics",
                    color = AppColors.Slate500,
                    fontSize = 11.sp,
                    modifier = Modifier.clickable { showLyricsView = true },
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            color = AppColors.Slate100,
                            fontSize = 22.sp,
                            fontFamily = EditorialSerif,
                            fontWeight = FontWeight.Normal,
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
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Dark Rounded Media Control Dock with Clean Straight-Line Seek Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xE00A0C10))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Slider(
                value = displayPos.toFloat().coerceIn(0f, totalMs.coerceAtLeast(1L).toFloat()),
                onValueChange = { scrubPreviewMs = it.toLong() },
                onValueChangeFinished = {
                    val target = scrubPreviewMs
                    scrubPreviewMs = null
                    if (target != null) {
                        onSeek(target)
                    }
                },
                valueRange = 0f..totalMs.coerceAtLeast(1L).toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFFEDE2CF),
                    activeTrackColor = Color(0xFFEDE2CF),
                    inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(formatDuration(displayPos), color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Text(formatDuration(totalMs), color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (shuffleEnabled) Color(0xFFEDE2CF) else Color.White.copy(alpha = 0.55f),
                    )
                }
                IconButton(onClick = onPrevious, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEDE2CF))
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color(0xFF0A0C10),
                        modifier = Modifier.size(32.dp),
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp),
                    )
                }
                IconButton(onClick = onCycleRepeat) {
                    Icon(
                        imageVector = if (repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = "Repeat",
                        tint = if (repeatMode != RepeatMode.OFF) Color(0xFFEDE2CF) else Color.White.copy(alpha = 0.55f),
                    )
                }
            }
        }
    }
    }

    if (showOnlineLyricsDialog) {
        AlertDialog(
            onDismissRequest = { showOnlineLyricsDialog = false },
            containerColor = AppColors.Slate900,
            title = {
                Text(
                    text = "Find Online Lyrics",
                    color = AppColors.Slate100,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Box(modifier = Modifier.fillMaxWidth().height(300.dp)) {
                    when {
                        lyricsSearching -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                CircularProgressIndicator(color = AppColors.Teal400, modifier = Modifier.size(28.dp))
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("Searching LRCLIB...", color = AppColors.Slate400, fontSize = 13.sp)
                            }
                        }

                        lyricsSearchError != null -> {
                            Text(lyricsSearchError, color = AppColors.Rose400, fontSize = 13.sp)
                        }

                        lyricsSearchResults.isEmpty() -> {
                            Text("No lyrics found online for this song.", color = AppColors.Slate400, fontSize = 13.sp)
                        }

                        else -> {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(lyricsSearchResults, key = { it.id }) { res ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(AppColors.Slate950)
                                            .border(1.dp, AppColors.Slate800, RoundedCornerShape(8.dp))
                                            .clickable {
                                                onSaveOnlineLyrics(res.detectedLanguage, res.lyrics)
                                                showOnlineLyricsDialog = false
                                            }
                                            .padding(10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = res.trackName,
                                                color = AppColors.Slate100,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = res.detectedLanguage,
                                                color = AppColors.Teal300,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                        Text(
                                            text = res.artistName,
                                            color = AppColors.Slate400,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = res.lyrics.lines().take(2).joinToString(" / "),
                                            color = AppColors.Slate500,
                                            fontSize = 11.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showOnlineLyricsDialog = false }) {
                    Text("Close", color = AppColors.Slate300)
                }
            },
        )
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
    onFindOnlineLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AppColors.Slate900)
            .border(1.dp, AppColors.Slate800, RoundedCornerShape(14.dp)),
    ) {
        // Lyrics Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ModePill(
                    label = "Single",
                    selected = !sideBySide,
                    onClick = { onToggleSideBySide(false) },
                )
                if (lyrics.size >= 2) {
                    ModePill(
                        label = "Side by Side",
                        selected = sideBySide,
                        icon = Icons.Default.ViewColumn,
                        onClick = { onToggleSideBySide(true) },
                    )
                }
                if (sideBySide && lyrics.size >= 2) {
                    ModePill(
                        label = "Sync",
                        selected = syncScroll,
                        icon = if (syncScroll) Icons.Default.Link else Icons.Default.LinkOff,
                        onClick = onToggleSyncScroll,
                    )
                }
            }

            ModePill(
                label = "Find Online",
                selected = false,
                icon = Icons.Default.CloudDownload,
                onClick = onFindOnlineLyrics,
            )
        }

        HorizontalDivider(color = AppColors.Slate800)

        if (lyrics.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "No lyrics saved for this song yet.",
                        color = AppColors.Slate300,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tap 'Find Online' above to search LRCLIB, or sync embedded multi-language lyrics from Windows.",
                        color = AppColors.Slate500,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp,
                    )
                }
            }
            return
        }

        if (!sideBySide || lyrics.size < 2) {
            if (lyrics.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (entry in lyrics) {
                        ModePill(
                            label = entry.language,
                            selected = entry.language == selectedLang,
                            onClick = { onSelectLang(entry.language) },
                        )
                    }
                }
                HorizontalDivider(color = AppColors.Slate800.copy(alpha = 0.6f))
            }

            val active = lyrics.find { it.language == selectedLang } ?: lyrics.first()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                Text(
                    text = active.content,
                    color = AppColors.Slate200,
                    fontSize = 15.sp,
                    lineHeight = 25.sp,
                )
            }
        } else {
            val leftScroll = rememberScrollState()
            val rightScroll = rememberScrollState()
            // Tracks which side the user's finger touched (1 = left, 2 = right) so synced panes never fight
            var activeSide by remember { mutableIntStateOf(0) }

            LaunchedEffect(syncScroll) {
                if (!syncScroll) return@LaunchedEffect
                snapshotFlow { leftScroll.value }
                    .distinctUntilChanged()
                    .collect { v ->
                        if (activeSide != 1) return@collect
                        val maxL = leftScroll.maxValue
                        val maxR = rightScroll.maxValue
                        if (maxL > 0 && maxR > 0) {
                            val target = ((v.toFloat() / maxL.toFloat()) * maxR.toFloat())
                                .toInt()
                                .coerceIn(0, maxR)
                            if (rightScroll.value != target) {
                                rightScroll.scrollTo(target)
                            }
                        }
                    }
            }

            LaunchedEffect(syncScroll) {
                if (!syncScroll) return@LaunchedEffect
                snapshotFlow { rightScroll.value }
                    .distinctUntilChanged()
                    .collect { v ->
                        if (activeSide != 2) return@collect
                        val maxR = rightScroll.maxValue
                        val maxL = leftScroll.maxValue
                        if (maxR > 0 && maxL > 0) {
                            val target = ((v.toFloat() / maxR.toFloat()) * maxL.toFloat())
                                .toInt()
                                .coerceIn(0, maxL)
                            if (leftScroll.value != target) {
                                leftScroll.scrollTo(target)
                            }
                        }
                    }
            }

            Row(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (entry in lyrics) {
                            ModePill(
                                label = entry.language,
                                selected = entry.language == leftLang,
                                onClick = { onSelectLeftLang(entry.language) },
                            )
                        }
                    }
                    HorizontalDivider(color = AppColors.Slate800.copy(alpha = 0.6f))
                    val leftEntry = lyrics.find { it.language == leftLang } ?: lyrics.first()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    activeSide = 1
                                }
                            }
                            .verticalScroll(leftScroll)
                            .padding(10.dp),
                    ) {
                        Text(
                            text = leftEntry.content,
                            color = AppColors.Slate200,
                            fontSize = 13.sp,
                            lineHeight = 22.sp,
                        )
                    }
                }

                VerticalDivider(color = AppColors.Slate800)

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (entry in lyrics) {
                            ModePill(
                                label = entry.language,
                                selected = entry.language == rightLang,
                                onClick = { onSelectRightLang(entry.language) },
                            )
                        }
                    }
                    HorizontalDivider(color = AppColors.Slate800.copy(alpha = 0.6f))
                    val rightEntry = lyrics.find { it.language == rightLang } ?: lyrics.last()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    activeSide = 2
                                }
                            }
                            .verticalScroll(rightScroll)
                            .padding(10.dp),
                    ) {
                        Text(
                            text = rightEntry.content,
                            color = AppColors.Slate200,
                            fontSize = 13.sp,
                            lineHeight = 22.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModePill(
    label: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) AppColors.Teal500.copy(alpha = 0.2f) else AppColors.Slate950)
            .border(
                1.dp,
                if (selected) AppColors.Teal500.copy(alpha = 0.5f) else AppColors.Slate800,
                RoundedCornerShape(6.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) AppColors.Teal300 else AppColors.Slate400,
                modifier = Modifier.size(13.dp),
            )
        }
        Text(
            text = label,
            color = if (selected) AppColors.Teal300 else AppColors.Slate400,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}
