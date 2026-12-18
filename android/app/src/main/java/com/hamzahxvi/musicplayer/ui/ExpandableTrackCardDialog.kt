package com.hamzahxvi.musicplayer.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hamzahxvi.musicplayer.data.OnlineLyricsClient
import com.hamzahxvi.musicplayer.model.LyricEntry
import com.hamzahxvi.musicplayer.model.Track

/**
 * Aceternity-style Expandable Track Card for Android All Songs.
 * Smooth spring-expanded modal card with large cover art, Play pill CTA, Edit button,
 * and scrollable lyrics preview; tap outside or press Back to dismiss.
 */
@Composable
fun ExpandableTrackCardDialog(
    track: Track,
    lyrics: List<LyricEntry>,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
) {
    var visible by remember(track.relativeKey) { mutableStateOf(false) }
    LaunchedEffect(track.relativeKey) {
        visible = true
    }

    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.90f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "expandCardScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "expandCardAlpha",
    )

    val isComic = AppColors.IsComicInk
    val isGlacial = AppColors.IsGlacialCadence
    val cardBg = when {
        isComic -> AppColors.Slate900
        isGlacial -> Color(0xFF162338)
        else -> Color(0xFF14161D)
    }
    val cardBorderColor = when {
        isComic -> AppColors.Slate100
        isGlacial -> Color(0x55A5D8FF)
        else -> Color.White.copy(alpha = 0.16f)
    }
    val cardBorderWidth = if (isComic) 2.5.dp else 1.dp
    val titleColor = if (isComic) AppColors.Slate100 else Color.White
    val subtitleColor = if (isComic) AppColors.Slate400 else Color(0xFF9EA8B8)
    val bodyColor = if (isComic) AppColors.Slate200 else Color(0xFFD5DCE8)
    val playBg = if (isComic) AppColors.Slate100 else Color(0xFF22C55E)
    val playFg = if (isComic) AppColors.Slate900 else Color.White

    val previewLyrics = remember(lyrics) {
        val raw = lyrics.firstOrNull()?.content.orEmpty()
        if (raw.isBlank()) "" else OnlineLyricsClient.stripTimestamps(raw).trim()
    }

    val metaLine = remember(track) {
        listOfNotNull(
            track.album.takeIf { it.isNotBlank() && !it.equals("Unknown Album", ignoreCase = true) },
            track.genre.takeIf { it.isNotBlank() },
            formatDuration(track.durationMs),
        ).joinToString(" · ")
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f * alpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .padding(horizontal = 20.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        alpha = alpha,
                    )
                    .then(
                        if (isComic) {
                            Modifier.comicHardShadow(
                                cornerRadius = 24.dp,
                                offsetX = 5.dp,
                                offsetY = 5.dp,
                                shadowColor = AppColors.ComicShadow,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .clip(RoundedCornerShape(24.dp))
                    .background(cardBg)
                    .border(cardBorderWidth, cardBorderColor, RoundedCornerShape(24.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                // Top Cover Art Stage + Floating Close Button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .background(Color(0xFF0A0C10)),
                    contentAlignment = Alignment.Center,
                ) {
                    AlbumArtBox(
                        contentUri = track.contentUri,
                        customCoverPath = track.customCoverPath,
                        size = 260.dp,
                        cornerRadius = 0.dp,
                        maxDecodePx = 768,
                    )

                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.92f))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color(0xFF111111),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Title / Artist + Play & Edit Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = track.title,
                            color = titleColor,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track.artist,
                            color = subtitleColor,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (metaLine.isNotEmpty()) {
                            Text(
                                text = metaLine,
                                color = subtitleColor.copy(alpha = 0.78f),
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isComic) AppColors.ComicTrackBg else Color.White.copy(alpha = 0.10f),
                                ),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit song details",
                                tint = titleColor,
                                modifier = Modifier.size(17.dp),
                            )
                        }

                        Button(
                            onClick = onPlay,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = playBg,
                                contentColor = playFg,
                            ),
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Play",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                // Scrollable Lyrics Preview Area
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 90.dp, max = 190.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, bottom = 18.dp),
                ) {
                    if (previewLyrics.isNotEmpty()) {
                        Text(
                            text = previewLyrics,
                            color = bodyColor,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                        )
                    } else {
                        Text(
                            text = "No lyrics saved for this song yet. Tap the edit icon to add or translate lyrics.",
                            color = subtitleColor,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp,
                        )
                    }
                }
            }
        }
    }
}
