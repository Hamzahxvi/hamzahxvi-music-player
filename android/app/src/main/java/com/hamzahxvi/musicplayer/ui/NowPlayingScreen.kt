package com.hamzahxvi.musicplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreHoriz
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hamzahxvi.musicplayer.data.OnlineLyricsClient
import com.hamzahxvi.musicplayer.model.LyricEntry
import com.hamzahxvi.musicplayer.model.OnlineLyricResult
import com.hamzahxvi.musicplayer.model.RepeatMode
import com.hamzahxvi.musicplayer.model.Track
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.flow.distinctUntilChanged

enum class NowPlayingTab(val label: String) {
    DETAILS("Details"),
    LYRICS("Lyrics"),
    QUEUE("Queue"),
}

private fun formatAudioQualityBadge(track: Track, totalMs: Long): String? {
    val fmt = track.format.trim().uppercase()
    if (fmt.isEmpty()) return null
    if (fmt in setOf("FLAC", "WAV", "ALAC", "AIFF")) return fmt
    if (track.sizeBytes > 0L && totalMs > 1000L) {
        val kbps = ((track.sizeBytes * 8L) / totalMs).toInt()
        if (kbps in 32..2400) {
            return "$fmt · $kbps kbps"
        }
    }
    return fmt
}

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
    initialTab: NowPlayingTab = NowPlayingTab.DETAILS,
    queueSourceLabel: String = "All Songs",
    @Suppress("UNUSED_PARAMETER") trackNumber: Int = 1,
    nextTrack: Track? = null,
    upNextTracks: List<Track> = emptyList(),
    onPlayQueueTrack: ((Track) -> Unit)? = null,
) {
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var showOnlineLyricsDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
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

    BackHandler(enabled = true) {
        when {
            showOverflowMenu -> showOverflowMenu = false
            showOnlineLyricsDialog -> showOnlineLyricsDialog = false
            activeTab != NowPlayingTab.DETAILS -> activeTab = NowPlayingTab.DETAILS
            else -> onClose()
        }
    }

    val totalMs = if (durationMs > 0L) durationMs else track.durationMs
    var scrubPreviewMs by remember { mutableStateOf<Long?>(null) }
    val displayPos = scrubPreviewMs ?: positionMs
    val remainingMs = (totalMs - displayPos).coerceAtLeast(0L)
    val qualityBadge = remember(track.relativeKey, track.format, track.sizeBytes, totalMs) {
        formatAudioQualityBadge(track, totalMs)
    }
    val ambientTint = rememberAmbientTintColor(track)
    val npHazeState = remember { HazeState() }

    // Swipe-to-skip state for hero artwork
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 58.dp.toPx() }
    val maxArtDragPx = with(density) { 120.dp.toPx() }
    var artDragPx by remember { mutableFloatStateOf(0f) }
    var artSwipeDir by remember { mutableIntStateOf(1) }
    val animatedArtDragPx by animateFloatAsState(
        targetValue = artDragPx,
        animationSpec = liquidSpring(response = 0.30f),
        label = "npArtDragOffset",
    )
    val currentOnNext by rememberUpdatedState(onNext)
    val currentOnPrevious by rememberUpdatedState(onPrevious)

    Box(modifier = Modifier.fillMaxSize()) {
        // Background Haze source with living prime-period IGN-dithered cover backdrop
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = npHazeState),
        ) {
            LivingCoverBackdropLayer(
                currentTrack = track,
                isPlaying = isPlaying,
            )
            DigitalEqualizerBackdrop(
                isPlaying = isPlaying,
                seedKey = track.relativeKey,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            // Top Bar: Compact "Playing from" + Source Title on left; subtle circular frosted pills on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            if (activeTab != NowPlayingTab.DETAILS) {
                                activeTab = NowPlayingTab.DETAILS
                            } else {
                                onClose()
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .pressScale()
                            .frostedCapsule(hazeState = npHazeState),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Minimize player",
                            tint = Color.White.copy(alpha = 0.90f),
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PLAYING FROM",
                            color = Color.White.copy(alpha = 0.48f),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            maxLines = 1,
                        )
                        Text(
                            text = queueSourceLabel.ifBlank { "All Songs" },
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    // Lyrics / Queue quick toggle pill
                    val overlayActive = activeTab != NowPlayingTab.DETAILS
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .pressScale()
                            .frostedCapsule(
                                fillColor = if (overlayActive) GlassColors.ActivePillFill else GlassColors.PillFill,
                                borderColor = if (overlayActive) GlassColors.ActivePillBorder else null,
                                hazeState = npHazeState,
                            )
                            .clickable {
                                activeTab = when (activeTab) {
                                    NowPlayingTab.DETAILS -> NowPlayingTab.LYRICS
                                    NowPlayingTab.LYRICS -> NowPlayingTab.QUEUE
                                    NowPlayingTab.QUEUE -> NowPlayingTab.DETAILS
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (activeTab == NowPlayingTab.QUEUE) {
                                Icons.AutoMirrored.Filled.QueueMusic
                            } else {
                                Icons.Default.Lyrics
                            },
                            contentDescription = "Toggle Lyrics or Queue",
                            tint = if (overlayActive) Color.White else Color.White.copy(alpha = 0.80f),
                            modifier = Modifier.size(17.dp),
                        )
                    }

                    // Edit Metadata pill
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .pressScale()
                            .frostedCapsule(hazeState = npHazeState)
                            .clickable(onClick = onEditDetails),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit song details",
                            tint = Color.White.copy(alpha = 0.84f),
                            modifier = Modifier.size(16.dp),
                        )
                    }

                    // Overflow pill
                    Box {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .pressScale()
                                .frostedCapsule(hazeState = npHazeState)
                                .clickable { showOverflowMenu = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreHoriz,
                                contentDescription = "More options",
                                tint = Color.White.copy(alpha = 0.86f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            containerColor = Color(0xFF16181F),
                        ) {
                            DropdownMenuItem(
                                text = { Text("Edit Metadata", color = Color.White, fontSize = 13.sp) },
                                onClick = {
                                    showOverflowMenu = false
                                    onEditDetails()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Find Online Lyrics", color = Color.White, fontSize = 13.sp) },
                                onClick = {
                                    showOverflowMenu = false
                                    showOnlineLyricsDialog = true
                                    onSearchOnlineLyrics()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (activeTab == NowPlayingTab.LYRICS) "Show Artwork" else "Lyrics",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    activeTab = if (activeTab == NowPlayingTab.LYRICS) NowPlayingTab.DETAILS else NowPlayingTab.LYRICS
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (activeTab == NowPlayingTab.QUEUE) "Show Artwork" else "Up Next Queue",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    activeTab = if (activeTab == NowPlayingTab.QUEUE) NowPlayingTab.DETAILS else NowPlayingTab.QUEUE
                                },
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Main Body: Smooth crossfade between Details (Swipeable Artwork) | Lyrics | Queue
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 28 }) togetherWith
                        fadeOut(tween(150))
                },
                modifier = Modifier.weight(1f),
                label = "nowPlayingBody",
            ) { tab ->
                when (tab) {
                    NowPlayingTab.DETAILS -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            // Swipeable Hero Artwork (RoundedCornerShape 24.dp)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerInput(swipeThresholdPx) {
                                        detectHorizontalDragGestures(
                                            onDragEnd = {
                                                when {
                                                    artDragPx < -swipeThresholdPx -> {
                                                        artSwipeDir = 1
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        currentOnNext()
                                                    }
                                                    artDragPx > swipeThresholdPx -> {
                                                        artSwipeDir = -1
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        currentOnPrevious()
                                                    }
                                                }
                                                artDragPx = 0f
                                            },
                                            onDragCancel = { artDragPx = 0f },
                                            onHorizontalDrag = { change, dragAmount ->
                                                change.consume()
                                                artDragPx = (artDragPx + dragAmount * 0.72f)
                                                    .coerceIn(-maxArtDragPx, maxArtDragPx)
                                            },
                                        )
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                AnimatedContent(
                                    targetState = track,
                                    contentKey = { it.relativeKey },
                                    transitionSpec = {
                                        val dir = artSwipeDir
                                        (slideInHorizontally(
                                            animationSpec = liquidSpring(response = 0.36f),
                                            initialOffsetX = { fullWidth -> (fullWidth * 0.45f * dir).toInt() },
                                        ) + fadeIn(tween(200))) togetherWith
                                            (slideOutHorizontally(
                                                animationSpec = liquidSpring(response = 0.36f),
                                                targetOffsetX = { fullWidth -> (-fullWidth * 0.45f * dir).toInt() },
                                            ) + fadeOut(tween(150)))
                                    },
                                    label = "npHeroArtworkSwipe",
                                ) { shownTrack ->
                                    Box(
                                        modifier = Modifier
                                            .size(296.dp)
                                            .graphicsLayer {
                                                translationX = animatedArtDragPx * 0.65f
                                                rotationZ = animatedArtDragPx * 0.014f
                                            }
                                            .shadow(
                                                elevation = 28.dp,
                                                shape = RoundedCornerShape(24.dp),
                                                ambientColor = ambientTint,
                                                spotColor = ambientTint,
                                            ),
                                    ) {
                                        AlbumArtBox(
                                            contentUri = shownTrack.contentUri,
                                            customCoverPath = shownTrack.customCoverPath,
                                            size = 296.dp,
                                            cornerRadius = 24.dp,
                                            maxDecodePx = 720,
                                        )
                                    }
                                }
                            }

                            // Left-aligned bold title + muted artist with circular frosted Heart button on right
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        color = Color.White,
                                        fontSize = 23.sp,
                                        fontFamily = EditorialSerif,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = (-0.4).sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = track.artist,
                                        color = Color.White.copy(alpha = 0.62f),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .pressScale(0.90f)
                                        .frostedCapsule(
                                            fillColor = if (isFavourite) GlassColors.HeartPink.copy(alpha = 0.16f) else GlassColors.PillFill,
                                            borderColor = if (isFavourite) GlassColors.HeartPink.copy(alpha = 0.35f) else null,
                                            hazeState = npHazeState,
                                        )
                                        .clickable(onClick = onToggleFavourite),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = "Favourite",
                                        tint = if (isFavourite) GlassColors.HeartPink else Color.White.copy(alpha = 0.74f),
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                            }
                        }
                    }

                    NowPlayingTab.LYRICS -> {
                        MultiLanguageLyricsPane(
                            lyrics = lyrics,
                            positionMs = displayPos,
                            onSeek = onSeek,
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
                            hazeState = npHazeState,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    NowPlayingTab.QUEUE -> {
                        QueueTabPane(
                            sourceLabel = queueSourceLabel,
                            currentTrackKey = track.relativeKey,
                            upNextTracks = upNextTracks,
                            onPlayTrack = { t -> onPlayQueueTrack?.invoke(t) },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Expanding-lens Scrubber + Timestamps + Audio Quality Pill + Borderless Transport + Floating "After this" Pill
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ModernSeekBar(
                        positionMs = displayPos,
                        durationMs = totalMs,
                        onScrubPreview = { scrubPreviewMs = it },
                        onSeek = onSeek,
                        isLightSurface = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = formatDuration(displayPos),
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.align(Alignment.CenterStart),
                        )
                        if (qualityBadge != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .frostedCapsule(
                                        fillColor = GlassColors.PillFill,
                                        borderColor = GlassColors.SubtleBorder,
                                    )
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = qualityBadge,
                                    color = Color.White.copy(alpha = 0.74f),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.5.sp,
                                )
                            }
                        }
                        Text(
                            text = "-${formatDuration(remainingMs)}",
                            color = Color.White.copy(alpha = 0.52f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.align(Alignment.CenterEnd),
                        )
                    }
                }

                // Clean Borderless Transport Row: Lyrics | Prev | Large Play/Pause | Next | Queue
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = {
                            activeTab = if (activeTab == NowPlayingTab.LYRICS) NowPlayingTab.DETAILS else NowPlayingTab.LYRICS
                        },
                        modifier = Modifier.size(44.dp).pressScale(),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lyrics,
                            contentDescription = "Lyrics",
                            tint = if (activeTab == NowPlayingTab.LYRICS) Color.White else Color.White.copy(alpha = 0.48f),
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            artSwipeDir = -1
                            onPrevious()
                        },
                        modifier = Modifier.size(50.dp).pressScale(),
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .pressScale(0.92f)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable(onClick = onTogglePlayPause),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color(0xFF0A0B0E),
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            artSwipeDir = 1
                            onNext()
                        },
                        modifier = Modifier.size(50.dp).pressScale(),
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            activeTab = if (activeTab == NowPlayingTab.QUEUE) NowPlayingTab.DETAILS else NowPlayingTab.QUEUE
                        },
                        modifier = Modifier.size(44.dp).pressScale(),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = "Queue",
                            tint = if (activeTab == NowPlayingTab.QUEUE) Color.White else Color.White.copy(alpha = 0.48f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                // Floating Frosted "After this" Bottom Pill with Next Artwork + Title & Shuffle/Repeat on right
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .pressScale(0.985f)
                        .frostedGlass(
                            cornerRadius = 20.dp,
                            fillColor = GlassColors.SurfaceFill,
                            hazeState = npHazeState,
                            hazeStyle = GlassColors.DockHazeStyle,
                            elevated = true,
                        )
                        .clickable {
                            activeTab = if (activeTab == NowPlayingTab.QUEUE) NowPlayingTab.DETAILS else NowPlayingTab.QUEUE
                        }
                        .padding(start = 10.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (nextTrack != null) {
                        AlbumArtBox(
                            contentUri = nextTrack.contentUri,
                            customCoverPath = nextTrack.customCoverPath,
                            size = 34.dp,
                            cornerRadius = 9.dp,
                            maxDecodePx = 96,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color.White.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.55f),
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AFTER THIS",
                            color = Color.White.copy(alpha = 0.46f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp,
                            maxLines = 1,
                        )
                        Text(
                            text = nextTrack?.title ?: "End of queue",
                            color = Color.White.copy(alpha = if (nextTrack != null) 0.92f else 0.55f),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    IconButton(onClick = onToggleShuffle, modifier = Modifier.size(36.dp).pressScale()) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (shuffleEnabled) Color.White else Color.White.copy(alpha = 0.44f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(onClick = onCycleRepeat, modifier = Modifier.size(36.dp).pressScale()) {
                        Icon(
                            imageVector = if (repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            contentDescription = "Repeat",
                            tint = if (repeatMode != RepeatMode.OFF) Color.White else Color.White.copy(alpha = 0.44f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }

    if (showOnlineLyricsDialog) {
        AlertDialog(
            onDismissRequest = { showOnlineLyricsDialog = false },
            modifier = Modifier.frostedGlass(
                cornerRadius = 28.dp,
                fillColor = GlassColors.ModalFill,
                elevated = true,
            ),
            containerColor = Color.Transparent,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = "Find Online Lyrics",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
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
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(28.dp))
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("Searching LRCLIB...", color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp)
                            }
                        }

                        lyricsSearchError != null -> {
                            Text(lyricsSearchError, color = GlassColors.HeartPink, fontSize = 13.sp)
                        }

                        lyricsSearchResults.isEmpty() -> {
                            Text("No lyrics found online for this song.", color = Color.White.copy(alpha = 0.60f), fontSize = 13.sp)
                        }

                        else -> {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(lyricsSearchResults, key = { it.id }) { res ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .restingGlassCard(cornerRadius = 16.dp, fillColor = GlassColors.FieldFill)
                                            .clickable {
                                                onSaveOnlineLyrics(res.detectedLanguage, res.lyrics)
                                                showOnlineLyricsDialog = false
                                            }
                                            .padding(12.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = res.trackName,
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = res.detectedLanguage,
                                                color = Color.White.copy(alpha = 0.78f),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                        Text(
                                            text = res.artistName,
                                            color = Color.White.copy(alpha = 0.55f),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = OnlineLyricsClient.stripTimestamps(res.lyrics)
                                                .lines()
                                                .filter { it.isNotBlank() }
                                                .take(2)
                                                .joinToString(" / "),
                                            color = Color.White.copy(alpha = 0.45f),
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
                    Text("Close", color = Color.White.copy(alpha = 0.8f))
                }
            },
        )
    }
}

@Composable
private fun QueueTabPane(
    sourceLabel: String,
    currentTrackKey: String,
    upNextTracks: List<Track>,
    onPlayTrack: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(vertical = 6.dp),
    ) {
        Text(
            text = "Up Next · From $sourceLabel",
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        if (upNextTracks.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No upcoming tracks in queue.",
                    color = Color.White.copy(alpha = 0.48f),
                    fontSize = 13.sp,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(upNextTracks, key = { idx, t -> "${t.relativeKey}_$idx" }) { _, item ->
                    val isActive = item.relativeKey == currentTrackKey
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isActive) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                            .clickable { onPlayTrack(item) }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AlbumArtBox(
                            contentUri = item.contentUri,
                            customCoverPath = item.customCoverPath,
                            size = 46.dp,
                            cornerRadius = 11.dp,
                            maxDecodePx = 128,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.artist,
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = formatDuration(item.durationMs),
                            color = Color.White.copy(alpha = 0.50f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

private data class SyncedLyricLine(
    val timeMs: Long,
    val text: String,
)

private val LRC_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]""")

private fun parseSyncedLyrics(content: String): List<SyncedLyricLine>? {
    if (content.isBlank()) return null
    val parsed = mutableListOf<SyncedLyricLine>()
    for (rawLine in content.lines()) {
        val matches = LRC_TAG_REGEX.findAll(rawLine).toList()
        if (matches.isEmpty()) continue
        val cleanText = rawLine.replace(LRC_TAG_REGEX, "").trim()
        for (m in matches) {
            val mins = m.groupValues[1].toLongOrNull() ?: continue
            val secs = m.groupValues[2].toLongOrNull() ?: continue
            val fracRaw = m.groupValues[3]
            val fracMs = when (fracRaw.length) {
                0 -> 0L
                1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                else -> fracRaw.take(3).toLongOrNull() ?: 0L
            }
            val timeMs = mins * 60_000L + secs * 1_000L + fracMs
            parsed.add(SyncedLyricLine(timeMs = timeMs, text = cleanText))
        }
    }
    if (parsed.size < 2) return null
    return parsed.sortedBy { it.timeMs }
}

private fun findActiveLyricIndex(lines: List<SyncedLyricLine>, positionMs: Long): Int {
    if (lines.isEmpty()) return -1
    val adjusted = positionMs + 180L
    var active = -1
    for (i in lines.indices) {
        if (lines[i].timeMs <= adjusted) active = i else break
    }
    return active
}

@Composable
private fun MultiLanguageLyricsPane(
    lyrics: List<LyricEntry>,
    positionMs: Long,
    onSeek: (Long) -> Unit,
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
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // Lyrics scroll area with smooth vertical edge fades and zero divider lines
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (lyrics.isEmpty()) {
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
                            text = "No lyrics saved for this song yet.",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        )
                        FrostedLyricPill(
                            label = "Find Online",
                            selected = true,
                            icon = Icons.Default.CloudDownload,
                            hazeState = hazeState,
                            onClick = onFindOnlineLyrics,
                        )
                    }
                }
            } else if (!sideBySide || lyrics.size < 2) {
                val active = lyrics.find { it.language == selectedLang } ?: lyrics.first()
                val syncedLines = remember(active.content) { parseSyncedLyrics(active.content) }

                if (syncedLines != null) {
                    val activeIdx = remember(syncedLines, positionMs) {
                        findActiveLyricIndex(syncedLines, positionMs)
                    }
                    val listState = rememberLazyListState()
                    LaunchedEffect(activeIdx) {
                        if (activeIdx >= 0) {
                            val target = (activeIdx - 2).coerceAtLeast(0)
                            listState.animateScrollToItem(target)
                        }
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalEdgeFade(topFraction = 0.10f, bottomFraction = 0.12f)
                            .padding(horizontal = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        item { Spacer(modifier = Modifier.height(24.dp)) }
                        itemsIndexed(syncedLines) { idx, line ->
                            val isCurrentLine = idx == activeIdx
                            val lineScale by animateFloatAsState(
                                targetValue = if (isCurrentLine) 1.03f else 1.0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                                label = "lyricLineScale",
                            )
                            val lineColor by animateColorAsState(
                                targetValue = if (isCurrentLine) Color.White else Color.White.copy(alpha = 0.36f),
                                animationSpec = tween(220),
                                label = "lyricLineColor",
                            )
                            Text(
                                text = line.text.ifBlank { "♪" },
                                color = lineColor,
                                fontSize = if (isCurrentLine) 24.sp else 17.sp,
                                fontWeight = if (isCurrentLine) FontWeight.Bold else FontWeight.Medium,
                                lineHeight = if (isCurrentLine) 32.sp else 24.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        scaleX = lineScale
                                        scaleY = lineScale
                                        transformOrigin = TransformOrigin(0f, 0.5f)
                                    }
                                    .clickable { onSeek(line.timeMs) }
                                    .padding(vertical = 2.dp),
                            )
                        }
                        item { Spacer(modifier = Modifier.height(52.dp)) }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalEdgeFade(topFraction = 0.08f, bottomFraction = 0.10f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 22.dp),
                    ) {
                        Text(
                            text = active.content,
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 16.sp,
                            lineHeight = 27.sp,
                        )
                    }
                }
            } else {
                val leftScroll = rememberScrollState()
                val rightScroll = rememberScrollState()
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
                                if (rightScroll.value != target) rightScroll.scrollTo(target)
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
                                if (leftScroll.value != target) leftScroll.scrollTo(target)
                            }
                        }
                }

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            for (entry in lyrics) {
                                FrostedLyricPill(
                                    label = entry.language,
                                    selected = entry.language == leftLang,
                                    hazeState = hazeState,
                                    onClick = { onSelectLeftLang(entry.language) },
                                )
                            }
                        }
                        val leftEntry = lyrics.find { it.language == leftLang } ?: lyrics.first()
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalEdgeFade(topFraction = 0.08f, bottomFraction = 0.10f)
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        activeSide = 1
                                    }
                                }
                                .verticalScroll(leftScroll)
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = OnlineLyricsClient.stripTimestamps(leftEntry.content),
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 13.5.sp,
                                lineHeight = 22.sp,
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            for (entry in lyrics) {
                                FrostedLyricPill(
                                    label = entry.language,
                                    selected = entry.language == rightLang,
                                    hazeState = hazeState,
                                    onClick = { onSelectRightLang(entry.language) },
                                )
                            }
                        }
                        val rightEntry = lyrics.find { it.language == rightLang } ?: lyrics.last()
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalEdgeFade(topFraction = 0.08f, bottomFraction = 0.10f)
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        activeSide = 2
                                    }
                                }
                                .verticalScroll(rightScroll)
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = OnlineLyricsClient.stripTimestamps(rightEntry.content),
                                color = Color.White.copy(alpha = 0.82f),
                                fontSize = 13.5.sp,
                                lineHeight = 22.sp,
                            )
                        }
                    }
                }
            }
        }

        // Floating Haze-blurred bottom pill bar (zero divider line)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (!sideBySide) {
                for (entry in lyrics) {
                    FrostedLyricPill(
                        label = entry.language,
                        selected = entry.language == selectedLang,
                        hazeState = hazeState,
                        onClick = { onSelectLang(entry.language) },
                    )
                }
            }
            if (lyrics.size >= 2) {
                FrostedLyricPill(
                    label = if (sideBySide) "Single" else "Side by Side",
                    selected = sideBySide,
                    icon = Icons.Default.ViewColumn,
                    hazeState = hazeState,
                    onClick = { onToggleSideBySide(!sideBySide) },
                )
                if (sideBySide) {
                    FrostedLyricPill(
                        label = "Sync",
                        selected = syncScroll,
                        icon = if (syncScroll) Icons.Default.Link else Icons.Default.LinkOff,
                        hazeState = hazeState,
                        onClick = onToggleSyncScroll,
                    )
                }
            }
            FrostedLyricPill(
                label = "Find Online",
                selected = false,
                icon = Icons.Default.CloudDownload,
                hazeState = hazeState,
                onClick = onFindOnlineLyrics,
            )
        }
    }
}

@Composable
private fun FrostedLyricPill(
    label: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    hazeState: HazeState? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(34.dp)
            .pressScale()
            .then(
                if (hazeState != null) {
                    Modifier.frostedCapsule(
                        fillColor = if (selected) GlassColors.ActivePillFill else GlassColors.SurfaceFill,
                        hazeState = hazeState,
                    )
                } else {
                    Modifier.frostedPill(active = selected)
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
                modifier = Modifier.size(13.dp),
            )
        }
        Text(
            text = label,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}
