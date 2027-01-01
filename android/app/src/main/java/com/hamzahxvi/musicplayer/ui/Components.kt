package com.hamzahxvi.musicplayer.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.RectF
import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hamzahxvi.musicplayer.data.EmbeddedTagReader
import com.hamzahxvi.musicplayer.model.Track
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val playlistCoverCache = object : LruCache<String, Bitmap>(12 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0) {
        "%d:%02d:%02d".format(hrs, mins, secs)
    } else {
        "%d:%02d".format(mins, secs)
    }
}

@Composable
fun AlbumArtBox(
    contentUri: String?,
    size: Dp,
    cornerRadius: Dp = 8.dp,
    maxDecodePx: Int = 256,
    customCoverPath: String? = null,
    previewUri: Uri? = null,
) {
    val context = LocalContext.current
    val artKey = previewUri?.toString() ?: customCoverPath ?: contentUri
    var bitmap by remember(artKey) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(artKey) {
        if (previewUri != null) {
            bitmap = withContext(Dispatchers.IO) {
                decodeBitmapFromUri(context, previewUri, maxDecodePx)
            }
        } else if (!customCoverPath.isNullOrBlank()) {
            val cached = playlistCoverCache.get(customCoverPath)
            if (cached != null) {
                bitmap = cached
            } else {
                bitmap = withContext(Dispatchers.IO) {
                    try {
                        val f = File(customCoverPath)
                        if (!f.isFile) {
                            null
                        } else {
                            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeFile(customCoverPath, opts)
                            var sample = 1
                            while (opts.outWidth / sample > maxDecodePx * 2 || opts.outHeight / sample > maxDecodePx * 2) {
                                sample *= 2
                            }
                            val decoded = BitmapFactory.decodeFile(
                                customCoverPath,
                                BitmapFactory.Options().apply { inSampleSize = sample },
                            )
                            if (decoded != null) playlistCoverCache.put(customCoverPath, decoded)
                            decoded
                        }
                    } catch (_: Exception) {
                        null
                    }
                }
            }
        } else if (contentUri == null) {
            bitmap = null
        } else {
            bitmap = withContext(Dispatchers.IO) {
                EmbeddedTagReader.loadAlbumArt(context, contentUri, maxDecodePx)
            }
        }
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(AppColors.Slate900)
            .border(1.dp, AppColors.Slate800, RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                tint = AppColors.Slate700,
                modifier = Modifier.size(size * 0.45f),
            )
        }
    }
}

private fun decodeBitmapFromUri(
    context: android.content.Context,
    uri: Uri,
    maxDecodePx: Int,
): Bitmap? {
    return try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { inp ->
            BitmapFactory.decodeStream(inp, null, opts)
        }
        var sample = 1
        while (opts.outWidth / sample > maxDecodePx * 2 || opts.outHeight / sample > maxDecodePx * 2) {
            sample *= 2
        }
        context.contentResolver.openInputStream(uri)?.use { inp ->
            BitmapFactory.decodeStream(
                inp,
                null,
                BitmapFactory.Options().apply { inSampleSize = sample },
            )
        }
    } catch (_: Exception) {
        null
    }
}

