package com.hamzahxvi.musicplayer.ui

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hamzahxvi.musicplayer.model.RepeatMode
import com.hamzahxvi.musicplayer.model.Track
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val GlacialIceBorder = Color(0x40A5D8FF)
private val GlacialIceGlow = Color(0xFF88CCF1)
private val GlacialIceBright = Color(0xFFB8E1FF)
private val GlacialGold = Color(0xFFC8B282)
private val GlacialText = Color(0xFFF0F4F8)
private val GlacialMuted = Color(0xFF8FA3BF)
private val GlacialUnplayed = Color(0xFF263752)

private val ChamferHexShape = GenericShape { size, _ ->
    val cut = size.height * 0.34f
    moveTo(cut, 0f)
    lineTo(size.width - cut, 0f)
    lineTo(size.width, size.height / 2f)
    lineTo(size.width - cut, size.height)
    lineTo(cut, size.height)
    lineTo(0f, size.height / 2f)
    close()
}

/**
 * Aristocratic tactical minimalism Now Playing screen for the Glacial Cadence theme.
 */
@Composable
fun GlacialCadenceNowPlayingView(
    track: Track,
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
    var scrubPreviewMs by remember { mutableStateOf<Long?>(null) }
    val displayPos = scrubPreviewMs ?: positionMs
    val totalMs = if (durationMs > 0L) durationMs else track.durationMs

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0B121E), Color(0xFF0F1929), Color(0xFF131E30)),
                ),
            ),
    ) {
        // Subtle top-center glacial luminescence
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x2288CCF1), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.22f),
                    radius = size.width * 0.85f,
                ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Top Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF162338))
                        .border(1.dp, GlacialIceBorder, RoundedCornerShape(8.dp))
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = GlacialIceBright,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "GLACIAL CADENCE",
                        style = glacialSerifStyle(14.sp, GlacialText),
                    )
                    Text(
                        text = "CRYO RESONANCE · HI-RES",
                        color = GlacialMuted,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF162338))
                            .border(
                                1.dp,
                                if (isFavourite) GlacialGold else GlacialIceBorder,
                                RoundedCornerShape(8.dp),
                            )
                            .clickable(onClick = onToggleFavourite),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favourite",
                            tint = if (isFavourite) GlacialGold else GlacialIceBright,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF162338))
                            .border(1.dp, GlacialIceBorder, RoundedCornerShape(8.dp))
                            .clickable(onClick = onEditDetails),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreHoriz,
                            contentDescription = "Edit details",
                            tint = GlacialIceBright,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // 2. Double-Trim Album Frame (outer ice-blue + inner champagne gold + diamond ticks)
            Box(
                modifier = Modifier
                    .size(228.dp)
                    .background(Color(0xCC0E1726), RoundedCornerShape(6.dp))
                    .border(1.dp, Color(0x7088CCF1), RoundedCornerShape(6.dp))
                    .padding(6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(1.2.dp, GlacialGold, RoundedCornerShape(3.dp))
                        .padding(2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AlbumArtBox(
                        contentUri = track.contentUri,
                        customCoverPath = track.customCoverPath,
                        size = 212.dp,
                        cornerRadius = 2.dp,
                        maxDecodePx = 768,
                    )
                }

                // Subtle glowing ice diamond ticks on left and right edges
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(7.dp)
                        .rotate(45f)
                        .background(GlacialIceBright)
                        .border(0.8.dp, GlacialGold),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(7.dp)
                        .rotate(45f)
                        .background(GlacialIceBright)
                        .border(0.8.dp, GlacialGold),
                )
            }

            // 3. Classical Serif Track Title + Manrope Artist Subtitle
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = track.title,
                    style = glacialSerifStyle(20.sp, GlacialText),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = track.artist,
                    color = GlacialMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }

            // 4. Luminous Ice-Blue Waveform Scrubber with Glowing Diamond Playhead
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                GlacialWaveformScrubber(
                    seedKey = track.relativeKey,
                    fraction = if (totalMs > 0L) (displayPos.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f,
                    onScrub = { frac -> scrubPreviewMs = (frac * totalMs).toLong() },
                    onCommit = { frac ->
                        scrubPreviewMs = null
                        onSeek((frac * totalMs).toLong())
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        text = "${formatDuration(displayPos)} / ${formatDuration(totalMs)}",
                        color = GlacialMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // 5. Compact Chamfered Hexagonal Tactical Transport Dock
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                // Left glowing diamond tip
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .rotate(45f)
                        .background(GlacialIceBright),
                )
                Spacer(modifier = Modifier.width(6.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(64.dp)
                        .clip(ChamferHexShape)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFF15243A), Color(0xFF0E1726)),
                            ),
                        )
                        .border(1.dp, Color(0x55A5D8FF), ChamferHexShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous",
                            tint = GlacialIceBright,
                            modifier = Modifier
                                .size(24.dp)
                                .clickable(onClick = onPrevious),
                        )

                        // Central Oversized Gold-Bordered Diamond Play/Pause Button
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .rotate(45f)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(Color(0xFF1C2D47), Color(0xFF101B2E)),
                                    ),
                                    RoundedCornerShape(3.dp),
                                )
                                .border(1.5.dp, GlacialGold, RoundedCornerShape(3.dp))
                                .clickable(onClick = onTogglePlayPause),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = GlacialGold,
                                modifier = Modifier
                                    .size(22.dp)
                                    .rotate(-45f),
                            )
                        }

                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next",
                            tint = GlacialIceBright,
                            modifier = Modifier
                                .size(24.dp)
                                .clickable(onClick = onNext),
                        )

                        // Thin vertical hairline divider
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(22.dp)
                                .background(GlacialIceBorder),
                        )

                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (shuffleEnabled) GlacialIceGlow else GlacialMuted,
                            modifier = Modifier
                                .size(19.dp)
                                .clickable(onClick = onToggleShuffle),
                        )

                        Icon(
                            imageVector = if (repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            contentDescription = "Repeat",
                            tint = if (repeatMode != RepeatMode.OFF) GlacialIceGlow else GlacialMuted,
                            modifier = Modifier
                                .size(19.dp)
                                .clickable(onClick = onCycleRepeat),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))
                // Right glowing diamond tip
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .rotate(45f)
                        .background(GlacialIceBright),
                )
            }

            // 6. Ice-Bordered UP NEXT & LYRICS Tactical Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF1B2B44), Color(0xFF162338), Color(0xFF111C2E)),
                        ),
                    )
                    .border(1.dp, GlacialIceBorder, RoundedCornerShape(10.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // UP NEXT numbered list
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .rotate(45f)
                            .background(GlacialIceGlow),
                    )
                    Text(
                        text = "UP NEXT",
                        color = GlacialMuted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                    )
                }

                if (upNextTracks.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        upNextTracks.take(3).forEachIndexed { idx, nextT ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPlayTrack?.invoke(nextT) }
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${idx + 1}.  ${nextT.title}",
                                    color = GlacialText,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "(${formatDuration(nextT.durationMs)})",
                                    color = GlacialMuted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "End of tactical queue",
                        color = GlacialMuted,
                        fontSize = 12.sp,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(GlacialIceBorder),
                )

                // LYRICS preview (tap to open full synced lyrics)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenFullLyrics),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .rotate(45f)
                                .background(GlacialGold),
                        )
                        Text(
                            text = "LYRICS",
                            color = GlacialMuted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp,
                        )
                    }
                    Text(
                        text = activeLyricLine.ifBlank { "Tap to view or search time-synced lyrics..." },
                        color = if (activeLyricLine.isNotBlank()) GlacialText else GlacialMuted,
                        fontSize = 13.5.sp,
                        fontWeight = if (activeLyricLine.isNotBlank()) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun GlacialWaveformScrubber(
    seedKey: String,
    fraction: Float,
    onScrub: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val barCount = 42
    val bars = remember(seedKey) {
        var h = 2166136261u
        for (ch in seedKey) {
            h = (h xor ch.code.toUInt()) * 16777619u
        }
        var s = if (h == 0u) 0x9e3779b9u else h
        List(barCount) { i ->
            s = s xor (s shl 13)
            s = s xor (s shr 17)
            s = s xor (s shl 5)
            val rand = (s % 1000u).toFloat() / 1000f
            val t = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val env = 0.45f + 0.30f * sin(t * PI).toFloat() + 0.16f * cos(t * PI * 6.0).toFloat()
            (env * (0.55f + rand * 0.55f)).coerceIn(0.16f, 1f)
        }
    }

    var dragFrac by remember { mutableStateOf<Float?>(null) }
    val activeFrac = (dragFrac ?: fraction).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .height(42.dp)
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
            val h = size.height
            val cy = h / 2f
            val step = w / barCount
            val barW = (step * 0.52f).coerceIn(2.dp.toPx(), 4.dp.toPx())
            val headX = w * activeFrac

            // Center hairline axis
            drawLine(
                color = GlacialUnplayed,
                start = Offset(0f, cy),
                end = Offset(w, cy),
                strokeWidth = 1.5.dp.toPx(),
            )

            // Waveform bars
            for (i in 0 until barCount) {
                val x = i * step + (step - barW) / 2f
                val barFrac = (i + 0.5f) / barCount
                val isPlayed = barFrac <= activeFrac
                val barH = bars[i] * h * 0.82f
                val color = if (isPlayed) Color(0xFFA5D8FF) else GlacialUnplayed

                if (isPlayed) {
                    drawRoundRect(
                        color = Color(0x3888CCF1),
                        topLeft = Offset(x - 1.dp.toPx(), cy - barH / 2f),
                        size = Size(barW + 2.dp.toPx(), barH),
                        cornerRadius = CornerRadius(barW, barW),
                    )
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, cy - barH / 2f),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                )
            }

            // Glowing diamond playhead thumb
            val d = 6.dp.toPx()
            val diamond = Path().apply {
                moveTo(headX, cy - d)
                lineTo(headX + d, cy)
                lineTo(headX, cy + d)
                lineTo(headX - d, cy)
                close()
            }
            drawCircle(
                color = Color(0x5588CCF1),
                radius = d * 1.7f,
                center = Offset(headX, cy),
            )
            drawPath(path = diamond, color = GlacialIceBright)
            drawPath(path = diamond, color = GlacialText, style = Stroke(width = 1.2.dp.toPx()))
        }
    }
}
