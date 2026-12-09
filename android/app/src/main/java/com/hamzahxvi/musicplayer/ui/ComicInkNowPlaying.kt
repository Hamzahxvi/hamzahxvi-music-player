package com.hamzahxvi.musicplayer.ui

import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hamzahxvi.musicplayer.model.RepeatMode
import com.hamzahxvi.musicplayer.model.Track
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Monochrome Comic-Panel / Neo-Brutalist Now Playing screen matching the Comic Ink mockup.
 * Zero glassmorphism, zero gradients, zero soft blur shadows.
 */
@Composable
fun ComicInkNowPlayingView(
    track: Track,
    trackNumber: Int,
    nextTrack: Track?,
    upNextTracks: List<Track>,
    activeLyricLine: String,
    isPlaying: Boolean,
    isFavourite: Boolean,
    positionMs: Long,
    durationMs: Long,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    onClose: () -> Unit,
    onEditDetails: () -> Unit,
    onOpenFullLyrics: () -> Unit,
    onPlayTrack: ((Track) -> Unit)? = null,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavourite: () -> Unit,
) {
    val context = LocalContext.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVol = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volumeFrac by remember {
        mutableFloatStateOf(
            (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol.toFloat())
                .coerceIn(0f, 1f),
        )
    }

    var scrubPreviewMs by remember { mutableStateOf<Long?>(null) }
    val displayPos = scrubPreviewMs ?: positionMs
    val totalMs = if (durationMs > 0L) durationMs else track.durationMs
    var showQueueInline by remember { mutableStateOf(false) }

    val canvasBg = AppColors.Slate950
    val cardBg = AppColors.Slate900
    val ink = AppColors.Slate100
    val mutedInk = AppColors.Slate400
    val shadow = AppColors.ComicShadow
    val trackBg = AppColors.ComicTrackBg

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Top Bar: Back (left), NOW PLAYING header (center), Heart & Menu (right)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ComicPressableBox(
                onClick = onClose,
                modifier = Modifier.size(40.dp),
                cornerRadius = 12.dp,
                borderWidth = 2.dp,
                shadowOffset = 3.dp,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Back",
                    tint = ink,
                    modifier = Modifier.size(24.dp),
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "NOW PLAYING",
                    style = comicDisplayStyle(17.sp, ink),
                )
                Text(
                    text = "COMIC MUSIC PLAYER",
                    color = mutedInk,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ComicPressableBox(
                    onClick = onToggleFavourite,
                    modifier = Modifier.size(40.dp),
                    cornerRadius = 12.dp,
                    borderWidth = 2.dp,
                    shadowOffset = 3.dp,
                    containerColor = if (isFavourite) ink else cardBg,
                ) {
                    Icon(
                        imageVector = if (isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favourite",
                        tint = if (isFavourite) cardBg else ink,
                        modifier = Modifier.size(19.dp),
                    )
                }

                ComicPressableBox(
                    onClick = onEditDetails,
                    modifier = Modifier.size(40.dp),
                    cornerRadius = 12.dp,
                    borderWidth = 2.dp,
                    shadowOffset = 3.dp,
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreHoriz,
                        contentDescription = "Edit music details",
                        tint = ink,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        // 2. Centered Square Artwork Stage with Thick Border, Hard Shadow & TRACK #XX Pill Badge
        Box(
            modifier = Modifier
                .size(216.dp)
                .comicHardShadow(cornerRadius = 18.dp, offsetX = 5.dp, offsetY = 5.dp, shadowColor = shadow)
                .clip(RoundedCornerShape(18.dp))
                .background(cardBg)
                .border(2.5.dp, ink, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            AlbumArtBox(
                contentUri = track.contentUri,
                customCoverPath = track.customCoverPath,
                size = 216.dp,
                cornerRadius = 18.dp,
                maxDecodePx = 768,
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .comicHardShadow(cornerRadius = 999.dp, offsetX = 2.dp, offsetY = 2.dp, shadowColor = shadow)
                    .clip(RoundedCornerShape(999.dp))
                    .background(cardBg)
                    .border(2.dp, ink, RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "TRACK #${trackNumber.coerceAtLeast(1).toString().padStart(2, '0')}",
                    color = ink,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp,
                )
            }
        }

        // 3. Track Info: Bold Condensed Italic Title, Artist, Genre Pill + Compact Heart
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = track.title.uppercase(),
                style = comicDisplayStyle(23.sp, ink),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                text = track.artist.uppercase(),
                color = mutedInk,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )

            Row(
                modifier = Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .comicHardShadow(cornerRadius = 999.dp, offsetX = 3.dp, offsetY = 3.dp, shadowColor = shadow)
                        .clip(RoundedCornerShape(999.dp))
                        .background(cardBg)
                        .border(2.dp, ink, RoundedCornerShape(999.dp))
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = track.genre.trim().ifEmpty { "MUSIC" }.uppercase(),
                        color = ink,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.7.sp,
                    )
                }

                ComicPressableBox(
                    onClick = onToggleFavourite,
                    modifier = Modifier.size(30.dp),
                    cornerRadius = 9.dp,
                    borderWidth = 2.dp,
                    shadowOffset = 3.dp,
                    containerColor = if (isFavourite) ink else cardBg,
                ) {
                    Icon(
                        imageVector = if (isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favourite",
                        tint = if (isFavourite) cardBg else ink,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        // 4. Scrubber: Thick Bordered Pill Progress Bar with Ringed Thumb & Tabular Timestamps
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ComicPillSlider(
                fraction = if (totalMs > 0L) (displayPos.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f,
                onScrub = { frac -> scrubPreviewMs = (frac * totalMs).toLong() },
                onCommit = { frac ->
                    scrubPreviewMs = null
                    onSeek((frac * totalMs).toLong())
                },
                trackBg = trackBg,
                ink = ink,
                surface = cardBg,
                shadow = shadow,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatDuration(displayPos),
                    color = ink,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = formatDuration(totalMs),
                    color = mutedInk,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // 5. Transport Row: 5 Circular Comic Buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            ComicPressableBox(
                onClick = onToggleShuffle,
                modifier = Modifier.size(44.dp),
                cornerRadius = 999.dp,
                borderWidth = 2.dp,
                shadowOffset = 3.dp,
                containerColor = if (shuffleEnabled) ink else cardBg,
            ) {
                Icon(
                    imageVector = Icons.Default.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (shuffleEnabled) cardBg else ink,
                    modifier = Modifier.size(20.dp),
                )
            }

            ComicPressableBox(
                onClick = onPrevious,
                modifier = Modifier.size(48.dp),
                cornerRadius = 999.dp,
                borderWidth = 2.dp,
                shadowOffset = 3.dp,
            ) {
                Icon(
                    imageVector = Icons.Default.SkipPrevious,
                    contentDescription = "Previous",
                    tint = ink,
                    modifier = Modifier.size(24.dp),
                )
            }

            ComicPressableBox(
                onClick = onTogglePlayPause,
                modifier = Modifier.size(64.dp),
                cornerRadius = 999.dp,
                borderWidth = 2.5.dp,
                shadowOffset = 4.dp,
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = ink,
                    modifier = Modifier.size(30.dp),
                )
            }

            ComicPressableBox(
                onClick = onNext,
                modifier = Modifier.size(48.dp),
                cornerRadius = 999.dp,
                borderWidth = 2.dp,
                shadowOffset = 3.dp,
            ) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = "Next",
                    tint = ink,
                    modifier = Modifier.size(24.dp),
                )
            }

            ComicPressableBox(
                onClick = onCycleRepeat,
                modifier = Modifier.size(44.dp),
                cornerRadius = 999.dp,
                borderWidth = 2.dp,
                shadowOffset = 3.dp,
                containerColor = if (repeatMode != RepeatMode.OFF) ink else cardBg,
            ) {
                Icon(
                    imageVector = if (repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                    contentDescription = "Repeat",
                    tint = if (repeatMode != RepeatMode.OFF) cardBg else ink,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // 6. Audio Control Card: Volume Slider (left) + 5-Bar Vertical Pill EQ (right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .comicHardShadow(cornerRadius = 16.dp, offsetX = 4.dp, offsetY = 4.dp, shadowColor = shadow)
                .clip(RoundedCornerShape(16.dp))
                .background(cardBg)
                .border(2.5.dp, ink, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Volume",
                    tint = ink,
                    modifier = Modifier.size(20.dp),
                )
                ComicPillSlider(
                    fraction = volumeFrac,
                    onScrub = { frac ->
                        volumeFrac = frac
                        audioManager.setStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            (frac * maxVol).roundToInt().coerceIn(0, maxVol),
                            0,
                        )
                    },
                    onCommit = { frac ->
                        volumeFrac = frac
                        audioManager.setStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            (frac * maxVol).roundToInt().coerceIn(0, maxVol),
                            0,
                        )
                    },
                    trackBg = trackBg,
                    ink = ink,
                    surface = cardBg,
                    shadow = shadow,
                    barHeightDp = 7f,
                    thumbRadiusDp = 7.5f,
                    modifier = Modifier.weight(1f),
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ComicFiveBarEqualizer(
                    isPlaying = isPlaying,
                    ink = ink,
                    trackBg = trackBg,
                )
                Text(
                    text = "EQ: COMIC PUNCH",
                    color = ink,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.4.sp,
                )
            }
        }

        // 7. Up Next / Lyrics Card with Lyrics & Queue Pill Toggles
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .comicHardShadow(cornerRadius = 18.dp, offsetX = 4.dp, offsetY = 4.dp, shadowColor = shadow)
                .clip(RoundedCornerShape(18.dp))
                .background(cardBg)
                .border(2.5.dp, ink, RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "UP NEXT",
                style = comicDisplayStyle(15.sp, ink),
            )

            if (!showQueueInline) {
                if (nextTrack != null) {
                    Text(
                        text = "${nextTrack.title} — ${nextTrack.artist} (${formatDuration(nextTrack.durationMs)})",
                        color = ink,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = "End of queue",
                        color = mutedInk,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Text(
                    text = activeLyricLine.ifBlank { "Tap Lyrics to view or search time-synced lyrics..." },
                    color = mutedInk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(onClick = onOpenFullLyrics),
                )
            } else {
                if (upNextTracks.isEmpty()) {
                    Text(
                        text = "No upcoming tracks in queue.",
                        color = mutedInk,
                        fontSize = 12.sp,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (t in upNextTracks.take(4)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(trackBg)
                                    .border(1.5.dp, ink, RoundedCornerShape(10.dp))
                                    .clickable { onPlayTrack?.invoke(t) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = t.title,
                                        color = ink,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = t.artist,
                                        color = mutedInk,
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = formatDuration(t.durationMs),
                                    color = mutedInk,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ComicPressableBox(
                    onClick = onOpenFullLyrics,
                    cornerRadius = 999.dp,
                    borderWidth = 2.dp,
                    shadowOffset = 3.dp,
                    containerColor = if (!showQueueInline) cardBg else trackBg,
                ) {
                    Text(
                        text = "Lyrics",
                        color = ink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }

                ComicPressableBox(
                    onClick = { showQueueInline = !showQueueInline },
                    cornerRadius = 999.dp,
                    borderWidth = 2.dp,
                    shadowOffset = 3.dp,
                    containerColor = if (showQueueInline) ink else cardBg,
                ) {
                    Text(
                        text = "Queue",
                        color = if (showQueueInline) cardBg else ink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun ComicPillSlider(
    fraction: Float,
    onScrub: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    trackBg: Color,
    ink: Color,
    surface: Color,
    shadow: Color,
    modifier: Modifier = Modifier,
    barHeightDp: Float = 9f,
    thumbRadiusDp: Float = 10f,
) {
    var dragFrac by remember { mutableStateOf<Float?>(null) }
    val activeFrac = (dragFrac ?: fraction).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val f = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onCommit(f)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val f = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        dragFrac = f
                        onScrub(f)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val f = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        dragFrac = f
                        onScrub(f)
                    },
                    onDragEnd = {
                        val f = dragFrac ?: activeFrac
                        dragFrac = null
                        onCommit(f)
                    },
                    onDragCancel = { dragFrac = null },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val cy = size.height / 2f
            val barH = barHeightDp.dp.toPx()
            val thumbR = thumbRadiusDp.dp.toPx()
            val strokeW = 2.dp.toPx()
            val usableW = (w - thumbR * 2f).coerceAtLeast(1f)
            val startX = thumbR
            val thumbX = startX + usableW * activeFrac
            val r = CornerRadius(barH / 2f, barH / 2f)

            // Track background
            drawRoundRect(
                color = trackBg,
                topLeft = Offset(startX, cy - barH / 2f),
                size = Size(usableW, barH),
                cornerRadius = r,
            )
            // Filled progress
            val fillW = (thumbX - startX).coerceAtLeast(0f)
            if (fillW > 0f) {
                drawRoundRect(
                    color = ink,
                    topLeft = Offset(startX, cy - barH / 2f),
                    size = Size(fillW, barH),
                    cornerRadius = r,
                )
            }
            // Crisp comic border around track
            drawRoundRect(
                color = ink,
                topLeft = Offset(startX, cy - barH / 2f),
                size = Size(usableW, barH),
                cornerRadius = r,
                style = Stroke(width = strokeW),
            )
            // Hard offset shadow under ringed thumb
            val shadowOff = 2.dp.toPx()
            drawCircle(
                color = shadow,
                radius = thumbR,
                center = Offset(thumbX + shadowOff, cy + shadowOff),
            )
            // Ringed comic thumb
            drawCircle(
                color = surface,
                radius = thumbR,
                center = Offset(thumbX, cy),
            )
            drawCircle(
                color = ink,
                radius = thumbR,
                center = Offset(thumbX, cy),
                style = Stroke(width = 3.2.dp.toPx()),
            )
            drawCircle(
                color = ink,
                radius = thumbR * 0.36f,
                center = Offset(thumbX, cy),
            )
        }
    }
}

@Composable
private fun ComicFiveBarEqualizer(
    isPlaying: Boolean,
    ink: Color,
    trackBg: Color,
) {
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            phase += 0.24f
            delay(50L)
        }
    }
    val baseLevels = listOf(0.42f, 0.78f, 0.56f, 0.84f, 0.48f)

    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(34.dp),
    ) {
        for (i in 0 until 5) {
            val level = if (isPlaying) {
                val wave = abs(sin(phase + i * 0.95f + PI.toFloat() * 0.2f * i))
                (0.24f + wave * 0.70f).coerceIn(0.22f, 0.94f)
            } else {
                baseLevels[i]
            }
            Box(
                modifier = Modifier
                    .width(9.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(trackBg)
                    .border(2.dp, ink, RoundedCornerShape(999.dp))
                    .padding(1.5.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(level)
                        .clip(RoundedCornerShape(999.dp))
                        .background(ink),
                )
            }
        }
    }
}