@Composable
fun PlaylistCoverBox(
    coverFile: File?,
    size: Dp,
    cornerRadius: Dp = 10.dp,
    previewUri: Uri? = null,
) {
    val context = LocalContext.current
    val path = previewUri?.toString() ?: coverFile?.absolutePath
    var bitmap by remember(path) {
        mutableStateOf<Bitmap?>(if (previewUri == null) coverFile?.absolutePath?.let { playlistCoverCache.get(it) } else null)
    }

    LaunchedEffect(path) {
        if (previewUri != null) {
            bitmap = withContext(Dispatchers.IO) {
                decodeBitmapFromUri(context, previewUri, 320)
            }
        } else if (coverFile == null || path == null || !coverFile.isFile) {
            bitmap = null
        } else {
            playlistCoverCache.get(path)?.let {
                bitmap = it
                return@LaunchedEffect
            }
            bitmap = withContext(Dispatchers.IO) {
                try {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(path, opts)
                    var sample = 1
                    while (opts.outWidth / sample > 512 || opts.outHeight / sample > 512) {
                        sample *= 2
                    }
                    val decoded = BitmapFactory.decodeFile(
                        path,
                        BitmapFactory.Options().apply { inSampleSize = sample },
                    )
                    if (decoded != null) playlistCoverCache.put(path, decoded)
                    decoded
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(AppColors.Slate900)
            .border(1.dp, AppColors.Slate800, RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                contentDescription = null,
                tint = AppColors.Slate700,
                modifier = Modifier.size(size * 0.45f),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(
    track: Track,
    isCurrent: Boolean,
    isFavourite: Boolean,
    onPlay: () -> Unit,
    onToggleFavourite: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    listenCount: Int? = null,
    showListenCount: Boolean = false,
    reorderMode: Boolean = false,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    val count = listenCount ?: 0
    val displayCount = showListenCount

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (isCurrent) Color.White.copy(alpha = 0.08f) else Color.Transparent)
            .combinedClickable(
                enabled = !reorderMode,
                onClick = onPlay,
                onLongClick = if (onLongClick != null) {
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    }
                } else {
                    null
                },
            )
            .height(64.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArtBox(
            contentUri = track.contentUri,
            customCoverPath = track.customCoverPath,
            size = 48.dp,
            cornerRadius = 12.dp,
            maxDecodePx = 160,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) Color.White else AppColors.Slate100,
                fontSize = 14.5.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "${track.artist} · ${formatDuration(track.durationMs)}",
                    color = Color.White.copy(alpha = 0.54f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (displayCount) {
                    Text(
                        text = if (count == 1) "1 listen" else "$count listens",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }

        if (reorderMode) {
            IconButton(
                onClick = { onMoveUp?.invoke() },
                enabled = canMoveUp,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowUpward,
                    contentDescription = "Move Up",
                    tint = if (canMoveUp) Color.White else AppColors.Slate700,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = { onMoveDown?.invoke() },
                enabled = canMoveDown,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowDownward,
                    contentDescription = "Move Down",
                    tint = if (canMoveDown) Color.White else AppColors.Slate700,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            IconButton(onClick = onToggleFavourite, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Toggle Favourite",
                    tint = if (isFavourite) GlassColors.HeartPink else Color.White.copy(alpha = 0.42f),
                    modifier = Modifier.size(19.dp),
                )
            }
            if (onLongClick != null) {
                IconButton(onClick = onLongClick, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.MoreHoriz,
                        contentDescription = "More options",
                        tint = Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/**
 * Clear-glass expanding-lens audio scrubber (`RangeSlider` parity):
 * - Resting: slim white pill resting on the translucent progress track.
 * - Dragging: smoothly swells via `liquidSpring(response = 0.28f)` into a wider clear-glass
 *   refracting pill with top/bottom specular rim, inward sheen, and track brightening underneath.
 */
@Composable
fun ModernSeekBar(
    positionMs: Long,
    durationMs: Long,
    onScrubPreview: (Long?) -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    isLightSurface: Boolean = false,
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }

    val activeFraction = dragFraction
        ?: (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    val thumbWidthDp by animateDpAsState(
        targetValue = if (isDragging) 38.dp else 18.dp,
        animationSpec = liquidSpring(response = 0.28f, bounce = 0.14f),
        label = "seekLensWidth",
    )
    val thumbHeightDp by animateDpAsState(
        targetValue = if (isDragging) 22.dp else 11.dp,
        animationSpec = liquidSpring(response = 0.28f, bounce = 0.14f),
        label = "seekLensHeight",
    )
    val trackHeightDp by animateDpAsState(
        targetValue = if (isDragging) 6.dp else 4.dp,
        animationSpec = liquidSpring(response = 0.28f, bounce = 0f),
        label = "seekTrackHeight",
    )
    val lensGlassAlpha by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = liquidSpring(response = 0.28f, bounce = 0f),
        label = "seekLensGlassAlpha",
    )

    val inactiveTrackColor = Color.White.copy(alpha = if (isDragging) 0.22f else 0.15f)
    val activeTrackColor = Color.White.copy(alpha = if (isDragging) 1.0f else 0.88f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(safeDuration) {
                detectTapGestures { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val frac = (offset.x / w).coerceIn(0f, 1f)
                    val target = (frac * safeDuration).toLong()
                    dragFraction = null
                    isDragging = false
                    onScrubPreview(null)
                    onSeek(target)
                }
            }
            .pointerInput(safeDuration) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val frac = (offset.x / w).coerceIn(0f, 1f)
                        dragFraction = frac
                        onScrubPreview((frac * safeDuration).toLong())
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val frac = (change.position.x / w).coerceIn(0f, 1f)
                        dragFraction = frac
                        onScrubPreview((frac * safeDuration).toLong())
                    },
                    onDragEnd = {
                        val finalFrac = dragFraction
                        isDragging = false
                        dragFraction = null
                        onScrubPreview(null)
                        if (finalFrac != null) {
                            onSeek((finalFrac * safeDuration).toLong())
                        }
                    },
                    onDragCancel = {
                        isDragging = false
                        dragFraction = null
                        onScrubPreview(null)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val cy = size.height * 0.5f
            val trackH = trackHeightDp.toPx()
            val trackR = trackH * 0.5f
            val pillW = thumbWidthDp.toPx()
            val pillH = thumbHeightDp.toPx()
            val pillR = pillH * 0.5f
            val halfW = pillW * 0.5f
            val thumbX = (w * activeFraction).coerceIn(halfW, (w - halfW).coerceAtLeast(halfW))

            // Translucent background track
            drawRoundRect(
                color = inactiveTrackColor,
                topLeft = Offset(0f, cy - trackR),
                size = Size(w, trackH),
                cornerRadius = CornerRadius(trackR, trackR),
            )

            // Active filled track (brightens subtly while dragged)
            val fillW = (w * activeFraction).coerceAtLeast(0f)
            if (fillW > 0f) {
                drawRoundRect(
                    color = activeTrackColor,
                    topLeft = Offset(0f, cy - trackR),
                    size = Size(fillW, trackH),
                    cornerRadius = CornerRadius(trackR, trackR),
                )
            }

            // Soft inward halo while lens is expanded
            if (lensGlassAlpha > 0.02f) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.14f * lensGlassAlpha),
                    topLeft = Offset(thumbX - halfW - 3.dp.toPx(), cy - pillR - 3.dp.toPx()),
                    size = Size(pillW + 6.dp.toPx(), pillH + 6.dp.toPx()),
                    cornerRadius = CornerRadius(pillR + 3.dp.toPx(), pillR + 3.dp.toPx()),
                )
            }

            // Pill thumb: transitions from crisp frosted-white resting pill into clear-glass lens
            val pillTopLeft = Offset(thumbX - halfW, cy - pillR)
            val pillSize = Size(pillW, pillH)
            val restOpacity = 1f - (lensGlassAlpha * 0.78f)
            drawRoundRect(
                color = Color.White.copy(alpha = restOpacity),
                topLeft = pillTopLeft,
                size = pillSize,
                cornerRadius = CornerRadius(pillR, pillR),
            )

            // Inward top-lit sheen & crisp specular rim while expanded
            if (lensGlassAlpha > 0.02f) {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.36f * lensGlassAlpha),
                        0.45f to Color.White.copy(alpha = 0.05f * lensGlassAlpha),
                        1f to Color.Black.copy(alpha = 0.16f * lensGlassAlpha),
                        startY = pillTopLeft.y,
                        endY = pillTopLeft.y + pillH,
                    ),
                    topLeft = pillTopLeft,
                    size = pillSize,
                    cornerRadius = CornerRadius(pillR, pillR),
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.72f * lensGlassAlpha),
                        0.4f to Color.White.copy(alpha = 0.12f * lensGlassAlpha),
                        1f to Color.White.copy(alpha = 0.35f * lensGlassAlpha),
                        startY = pillTopLeft.y,
                        endY = pillTopLeft.y + pillH,
                    ),
                    topLeft = pillTopLeft,
                    size = pillSize,
                    cornerRadius = CornerRadius(pillR, pillR),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.25.dp.toPx()),
                )
            }
        }
    }
}

