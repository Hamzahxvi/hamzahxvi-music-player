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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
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
    trackNumber: Int = 1,
    nextTrack: Track? = null,
    upNextTracks: List<Track> = emptyList(),
    onPlayQueueTrack: ((Track) -> Unit)? = null,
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

    if ((AppColors.IsComicInk || AppColors.IsGlacialCadence) && !showLyricsView) {
        val activeEntry = lyrics.find { it.language == selectedLang } ?: lyrics.firstOrNull()
        val (prevLine, currLine, nextLine) = remember(activeEntry?.content, displayPos) {
            val content = activeEntry?.content.orEmpty()
            val synced = parseSyncedLyrics(content)
            if (synced != null) {
                val activeIdx = findActiveLyricIndex(synced, displayPos)
                val centerIdx = if (activeIdx < 0) 0 else activeIdx
                val prev = if (centerIdx > 0) synced[centerIdx - 1].text.ifBlank { "♪" } else ""
                val curr = synced.getOrNull(centerIdx)?.text?.ifBlank { "♪" } ?: ""
                val next = synced.getOrNull(centerIdx + 1)?.text?.ifBlank { "♪" } ?: ""
                Triple(prev, curr, next)
            } else {
                val plain = OnlineLyricsClient.stripTimestamps(content)
                    .lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                if (plain.isNotEmpty()) {
                    Triple(
                        plain.getOrNull(0) ?: "",
                        plain.getOrNull(1) ?: plain.getOrNull(0) ?: "",
                        plain.getOrNull(2) ?: "",
                    )
                } else {
                    Triple("", "", "")
                }
            }
        }
        if (AppColors.IsGlacialCadence) {
            GlacialCadenceNowPlayingView(
                track = track,
                prevLyricLine = prevLine,
                currLyricLine = currLine,
                nextLyricLine = nextLine,
                isPlaying = isPlaying,
                isFavourite = isFavourite,
                positionMs = positionMs,
                durationMs = durationMs,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode,
                onClose = onClose,
                onEditDetails = onEditDetails,
                onOpenFullLyrics = { showLyricsView = true },
                onTogglePlayPause = onTogglePlayPause,
                onPrevious = onPrevious,
                onNext = onNext,
                onSeek = onSeek,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeat = onCycleRepeat,
                onToggleFavourite = onToggleFavourite,
            )
        } else {
            ComicInkNowPlayingView(
                track = track,
                trackNumber = trackNumber,
                prevLyricLine = prevLine,
                currLyricLine = currLine,
                nextLyricLine = nextLine,
                isPlaying = isPlaying,
                isFavourite = isFavourite,
                positionMs = positionMs,
                durationMs = durationMs,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode,
                onClose = onClose,
                onEditDetails = onEditDetails,
                onOpenFullLyrics = { showLyricsView = true },
                onTogglePlayPause = onTogglePlayPause,
                onPrevious = onPrevious,
                onNext = onNext,
                onSeek = onSeek,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeat = onCycleRepeat,
                onToggleFavourite = onToggleFavourite,
            )
        }
        return
    }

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
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = {
                    if (showLyricsView) showLyricsView = false else onClose()
                },
            ) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = if (showLyricsView) "Back to Now Playing" else "Minimize player",
                    tint = AppColors.Slate200,
                )
            }

            if (!showLyricsView) {
                Text(
                    text = "NOW PLAYING",
                    color = AppColors.Teal400,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.5.sp,
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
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
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (showLyricsView) AppColors.Teal500.copy(alpha = 0.22f) else AppColors.Slate900.copy(alpha = 0.72f))
                        .border(
                            1.dp,
                            if (showLyricsView) AppColors.Teal500.copy(alpha = 0.55f) else AppColors.Slate800,
                            RoundedCornerShape(10.dp),
                        )
                        .clickable { showLyricsView = !showLyricsView }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            imageVector = Icons.Default.Lyrics,
                            contentDescription = "Toggle Lyrics",
                            tint = if (showLyricsView) AppColors.Teal300 else AppColors.Slate400,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "Lyrics",
                            color = if (showLyricsView) AppColors.Teal300 else AppColors.Slate300,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        AnimatedContent(
            targetState = showLyricsView,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "nowPlayingBody",
        ) { lyricsVisible ->
        if (lyricsVisible) {
            MultiLanguageLyricsPane(
                track = track,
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
        } else {
            val activeLyricEntry = remember(lyrics, selectedLang) {
                lyrics.find { it.language == selectedLang } ?: lyrics.firstOrNull()
            }
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                // Song Cover Image
                AlbumArtBox(
                    contentUri = track.contentUri,
                    customCoverPath = track.customCoverPath,
                    size = 236.dp,
                    cornerRadius = 22.dp,
                    maxDecodePx = 640,
                )

                // Song Title + Artist + Circular Outlined Favourite Heart
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            color = AppColors.Slate100,
                            fontSize = 22.sp,
                            fontFamily = EditorialSerif,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = track.artist,
                            color = AppColors.Slate400,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(AppColors.Slate900.copy(alpha = 0.55f))
                            .border(1.dp, AppColors.Slate700.copy(alpha = 0.85f), CircleShape)
                            .clickable(onClick = onToggleFavourite),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favourite",
                            tint = if (isFavourite) AppColors.Teal400 else AppColors.Slate300,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // Compact 3-Line Synced Lyrics Preview Card (Tap to open Full Lyrics)
                CompactThreeLineLyricsCard(
                    lyricContent = activeLyricEntry?.content,
                    positionMs = displayPos,
                    onClick = { showLyricsView = true },
                )
            }
        }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Open, Modern Controls Floating Directly Over the Ambient Digital Equalizer
        val isLightUi = AppColors.IsLight
        val primaryCtrlTint = if (isLightUi) Color(0xFF14171F) else Color.White
        val accentCtrlTint = if (isLightUi) Color(0xFF14171F) else Color(0xFFEDE2CF)
        val mutedCtrlTint = if (isLightUi) Color(0xFF14171F).copy(alpha = 0.45f) else Color.White.copy(alpha = 0.52f)
        val playBtnBg = if (isLightUi) Color(0xFF181C24) else Color(0xFFEDE2CF)
        val playBtnIcon = if (isLightUi) Color(0xFFFAF9F6) else Color(0xFF0A0C10)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ModernSeekBar(
                positionMs = displayPos,
                durationMs = totalMs,
                onScrubPreview = { scrubPreviewMs = it },
                onSeek = onSeek,
                isLightSurface = isLightUi,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(formatDuration(displayPos), color = primaryCtrlTint.copy(alpha = 0.86f), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                Text(formatDuration(totalMs), color = primaryCtrlTint.copy(alpha = 0.62f), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onToggleShuffle, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (shuffleEnabled) accentCtrlTint else mutedCtrlTint,
                        modifier = Modifier.size(22.dp),
                    )
                }
                IconButton(onClick = onPrevious, modifier = Modifier.size(50.dp)) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Previous",
                        tint = primaryCtrlTint,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(playBtnBg)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = playBtnIcon,
                        modifier = Modifier.size(32.dp),
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(50.dp)) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Next",
                        tint = primaryCtrlTint,
                        modifier = Modifier.size(32.dp),
                    )
                }
                IconButton(onClick = onCycleRepeat, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = if (repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = "Repeat",
                        tint = if (repeatMode != RepeatMode.OFF) accentCtrlTint else mutedCtrlTint,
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
                                            text = OnlineLyricsClient.stripTimestamps(res.lyrics).lines().filter { it.isNotBlank() }.take(2).joinToString(" / "),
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
    val isLight = AppColors.IsLight
    val glassFill = if (isLight) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.72f),
                Color.White.copy(alpha = 0.46f),
                Color(0xFFE8ECF2).copy(alpha = 0.54f),
            ),
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.16f),
                Color(0xFF1A1D26).copy(alpha = 0.40f),
                Color(0xFF0E1016).copy(alpha = 0.52f),
            ),
        )
    }
    val glassBorder = if (isLight) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.92f),
                Color(0xFF181C24).copy(alpha = 0.18f),
            ),
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.38f),
                Color.White.copy(alpha = 0.12f),
                Color.White.copy(alpha = 0.22f),
            ),
        )
    }
    val highlightFill = if (isLight) {
        Brush.horizontalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.70f),
                Color(0xFF181C24).copy(alpha = 0.08f),
            ),
        )
    } else {
        Brush.horizontalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.18f),
                Color.White.copy(alpha = 0.09f),
            ),
        )
    }
    val highlightBorder = if (isLight) Color(0xFF181C24).copy(alpha = 0.16f) else Color.White.copy(alpha = 0.26f)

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
            .clip(RoundedCornerShape(20.dp))
            .background(glassFill)
            .border(1.dp, glassBorder, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!hasLyrics) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.Lyrics,
                    contentDescription = null,
                    tint = AppColors.Slate400,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Tap to view or find lyrics",
                    color = AppColors.Slate300,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        } else {
            // Line 1: Previous lyric line (dimmed)
            Text(
                text = prevLine.ifEmpty { " " },
                color = AppColors.Slate400.copy(alpha = 0.62f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp),
            )

            // Line 2: Active lyric line (frosted glass pill + bold)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(highlightFill)
                    .border(0.8.dp, highlightBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                Text(
                    text = currLine,
                    color = AppColors.Slate100,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Line 3: Next lyric line
            Text(
                text = nextLine.ifEmpty { " " },
                color = AppColors.Slate300.copy(alpha = 0.85f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

@Composable
private fun MultiLanguageLyricsPane(
    track: Track,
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
    val isLight = AppColors.IsLight
    val isComic = AppColors.IsComicInk
    val isGlacial = AppColors.IsGlacialCadence
    val paneGlassFill = if (isLight) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.74f),
                Color.White.copy(alpha = 0.52f),
                Color(0xFFE8ECF2).copy(alpha = 0.58f),
            ),
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.14f),
                Color(0xFF141720).copy(alpha = 0.44f),
                Color(0xFF0C0E14).copy(alpha = 0.58f),
            ),
        )
    }
    val paneGlassBorder = if (isLight) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.92f),
                Color(0xFF181C24).copy(alpha = 0.18f),
            ),
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.34f),
                Color.White.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.20f),
            ),
        )
    }
    val paneDividerColor = when {
        isComic -> AppColors.Slate100
        isGlacial -> Color(0x40A5D8FF)
        isLight -> Color(0xFF181C24).copy(alpha = 0.12f)
        else -> Color.White.copy(alpha = 0.14f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isComic) {
                    Modifier
                        .comicHardShadow(cornerRadius = 18.dp, offsetX = 4.dp, offsetY = 4.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(AppColors.Slate900)
                        .border(2.5.dp, AppColors.Slate100, RoundedCornerShape(18.dp))
                } else if (isGlacial) {
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF162338))
                        .border(1.dp, Color(0x40A5D8FF), RoundedCornerShape(12.dp))
                } else {
                    Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .background(paneGlassFill)
                        .border(1.dp, paneGlassBorder, RoundedCornerShape(22.dp))
                },
            ),
    ) {
        // Song Image + Title + Artist Header above Lyrics
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AlbumArtBox(
                contentUri = track.contentUri,
                customCoverPath = track.customCoverPath,
                size = 50.dp,
                cornerRadius = 11.dp,
                maxDecodePx = 192,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = AppColors.Slate100,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = track.artist,
                    color = AppColors.Slate400,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            ModePill(
                label = "Find Online",
                selected = false,
                icon = Icons.Default.CloudDownload,
                onClick = onFindOnlineLyrics,
            )
        }

        // Secondary Toolbar only when multi-language options exist
        if (lyrics.size >= 2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ModePill(
                    label = "Single",
                    selected = !sideBySide,
                    onClick = { onToggleSideBySide(false) },
                )
                ModePill(
                    label = "Side by Side",
                    selected = sideBySide,
                    icon = Icons.Default.ViewColumn,
                    onClick = { onToggleSideBySide(true) },
                )
                if (sideBySide) {
                    ModePill(
                        label = "Sync",
                        selected = syncScroll,
                        icon = if (syncScroll) Icons.Default.Link else Icons.Default.LinkOff,
                        onClick = onToggleSyncScroll,
                    )
                }
            }
        }

        HorizontalDivider(color = paneDividerColor)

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
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(syncedLines) { idx, line ->
                        val isCurrentLine = idx == activeIdx
                        val isPastLine = activeIdx >= 0 && idx < activeIdx
                        val activeHighlightBg = if (AppColors.IsLight) {
                            Color(0xFF181C24).copy(alpha = 0.09f)
                        } else {
                            Color.White.copy(alpha = 0.11f)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isCurrentLine) activeHighlightBg else Color.Transparent,
                                )
                                .clickable { onSeek(line.timeMs) }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = line.text.ifBlank { "♪" },
                                color = when {
                                    isCurrentLine -> AppColors.Slate100
                                    isPastLine -> AppColors.Slate400.copy(alpha = 0.50f)
                                    else -> AppColors.Slate300.copy(alpha = 0.80f)
                                },
                                fontSize = if (isCurrentLine) 18.sp else 14.5.sp,
                                fontWeight = if (isCurrentLine) FontWeight.Bold else FontWeight.Medium,
                                lineHeight = if (isCurrentLine) 26.sp else 22.sp,
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(60.dp)) }
                }
            } else {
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
                            text = OnlineLyricsClient.stripTimestamps(leftEntry.content),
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
                            text = OnlineLyricsClient.stripTimestamps(rightEntry.content),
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
