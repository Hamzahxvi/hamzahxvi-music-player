package com.hamzahxvi.musicplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.Color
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

    Box(modifier = Modifier.fillMaxSize()) {
        AppBackdropLayer(currentTrack = track)
        DigitalEqualizerBackdrop(
            isPlaying = isPlaying,
            seedKey = track.relativeKey,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            // Top Bar: Minimize | Frosted 3-Tab Segmented Pill (Details / Lyrics / Queue) | Edit
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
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
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(22.dp),
                    )
                }

                // 3-Tab Frosted Segmented Control
                Row(
                    modifier = Modifier
                        .frostedCapsule(fillColor = Color.White.copy(alpha = 0.07f), borderColor = GlassColors.RimBorder)
                        .padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    NowPlayingTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        val pillBg by animateColorAsState(
                            targetValue = if (selected) GlassColors.ActivePillFill else Color.Transparent,
                            animationSpec = tween(200),
                            label = "npTabBg",
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(pillBg)
                                .border(
                                    width = if (selected) 1.dp else 0.dp,
                                    color = if (selected) GlassColors.ActivePillBorder else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { activeTab = tab }
                                .padding(horizontal = 13.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tab.label,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.58f),
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
                        .clickable(onClick = onEditDetails),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit song details",
                        tint = Color.White.copy(alpha = 0.82f),
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Main Body: Details | Lyrics | Queue
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                modifier = Modifier.weight(1f),
                label = "nowPlayingBody",
            ) { tab ->
                when (tab) {
                    NowPlayingTab.DETAILS -> {
                        val activeLyricEntry = remember(lyrics, selectedLang) {
                            lyrics.find { it.language == selectedLang } ?: lyrics.firstOrNull()
                        }
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            AlbumArtBox(
                                contentUri = track.contentUri,
                                customCoverPath = track.customCoverPath,
                                size = 256.dp,
                                cornerRadius = 24.dp,
                                maxDecodePx = 640,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        color = Color.White,
                                        fontSize = 22.sp,
                                        fontFamily = EditorialSerif,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = track.artist,
                                        color = Color.White.copy(alpha = 0.62f),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .frostedCapsule(
                                            fillColor = if (isFavourite) GlassColors.HeartPink.copy(alpha = 0.16f) else GlassColors.PillFill,
                                            borderColor = if (isFavourite) GlassColors.HeartPink.copy(alpha = 0.35f) else GlassColors.SubtleBorder,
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

                            CompactThreeLineLyricsCard(
                                lyricContent = activeLyricEntry?.content,
                                positionMs = displayPos,
                                onClick = { activeTab = NowPlayingTab.LYRICS },
                            )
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
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    NowPlayingTab.QUEUE -> {
                        QueueTabPane(
                            sourceLabel = queueSourceLabel,
                            upNextTracks = upNextTracks,
                            onPlayTrack = { t -> onPlayQueueTrack?.invoke(t) },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Bottom Frosted Transport Controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .frostedGlass(cornerRadius = 26.dp, fillColor = GlassColors.CardFill)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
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
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onToggleShuffle, modifier = Modifier.size(42.dp)) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (shuffleEnabled) Color.White else Color.White.copy(alpha = 0.45f),
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    IconButton(onClick = onPrevious, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable(onClick = onTogglePlayPause),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color(0xFF0A0B0E),
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    IconButton(onClick = onCycleRepeat, modifier = Modifier.size(42.dp)) {
                        Icon(
                            imageVector = if (repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            contentDescription = "Repeat",
                            tint = if (repeatMode != RepeatMode.OFF) Color.White else Color.White.copy(alpha = 0.45f),
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
            }
        }
    }

    if (showOnlineLyricsDialog) {
        AlertDialog(
            onDismissRequest = { showOnlineLyricsDialog = false },
            containerColor = GlassColors.ModalFill,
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
                                            .frostedGlass(cornerRadius = 16.dp, fillColor = GlassColors.FieldFill)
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
    upNextTracks: List<Track>,
    onPlayTrack: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .frostedGlass(cornerRadius = 24.dp, fillColor = GlassColors.CardFill)
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Text(
            text = "From $sourceLabel",
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
        )
        Spacer(modifier = Modifier.height(6.dp))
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onPlayTrack(item) }
                            .padding(horizontal = 6.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AlbumArtBox(
                            contentUri = item.contentUri,
                            customCoverPath = item.customCoverPath,
                            size = 44.dp,
                            cornerRadius = 10.dp,
                            maxDecodePx = 128,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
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
private fun CompactThreeLineLyricsCard(
    lyricContent: String?,
    positionMs: Long,
    onClick: () -> Unit,
) {
    val syncedLines = remember(lyricContent) {
        lyricContent?.let { parseSyncedLyrics(it) }
    }
    val plainLines = remember(lyricContent) {
        if (lyricContent.isNullOrBlank()) {
            emptyList()
        } else {
            OnlineLyricsClient.stripTimestamps(lyricContent)
                .lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }
    }

    val (prevLine, currLine, nextLine) = remember(syncedLines, plainLines, positionMs) {
        if (syncedLines != null) {
            val activeIdx = findActiveLyricIndex(syncedLines, positionMs)
            val centerIdx = if (activeIdx < 0) 0 else activeIdx
            val prev = if (centerIdx > 0) syncedLines[centerIdx - 1].text.ifBlank { "♪" } else ""
            val curr = syncedLines.getOrNull(centerIdx)?.text?.ifBlank { "♪" } ?: ""
            val next = syncedLines.getOrNull(centerIdx + 1)?.text?.ifBlank { "♪" } ?: ""
            Triple(prev, curr, next)
        } else if (plainLines.isNotEmpty()) {
            Triple(
                plainLines.getOrNull(0) ?: "",
                plainLines.getOrNull(1) ?: plainLines.getOrNull(0) ?: "",
                plainLines.getOrNull(2) ?: "",
            )
        } else {
            Triple("", "", "")
        }
    }

    val hasLyrics = currLine.isNotEmpty() || prevLine.isNotEmpty() || nextLine.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .frostedGlass(cornerRadius = 22.dp, fillColor = GlassColors.CardFill)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (!hasLyrics) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.Lyrics,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Tap to view or find lyrics",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        } else {
            Text(
                text = prevLine.ifEmpty { " " },
                color = Color.White.copy(alpha = 0.36f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = currLine,
                color = Color.White,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = nextLine.ifEmpty { " " },
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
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
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .frostedGlass(cornerRadius = 24.dp, fillColor = GlassColors.CardFill),
    ) {
        // Lyrics content with smooth vertical edge fade masks (no hard dividers)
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
                        verticalArrangement = Arrangement.spacedBy(10.dp),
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
                            .padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        item { Spacer(modifier = Modifier.height(22.dp)) }
                        itemsIndexed(syncedLines) { idx, line ->
                            val isCurrentLine = idx == activeIdx
                            Text(
                                text = line.text.ifBlank { "♪" },
                                color = if (isCurrentLine) Color.White else Color.White.copy(alpha = 0.38f),
                                fontSize = if (isCurrentLine) 20.sp else 16.sp,
                                fontWeight = if (isCurrentLine) FontWeight.Bold else FontWeight.Medium,
                                lineHeight = if (isCurrentLine) 28.sp else 23.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSeek(line.timeMs) }
                                    .padding(vertical = 2.dp),
                            )
                        }
                        item { Spacer(modifier = Modifier.height(48.dp)) }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalEdgeFade(topFraction = 0.08f, bottomFraction = 0.10f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                    ) {
                        Text(
                            text = active.content,
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 15.5.sp,
                            lineHeight = 26.sp,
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
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                                .padding(horizontal = 6.dp, vertical = 10.dp),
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
                                .padding(horizontal = 6.dp, vertical = 10.dp),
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

        // Seamless bottom frosted pill bar (no hard divider line)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (!sideBySide) {
                for (entry in lyrics) {
                    FrostedLyricPill(
                        label = entry.language,
                        selected = entry.language == selectedLang,
                        onClick = { onSelectLang(entry.language) },
                    )
                }
            }
            if (lyrics.size >= 2) {
                FrostedLyricPill(
                    label = if (sideBySide) "Single" else "Side by Side",
                    selected = sideBySide,
                    icon = Icons.Default.ViewColumn,
                    onClick = { onToggleSideBySide(!sideBySide) },
                )
                if (sideBySide) {
                    FrostedLyricPill(
                        label = "Sync",
                        selected = syncScroll,
                        icon = if (syncScroll) Icons.Default.Link else Icons.Default.LinkOff,
                        onClick = onToggleSyncScroll,
                    )
                }
            }
            FrostedLyricPill(
                label = "Find Online",
                selected = false,
                icon = Icons.Default.CloudDownload,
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
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .frostedPill(active = selected)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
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
            color = if (selected) Color.White else Color.White.copy(alpha = 0.68f),
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}