@Composable
fun MiniPlayerBar(
    track: Track,
    isPlaying: Boolean,
    @Suppress("UNUSED_PARAMETER") isFavourite: Boolean = false,
    positionMs: Long,
    durationMs: Long,
    onClick: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onToggleFavourite: (() -> Unit)? = null,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") onSeek: (Long) -> Unit = {},
    hazeState: HazeState? = null,
    horizontalPadding: Dp = 16.dp,
    modifier: Modifier = Modifier,
) {
    val totalMs = if (durationMs > 0L) durationMs else track.durationMs
    val progress = if (totalMs > 0L) {
        (positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 46.dp.toPx() }
    val maxDragPx = with(density) { 72.dp.toPx() }
    var rawDragPx by remember { mutableFloatStateOf(0f) }
    var swipeDir by remember { mutableIntStateOf(1) }
    val animatedDragPx by animateFloatAsState(
        targetValue = rawDragPx,
        animationSpec = liquidSpring(response = 0.28f),
        label = "miniPlayerSwipeOffset",
    )
    val currentOnNext by rememberUpdatedState(onNext)
    val currentOnPrev by rememberUpdatedState(onPrevious)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .pressScale(0.985f)
                .frostedGlass(
                    cornerRadius = 22.dp,
                    fillColor = GlassColors.SurfaceFill,
                    hazeState = hazeState,
                    hazeStyle = GlassColors.DockHazeStyle,
                    elevated = true,
                )
                .clickable(onClick = onClick),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 9.dp, end = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Swipeable artwork + title/artist area with smooth slide + fade on track change
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clipToBounds()
                        .pointerInput(swipeThresholdPx) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    when {
                                        rawDragPx < -swipeThresholdPx -> {
                                            swipeDir = 1
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            currentOnNext()
                                        }
                                        rawDragPx > swipeThresholdPx && currentOnPrev != null -> {
                                            swipeDir = -1
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            currentOnPrev?.invoke()
                                        }
                                    }
                                    rawDragPx = 0f
                                },
                                onDragCancel = { rawDragPx = 0f },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    rawDragPx = (rawDragPx + dragAmount * 0.65f)
                                        .coerceIn(-maxDragPx, maxDragPx)
                                },
                            )
                        },
                ) {
                    AnimatedContent(
                        targetState = track,
                        contentKey = { it.relativeKey },
                        transitionSpec = {
                            val dir = swipeDir
                            (slideInHorizontally(
                                animationSpec = liquidSpring(response = 0.34f),
                                initialOffsetX = { fullWidth -> (fullWidth * 0.38f * dir).toInt() },
                            ) + fadeIn(tween(180))) togetherWith
                                (slideOutHorizontally(
                                    animationSpec = liquidSpring(response = 0.34f),
                                    targetOffsetX = { fullWidth -> (-fullWidth * 0.38f * dir).toInt() },
                                ) + fadeOut(tween(140)))
                        },
                        label = "miniPlayerTrackSlide",
                    ) { shownTrack ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer { translationX = animatedDragPx * 0.55f },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AlbumArtBox(
                                contentUri = shownTrack.contentUri,
                                customCoverPath = shownTrack.customCoverPath,
                                size = 42.dp,
                                cornerRadius = 11.dp,
                                maxDecodePx = 128,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = shownTrack.title,
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = shownTrack.artist,
                                    color = Color.White.copy(alpha = 0.58f),
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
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
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(
                    onClick = {
                        swipeDir = 1
                        onNext()
                    },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            // Razor-thin 2.dp progress hairline inset cleanly along the bottom edge
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp)
                    .height(2.dp)
                    .clip(CircleShape),
                color = Color.White.copy(alpha = 0.90f),
                trackColor = Color.White.copy(alpha = 0.14f),
            )
        }
    }
}

