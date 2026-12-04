package com.hamzahxvi.musicplayer.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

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
            .background(if (isCurrent) AppColors.Teal500.copy(alpha = 0.14f) else Color.Transparent)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArtBox(
            contentUri = track.contentUri,
            customCoverPath = track.customCoverPath,
            size = 46.dp,
            cornerRadius = 8.dp,
            maxDecodePx = 160,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) AppColors.Teal400 else AppColors.Slate100,
                fontSize = 14.sp,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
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
                    color = AppColors.Slate400,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (displayCount) {
                    Text(
                        text = if (count == 1) "1 listen" else "$count listens",
                        color = AppColors.Teal400,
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
                    tint = if (canMoveUp) AppColors.Teal400 else AppColors.Slate700,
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
                    tint = if (canMoveDown) AppColors.Teal400 else AppColors.Slate700,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            IconButton(onClick = onToggleFavourite, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = if (isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Toggle Favourite",
                    tint = if (isFavourite) AppColors.Teal400 else AppColors.Slate500,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * Sleek modern straight-line seek bar with thin rounded track and smooth circular thumb
 * (replaces the bulky Material3 vertical-stick Slider thumb).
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

    val thumbRadiusDp by animateDpAsState(
        targetValue = if (isDragging) 8.5.dp else 6.dp,
        animationSpec = tween(150),
        label = "seekThumbRadius",
    )
    val trackHeightDp by animateDpAsState(
        targetValue = if (isDragging) 5.dp else 3.5.dp,
        animationSpec = tween(150),
        label = "seekTrackHeight",
    )
    val inactiveTrackColor = if (isLightSurface) Color(0xFF181C24).copy(alpha = 0.20f) else Color.White.copy(alpha = 0.18f)
    val activeTrackColor = if (isLightSurface) Color(0xFF181C24) else Color(0xFFEDE2CF)
    val thumbColor = if (isLightSurface) Color(0xFF101218) else Color(0xFFF6EFE2)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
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
            val radius = trackH * 0.5f
            val thumbR = thumbRadiusDp.toPx()
            val thumbX = (w * activeFraction).coerceIn(thumbR, (w - thumbR).coerceAtLeast(thumbR))

            // Subtle background track
            drawRoundRect(
                color = inactiveTrackColor,
                topLeft = Offset(0f, cy - radius),
                size = Size(w, trackH),
                cornerRadius = CornerRadius(radius, radius),
            )

            // Active filled track
            val fillW = (w * activeFraction).coerceAtLeast(0f)
            if (fillW > 0f) {
                drawRoundRect(
                    color = activeTrackColor,
                    topLeft = Offset(0f, cy - radius),
                    size = Size(fillW, trackH),
                    cornerRadius = CornerRadius(radius, radius),
                )
            }

            // Soft glow halo around thumb
            drawCircle(
                color = activeTrackColor.copy(alpha = if (isDragging) 0.28f else 0.16f),
                radius = thumbR * 1.9f,
                center = Offset(thumbX, cy),
            )

            // Crisp circular thumb
            drawCircle(
                color = thumbColor,
                radius = thumbR,
                center = Offset(thumbX, cy),
            )
        }
    }
}

@Composable
fun MiniPlayerBar(
    track: Track,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onSeek: (Long) -> Unit = {},
) {
    val totalMs = if (durationMs > 0L) durationMs else track.durationMs
    val progress = if (totalMs > 0L) {
        (positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xCC121316))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                .clickable(onClick = onClick)
                .padding(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AlbumArtBox(
                    contentUri = track.contentUri,
                    customCoverPath = track.customCoverPath,
                    size = 42.dp,
                    cornerRadius = 12.dp,
                    maxDecodePx = 128,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            // Sleek straight-line progress indicator
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = Color(0xFFEDE2CF),
                trackColor = Color.White.copy(alpha = 0.16f),
            )
        }
    }
}
