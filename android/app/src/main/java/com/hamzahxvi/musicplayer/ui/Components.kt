package com.hamzahxvi.musicplayer.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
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

@Composable
fun TrackRow(
    track: Track,
    isCurrent: Boolean,
    isFavourite: Boolean,
    onPlay: () -> Unit,
    onToggleFavourite: () -> Unit,
    onEditTrack: (() -> Unit)? = null,
    reorderMode: Boolean = false,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !reorderMode, onClick = onPlay)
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
            Text(
                text = "${track.artist} · ${formatDuration(track.durationMs)}",
                color = AppColors.Slate400,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
            if (onEditTrack != null) {
                IconButton(onClick = onEditTrack, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit song details",
                        tint = AppColors.Slate500,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
            IconButton(onClick = onToggleFavourite, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = if (isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Toggle Favourite",
                    tint = if (isFavourite) AppColors.Teal400 else AppColors.Slate500,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (onRemoveFromPlaylist != null) {
                IconButton(onClick = onRemoveFromPlaylist, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Remove from playlist",
                        tint = AppColors.Slate500,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

/**
 * Deterministic organic waveform heights seeded from the track identifier.
 */
fun generateWaveformBars(seedKey: String, count: Int): List<Float> {
    var hash = 2166136261L
    for (ch in seedKey) {
        hash = (hash xor ch.code.toLong()) * 16777619L
        hash = hash and 0xFFFFFFFFL
    }
    var state = if (hash == 0L) 0x9E3779B9L else hash
    val result = ArrayList<Float>(count)
    val denom = (count - 1).coerceAtLeast(1).toDouble()
    for (i in 0 until count) {
        state = state xor ((state shl 13) and 0xFFFFFFFFL)
        state = state xor (state ushr 17)
        state = state xor ((state shl 5) and 0xFFFFFFFFL)
        val rand = (state % 1000L).toDouble() / 1000.0
        val t = i.toDouble() / denom
        val envelope = 0.52 +
            0.26 * sin(t * PI) +
            0.16 * sin(t * PI * 5.2 + (hash % 7L)) +
            0.10 * cos(t * PI * 11.4)
        val value = (envelope * (0.58 + rand * 0.56)).toFloat().coerceIn(0.18f, 1.0f)
        result.add(value)
    }
    return result
}

@Composable
fun WaveformSeekBar(
    seedKey: String,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    barCount: Int = 44,
    barHeight: Dp = 34.dp,
    onSeek: (Long) -> Unit,
    onScrubPreview: ((Long?) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val bars = remember(seedKey, barCount) { generateWaveformBars(seedKey, barCount) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }

    val progress = dragFraction ?: if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
            .pointerInput(durationMs, seedKey) {
                if (durationMs <= 0L) return@pointerInput
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeek((frac * durationMs).toLong())
                }
            }
            .pointerInput(durationMs, seedKey) {
                if (durationMs <= 0L) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        dragFraction = frac
                        onScrubPreview?.invoke((frac * durationMs).toLong())
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        dragFraction = frac
                        onScrubPreview?.invoke((frac * durationMs).toLong())
                    },
                    onDragEnd = {
                        val finalFrac = dragFraction
                        dragFraction = null
                        onScrubPreview?.invoke(null)
                        if (finalFrac != null) {
                            onSeek((finalFrac * durationMs).toLong())
                        }
                    },
                    onDragCancel = {
                        dragFraction = null
                        onScrubPreview?.invoke(null)
                    },
                )
            },
    ) {
        val count = bars.size
        if (count == 0) return@Canvas
        val gapPx = 2.6.dp.toPx()
        val barW = ((size.width - gapPx * (count - 1)) / count).coerceAtLeast(2.dp.toPx())
        val activeIdx = (progress * count).toInt().coerceIn(0, count - 1)
        val radius = CornerRadius(barW / 2f, barW / 2f)

        for (i in 0 until count) {
            val amp = bars[i]
            val barFrac = (i + 0.5f) / count.toFloat()
            val isHead = i == activeIdx && durationMs > 0L
            val isPlayed = barFrac <= progress
            val boost = if (isHead && isPlaying) 1.08f else 1f
            val h = (size.height * amp * boost).coerceIn(4.dp.toPx(), size.height)
            val x = i * (barW + gapPx)
            val y = (size.height - h) / 2f

            drawRoundRect(
                color = when {
                    isHead -> Color.White
                    isPlayed -> Color(0xFFEDE2CF)
                    else -> Color.White.copy(alpha = 0.24f)
                },
                topLeft = Offset(x, y),
                size = Size(barW, h),
                cornerRadius = radius,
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
    onSeek: (Long) -> Unit = {},
) {
    val totalMs = if (durationMs > 0L) durationMs else track.durationMs

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xEB0A0C10))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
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
                    cornerRadius = 10.dp,
                    maxDecodePx = 128,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        color = Color.White.copy(alpha = 0.76f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEDE2CF))
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color(0xFF0A0C10),
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            WaveformSeekBar(
                seedKey = "${track.relativeKey}|${track.title}|$totalMs",
                positionMs = positionMs,
                durationMs = totalMs,
                isPlaying = isPlaying,
                barCount = 40,
                barHeight = 16.dp,
                onSeek = onSeek,
            )
        }
    }
}