@Composable
fun ImageCropDialog(
    sourceUri: Uri,
    title: String = "Crop Cover Image",
    onConfirm: (Uri) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val viewportDp = 260.dp
    val viewportPx = with(density) { viewportDp.toPx() }

    var bitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var loadError by remember(sourceUri) { mutableStateOf<String?>(null) }
    var zoom by remember(sourceUri) { mutableFloatStateOf(1f) }
    var panX by remember(sourceUri) { mutableFloatStateOf(0f) }
    var panY by remember(sourceUri) { mutableFloatStateOf(0f) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(sourceUri) {
        bitmap = null
        loadError = null
        zoom = 1f
        panX = 0f
        panY = 0f
        val decoded = withContext(Dispatchers.IO) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(sourceUri)?.use { inp ->
                    BitmapFactory.decodeStream(inp, null, bounds)
                }
                val maxSide = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                var sample = 1
                while (maxSide / sample > 1600) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(sourceUri)?.use { inp ->
                    BitmapFactory.decodeStream(inp, null, opts)
                }
            } catch (_: Exception) {
                null
            }
        }
        if (decoded != null) {
            bitmap = decoded
        } else {
            loadError = "Unable to load selected image."
        }
    }

    fun clampOffsets(bmp: Bitmap, z: Float, ox: Float, oy: Float): Pair<Float, Float> {
        val baseScale = max(viewportPx / bmp.width.toFloat(), viewportPx / bmp.height.toFloat())
        val drawW = bmp.width * baseScale * z
        val drawH = bmp.height * baseScale * z
        val maxX = ((drawW - viewportPx) / 2f).coerceAtLeast(0f)
        val maxY = ((drawH - viewportPx) / 2f).coerceAtLeast(0f)
        return ox.coerceIn(-maxX, maxX) to oy.coerceIn(-maxY, maxY)
    }

    Dialog(
        onDismissRequest = { if (!saving) onCancel() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .frostedGlass(
                    cornerRadius = 28.dp,
                    fillColor = GlassColors.ModalFill,
                    elevated = true,
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Crop,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontFamily = EditorialSerif,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .pressScale()
                        .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
                        .clickable { if (!saving) onCancel() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White.copy(alpha = 0.82f), modifier = Modifier.size(16.dp))
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(viewportDp)
                        .clip(RoundedCornerShape(16.dp))
                        .clipToBounds()
                        .background(Color(0xFF0A0C10))
                        .border(1.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                        .pointerInput(bitmap) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                val bmp = bitmap
                                if (bmp != null) {
                                    val nextZoom = (zoom * gestureZoom).coerceIn(1f, 3.5f)
                                    val (cx, cy) = clampOffsets(bmp, nextZoom, panX + pan.x, panY + pan.y)
                                    zoom = nextZoom
                                    panX = cx
                                    panY = cy
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = bitmap
                    when {
                        bmp != null -> {
                            val imgBmp = remember(bmp) { bmp.asImageBitmap() }
                            val baseScale = max(viewportPx / bmp.width.toFloat(), viewportPx / bmp.height.toFloat())
                            val drawWDp = with(density) { (bmp.width * baseScale).toDp() }
                            val drawHDp = with(density) { (bmp.height * baseScale).toDp() }

                            Image(
                                bitmap = imgBmp,
                                contentDescription = "Crop preview",
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier
                                    .size(width = drawWDp, height = drawHDp)
                                    .graphicsLayer(
                                        scaleX = zoom,
                                        scaleY = zoom,
                                        translationX = panX,
                                        translationY = panY,
                                    ),
                            )

                            // 3x3 rule-of-thirds crop guide overlay
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val lineColor = Color.White.copy(alpha = 0.26f)
                                val thirdW = size.width / 3f
                                val thirdH = size.height / 3f
                                drawLine(lineColor, Offset(thirdW, 0f), Offset(thirdW, size.height), strokeWidth = 1f)
                                drawLine(lineColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), strokeWidth = 1f)
                                drawLine(lineColor, Offset(0f, thirdH), Offset(size.width, thirdH), strokeWidth = 1f)
                                drawLine(lineColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), strokeWidth = 1f)
                            }
                        }
                        loadError != null -> {
                            Text(loadError ?: "Error", color = AppColors.Rose400, fontSize = 12.sp)
                        }
                        else -> {
                            CircularProgressIndicator(
                                color = AppColors.Teal400,
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp,
                            )
                        }
                    }
                }

                Text(
                    text = "Drag or pinch to position your square cover",
                    color = AppColors.Slate400,
                    fontSize = 11.5.sp,
                )

                // Zoom Slider + Reset
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "${"%.1f".format(zoom)}x",
                        color = AppColors.Slate300,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(34.dp),
                    )
                    Slider(
                        value = zoom,
                        onValueChange = { next ->
                            val bmp = bitmap
                            if (bmp != null) {
                                val clamped = next.coerceIn(1f, 3.5f)
                                val (cx, cy) = clampOffsets(bmp, clamped, panX, panY)
                                zoom = clamped
                                panX = cx
                                panY = cy
                            }
                        },
                        valueRange = 1f..3.5f,
                        colors = SliderDefaults.colors(
                            thumbColor = AppColors.Teal400,
                            activeTrackColor = AppColors.Teal500,
                            inactiveTrackColor = AppColors.Slate800,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            zoom = 1f
                            panX = 0f
                            panY = 0f
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset crop",
                            tint = AppColors.Slate300,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassSecondaryPill(
                        text = "Original",
                        enabled = !saving,
                        onClick = { onConfirm(sourceUri) },
                        modifier = Modifier.weight(1f),
                    )
                    GlassPrimaryPill(
                        text = if (saving) "Applying…" else "Apply Crop",
                        enabled = bitmap != null && !saving,
                        onClick = {
                            val bmp = bitmap
                            if (bmp != null) {
                                saving = true
                                scope.launch {
                                    val croppedUri = withContext(Dispatchers.IO) {
                                        try {
                                            val outSize = 640
                                            val outBmp = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
                                            val canvas = AndroidCanvas(outBmp)
                                            val baseScale = max(viewportPx / bmp.width.toFloat(), viewportPx / bmp.height.toFloat())
                                            val drawW = bmp.width * baseScale * zoom
                                            val drawH = bmp.height * baseScale * zoom
                                            val imgLeft = (viewportPx - drawW) / 2f + panX
                                            val imgTop = (viewportPx - drawH) / 2f + panY
                                            val k = outSize.toFloat() / viewportPx
                                            val dst = RectF(
                                                imgLeft * k,
                                                imgTop * k,
                                                (imgLeft + drawW) * k,
                                                (imgTop + drawH) * k,
                                            )
                                            val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
                                            canvas.drawBitmap(bmp, null, dst, paint)

                                            val outFile = File(context.cacheDir, "cropped_cover_${System.currentTimeMillis()}.jpg")
                                            FileOutputStream(outFile).use { fos ->
                                                outBmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
                                            }
                                            outBmp.recycle()
                                            Uri.fromFile(outFile)
                                        } catch (_: Exception) {
                                            sourceUri
                                        }
                                    }
                                    saving = false
                                    onConfirm(croppedUri)
                                }
                            }
                        },
                        modifier = Modifier.weight(1.3f),
                    )
                }
            }
        }
    }
}

