package com.hamzahxvi.musicplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
    @Suppress("UNUSED_PARAMETER") nextTrack: Track? = null,
    upNextTracks: List<Track> = emptyList(),
    onPlayQueueTrack: ((Track) -> Unit)? = null,
) {
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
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

    BackHandler(enabled = true) {
        when {
            showOnlineLyricsDialog -> showOnlineLyricsDialog = false
            activeTab != NowPlayingTab.DETAILS -> activeTab = NowPlayingTab.DETAILS
            else -> onClose()
        }
    }

    val totalMs = if (durationMs > 0L) durationMs else track.durationMs
    var scrubPreviewMs by remember { mutableStateOf<Long?>(null) }
    val displayPos = scrubPreviewMs ?: positionMs
    val ambientTint = rememberAmbientTintColor(track)
    val npHazeState = remember { HazeState() }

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
            // Top Bar: Floating Circular Dismiss | Sliding Details/Lyrics/Queue Haze Pill | Edit
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .pressScale()
                        .frostedCapsule(hazeState = npHazeState)
                        .clickable {
                            if (activeTab != NowPlayingTab.DETAILS) {
                                activeTab = NowPlayingTab.DETAILS
                            } else {
                                onClose()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Minimize player",
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(22.dp),
                    )
                }

                // Animated Sliding 3-Tab Haze Segmented Pill
                val tabEntries = NowPlayingTab.entries
                val activeTabIdx = tabEntries.indexOf(activeTab).coerceAtLeast(0)
                BoxWithConstraints(
                    modifier = Modifier
                        .width(210.dp)
                        .height(38.dp)
                        .frostedCapsule(hazeState = npHazeState)
                        .padding(3.dp),
                ) {
                    val segWidth = maxWidth / tabEntries.size
                    val (pillStart, pillEnd) = rememberCoupledTabPillBounds(activeTabIdx, tabEntries.size)
                    val pillOffset = segWidth * pillStart
                    val pillWidth = segWidth * (pillEnd - pillStart).coerceAtLeast(1f)
                    val stretchDelta = (pillEnd - pillStart - 1f).coerceAtLeast(0f)

                    Box(
                        modifier = Modifier
                            .offset(x = pillOffset)
                            .width(pillWidth)
                            .fillMaxHeight()
                            .travelingLensPill(stretchDelta),
                    )

                    Row(modifier = Modifier.fillMaxSize()) {
                        tabEntries.forEach { tab ->
                            val selected = activeTab == tab
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .clickable { activeTab = tab },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = tab.label,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.56f),
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .pressScale()
                        .frostedCapsule(hazeState = npHazeState)
                        .clickable(onClick = onEditDetails),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit song details",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Main Body: Smooth crossfade + subtle vertical slide between Details | Lyrics | Queue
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
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            // Large 300.dp rounded-3xl artwork with soft colored ambient shadow
                            Box(
                                modifier = Modifier
                                    .size(300.dp)
                                    .shadow(
                                        elevation = 28.dp,
                                        shape = RoundedCornerShape(28.dp),
                                        ambientColor = ambientTint,
                                        spotColor = ambientTint,
                                    ),
                            ) {
                                AlbumArtBox(
                                    contentUri = track.contentUri,
                                    customCoverPath = track.customCoverPath,
                                    size = 300.dp,
                                    cornerRadius = 28.dp,
                                    maxDecodePx = 720,
                                )
                            }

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
                                    Spacer(modifier = Modifier.height(4.dp))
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
                                        )
                                        .clickable(onClick = onToggleFavourite),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = "Favourite",
                                        tint = if (isFavourite) GlassColors.HeartPink else Color.White.copy(alpha = 0.72f),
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

            Spacer(modifier = Modifier.height(6.dp))

            // Completely borderless scrubber & transport controls floating over the ambient wash
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ModernSeekBar(
                    positionMs = displayPos,
                    durationMs = totalMs,
                    onScrubPreview = { scrubPreviewMs = it },
                    onSeek = onSeek,
                    isLightSurface = false,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatDuration(displayPos),
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = formatDuration(totalMs),
                        color = Color.White.copy(alpha = 0.50f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onToggleShuffle, modifier = Modifier.size(44.dp).pressScale()) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (shuffleEnabled) Color.White else Color.White.copy(alpha = 0.44f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    IconButton(onClick = onPrevious, modifier = Modifier.size(50.dp).pressScale()) {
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
                    IconButton(onClick = onNext, modifier = Modifier.size(50.dp).pressScale()) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    IconButton(onClick = onCycleRepeat, modifier = Modifier.size(44.dp).pressScale()) {
                        Icon(
                            imageVector = if (repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            contentDescription = "Repeat",
                            tint = if (repeatMode != RepeatMode.OFF) Color.White else Color.White.copy(alpha = 0.44f),
                            modifier = Modifier.size(22.dp),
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