@Composable
fun GlassModalDialog(
    onDismissRequest: () -> Unit,
    title: String,
    subtitle: String? = null,
    showCloseButton: Boolean = true,
    actions: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .frostedGlass(
                    cornerRadius = 28.dp,
                    fillColor = GlassColors.ModalFill,
                    elevated = true,
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontFamily = EditorialSerif,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            color = Color.White.copy(alpha = 0.54f),
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (showCloseButton) {
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .pressScale()
                            .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
                            .clickable(onClick = onDismissRequest),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color.White.copy(alpha = 0.82f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )

            if (actions != null) {
                actions()
            }
        }
    }
}

@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String? = null,
    placeholder: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 6,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = label?.let {
            { Text(it, color = Color.White.copy(alpha = 0.58f), fontSize = 12.sp) }
        },
        placeholder = placeholder?.let {
            { Text(it, color = Color.White.copy(alpha = 0.38f), fontSize = 13.sp) }
        },
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Color.White.copy(alpha = 0.36f),
            unfocusedBorderColor = GlassColors.SubtleBorder,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedContainerColor = GlassColors.FieldFill,
            unfocusedContainerColor = GlassColors.FieldFill,
            cursorColor = Color.White,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun GlassPrimaryPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val bg = when {
        !enabled -> Color.White.copy(alpha = 0.14f)
        destructive -> GlassColors.HeartPink
        else -> Color.White
    }
    val fg = when {
        !enabled -> Color.White.copy(alpha = 0.42f)
        destructive -> Color.White
        else -> Color(0xFF0A0B0E)
    }
    Box(
        modifier = modifier
            .height(42.dp)
            .pressScale()
            .clip(CircleShape)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun GlassSecondaryPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .height(42.dp)
            .pressScale()
            .frostedPill(active = false)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White.copy(alpha = if (enabled) 0.88f else 0.38f),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

