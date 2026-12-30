package com.hamzahxvi.musicplayer.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.hamzahxvi.musicplayer.BuildConfig
import com.hamzahxvi.musicplayer.R
import com.hamzahxvi.musicplayer.model.AppUpdateInfo
import com.hamzahxvi.musicplayer.model.ListeningEntry
import com.hamzahxvi.musicplayer.model.Track
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

enum class AnalyticsPeriod { WEEK, MONTH }

data class ChartBucket(val label: String, val minutes: Int)

data class RankedTrack(
    val track: Track,
    val minutes: Int,
    val seconds: Long,
    val plays: Int = 0,
)

fun formatListeningTime(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(0)
    if (safe < 60) return "$safe min"
    val hrs = safe / 60
    val mins = safe % 60
    return if (mins > 0) "$hrs hr $mins min" else "$hrs hr"
}

fun formatListensCount(plays: Int): String {
    val count = plays.coerceAtLeast(1)
    return if (count == 1) "1 listen" else "$count listens"
}

data class RankedArtist(
    val artist: String,
    val minutes: Int,
    val seconds: Long,
    val sampleTrack: Track?,
)

data class AnalyticsSummary(
    val totalMinutes: Int,
    val percentDelta: Int,
    val buckets: List<ChartBucket>,
    val peakIndex: Int,
    val topTracks: List<RankedTrack>,
    val topArtists: List<RankedArtist> = emptyList(),
    val topGenre: String = "Eclectic",
)

// Ordered left-to-right across the sparkline nodes (Maroon -> Navy -> Dark Green -> Khaki -> Beige -> Light Grey -> White)
private val SPARKLINE_DOT_COLORS = listOf(
    Color(0xFF6B2737),
    Color(0xFF263B59),
    Color(0xFF2F5947),
    Color(0xFF9E9173),
    Color(0xFFD6C7AE),
    Color(0xFFC4C4BE),
    Color(0xFFF5F5F2),
)

fun computeListeningSummary(
    log: List<ListeningEntry>,
    tracks: List<Track>,
    period: AnalyticsPeriod,
): AnalyticsSummary {
    val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val trackMap = tracks.associateBy { it.relativeKey }
    val buckets = mutableListOf<ChartBucket>()
    var currentTotalSec = 0L
    var prevTotalSec = 0L
    val trackSecs = mutableMapOf<String, Long>()
    val trackPlays = mutableMapOf<String, Int>()

    if (period == AnalyticsPeriod.WEEK) {
        val dayLetters = listOf("S", "M", "T", "W", "T", "F", "S")
        val cal = Calendar.getInstance()
        val dow = cal.get(Calendar.DAY_OF_WEEK) // 1=Sun, 2=Mon...
        val mondayOffset = if (dow == Calendar.SUNDAY) -6 else Calendar.MONDAY - dow
        cal.add(Calendar.DAY_OF_YEAR, mondayOffset)

        val currentKeys = mutableListOf<String>()
        val dayTotals = mutableMapOf<String, Long>()
        for (i in 0 until 7) {
            val d = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, i) }
            val k = dayFmt.format(d.time)
            currentKeys.add(k)
            dayTotals[k] = 0L
            buckets.add(ChartBucket(dayLetters[d.get(Calendar.DAY_OF_WEEK) - 1], 0))
        }

        val prevStart = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -7) }
        val prevEnd = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val prevStartKey = dayFmt.format(prevStart.time)
        val prevEndKey = dayFmt.format(prevEnd.time)
        val currentKeySet = currentKeys.toSet()

        for (entry in log) {
            when {
                entry.dayKey in currentKeySet -> {
                    currentTotalSec += entry.seconds
                    dayTotals[entry.dayKey] = (dayTotals[entry.dayKey] ?: 0L) + entry.seconds
                    trackSecs[entry.trackKey] = (trackSecs[entry.trackKey] ?: 0L) + entry.seconds
                    trackPlays[entry.trackKey] = (trackPlays[entry.trackKey] ?: 0) + maxOf(entry.plays, 1)
                }
                entry.dayKey in prevStartKey..prevEndKey -> {
                    prevTotalSec += entry.seconds
                }
            }
        }
        for (i in 0 until 7) {
            val sec = dayTotals[currentKeys[i]] ?: 0L
            buckets[i] = buckets[i].copy(minutes = (sec / 60.0).roundToInt())
        }
    } else {
        val now = Calendar.getInstance()
        val bucketStarts = mutableListOf<String>()
        for (i in 6 downTo 0) {
            val start = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -i * 4 - 3) }
            val end = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -i * 4) }
            bucketStarts.add(dayFmt.format(start.time))
            val lbl = "${end.get(Calendar.DAY_OF_MONTH)}/${end.get(Calendar.MONTH) + 1}"
            buckets.add(ChartBucket(lbl, 0))
        }
        val curStartKey = dayFmt.format((now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -27) }.time)
        val prevStartKey = dayFmt.format((now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -55) }.time)
        val prevEndKey = dayFmt.format((now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -28) }.time)
        val bucketSecs = LongArray(7)

        for (entry in log) {
            when {
                entry.dayKey >= curStartKey -> {
                    currentTotalSec += entry.seconds
                    var bIdx = 6
                    for (i in 0 until 7) {
                        if (entry.dayKey >= bucketStarts[i]) bIdx = i
                    }
                    bucketSecs[bIdx] += entry.seconds
                    trackSecs[entry.trackKey] = (trackSecs[entry.trackKey] ?: 0L) + entry.seconds
                    trackPlays[entry.trackKey] = (trackPlays[entry.trackKey] ?: 0) + maxOf(entry.plays, 1)
                }
                entry.dayKey in prevStartKey..prevEndKey -> {
                    prevTotalSec += entry.seconds
                }
            }
        }
        for (i in 0 until 7) {
            buckets[i] = buckets[i].copy(minutes = (bucketSecs[i] / 60.0).roundToInt())
        }
    }

    var peakIdx = 0
    for (i in 1 until buckets.size) {
        if (buckets[i].minutes > buckets[peakIdx].minutes) peakIdx = i
    }

    val totalMin = (currentTotalSec / 60.0).roundToInt()
    val prevMin = (prevTotalSec / 60.0).roundToInt()
    val delta = when {
        prevMin > 0 -> (((totalMin - prevMin).toDouble() / prevMin) * 100.0).roundToInt()
        totalMin > 0 -> 100
        else -> 0
    }

    val topTracks = trackSecs.entries
        .sortedByDescending { it.value }
        .mapNotNull { (key, sec) ->
            val t = trackMap[key] ?: return@mapNotNull null
            val durSec = (t.durationMs / 1000.0).coerceAtLeast(15.0)
            val estPlays = maxOf(1, (sec / durSec).roundToInt())
            val recordedPlays = trackPlays[key] ?: 0
            RankedTrack(
                track = t,
                minutes = maxOf(1, (sec / 60.0).roundToInt()),
                seconds = sec,
                plays = maxOf(recordedPlays, estPlays),
            )
        }
        .take(10)

    // Aggregate Top Artists & Top Genre from listened tracks (with library fallback)
    val artistTotals = mutableMapOf<String, Long>()
    val artistBestTrack = mutableMapOf<String, Pair<Long, Track>>()
    val genreTotals = mutableMapOf<String, Long>()

    for ((key, sec) in trackSecs) {
        val t = trackMap[key] ?: continue
        val artistName = t.artist.trim().ifEmpty { "Unknown Artist" }
        artistTotals[artistName] = (artistTotals[artistName] ?: 0L) + sec
        val prevBest = artistBestTrack[artistName]
        if (prevBest == null || sec > prevBest.first) {
            artistBestTrack[artistName] = sec to t
        }
        val g = t.genre.trim()
        if (g.isNotEmpty()) {
            genreTotals[g] = (genreTotals[g] ?: 0L) + sec
        }
    }

    val topArtists = if (artistTotals.isNotEmpty()) {
        artistTotals.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { (name, sec) ->
                RankedArtist(
                    artist = name,
                    minutes = maxOf(1, (sec / 60.0).roundToInt()),
                    seconds = sec,
                    sampleTrack = artistBestTrack[name]?.second,
                )
            }
    } else {
        tracks
            .filter { it.artist.isNotBlank() && it.artist != "Unknown Artist" }
            .groupBy { it.artist.trim() }
            .entries
            .sortedByDescending { it.value.size }
            .take(5)
            .map { (name, list) ->
                RankedArtist(
                    artist = name,
                    minutes = 0,
                    seconds = 0L,
                    sampleTrack = list.firstOrNull(),
                )
            }
    }

    val topGenre = when {
        genreTotals.isNotEmpty() -> genreTotals.entries.maxByOrNull { it.value }?.key ?: "Eclectic"
        else -> tracks
            .map { it.genre.trim() }
            .filter { it.isNotEmpty() }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key ?: "Eclectic"
    }

    return AnalyticsSummary(
        totalMinutes = totalMin,
        percentDelta = delta,
        buckets = buckets,
        peakIndex = peakIdx,
        topTracks = topTracks,
        topArtists = topArtists,
        topGenre = topGenre,
    )
}

@Composable
fun HomeOverviewPane(
    tracks: List<Track>,
    listeningLog: List<ListeningEntry>,
    currentTrackKey: String?,
    availableUpdate: AppUpdateInfo?,
    updateDownloadProgress: Float?,
    onInstallUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var period by remember { mutableStateOf(AnalyticsPeriod.WEEK) }
    var sharingBusy by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var selectedRecapCard by remember { mutableStateOf(RecapCardKind.SUMMARY) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewRendering by remember { mutableStateOf(false) }

    val summary = remember(listeningLog, tracks, period) {
        computeListeningSummary(listeningLog, tracks, period)
    }

    val displayTracks = remember(summary.topTracks, tracks) {
        if (summary.topTracks.isNotEmpty()) {
            summary.topTracks
        } else {
            tracks.take(5).map { RankedTrack(it, 0, 0L) }
        }
    }

    val primaryTrack = displayTracks.firstOrNull()
    val secondaryTracks = displayTracks.drop(1).take(3)
    val extraTracks = displayTracks.drop(4)

    // Render live preview whenever Share dialog is open or user taps another card style
    LaunchedEffect(showShareSheet, selectedRecapCard, period, summary, displayTracks) {
        if (!showShareSheet) return@LaunchedEffect
        previewRendering = true
        try {
            val bmp = RecapShareHelper.renderRecapBitmap(
                context = context,
                kind = selectedRecapCard,
                summary = summary,
                displayTracks = displayTracks,
                period = period,
            )
            previewBitmap = bmp
        } catch (_: Exception) {
        } finally {
            previewRendering = false
        }
    }

    fun triggerShare(preferWhatsApp: Boolean) {
        if (sharingBusy) return
        sharingBusy = true
        scope.launch {
            try {
                val bmp = previewBitmap ?: RecapShareHelper.renderRecapBitmap(
                    context = context,
                    kind = selectedRecapCard,
                    summary = summary,
                    displayTracks = displayTracks,
                    period = period,
                )
                val file = RecapShareHelper.saveBitmapForShare(context, bmp, selectedRecapCard)
                RecapShareHelper.launchShareIntent(context, file, preferWhatsApp)
            } catch (e: Exception) {
                Toast.makeText(context, "Share failed: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                sharingBusy = false
                showShareSheet = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // In-App Update Notification Banner
        if (availableUpdate != null) {
            UpdateNotificationBanner(
                update = availableUpdate,
                progress = updateDownloadProgress,
                onUpdateClick = onInstallUpdate,
                onDismiss = onDismissUpdate,
            )
        }

        // Recap Header Bar (Weekly/Monthly Listening Recap + Share to WhatsApp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = if (period == AnalyticsPeriod.WEEK) "WEEKLY RECAP" else "MONTHLY RECAP",
                    color = AppColors.Teal400,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                )
                Text(
                    text = "Listening Recap",
                    color = AppColors.Slate100,
                    fontSize = 20.sp,
                    fontFamily = EditorialSerif,
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(AppColors.AnalyticsSurface)
                    .border(1.dp, AppColors.Teal400.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                    .clickable(enabled = !sharingBusy) { showShareSheet = true }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = "Share Recap",
                    tint = AppColors.Teal400,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = if (sharingBusy) "Preparing…" else "Share Recap",
                    color = AppColors.Slate100,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Deep Obsidian Elevated Minutes Listened Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(AppColors.AnalyticsSurface)
                .border(1.dp, AppColors.AnalyticsBorder, RoundedCornerShape(18.dp)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column {
                        Text(
                            text = "Time Listened",
                            color = AppColors.Slate400,
                            fontSize = 14.sp,
                            fontFamily = EditorialSerif,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = formatListeningTime(summary.totalMinutes),
                            color = AppColors.Slate100,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (period == AnalyticsPeriod.WEEK) {
                                "Based on weekly trends"
                            } else {
                                "Based on 28-day monthly trends"
                            },
                            color = AppColors.Slate500,
                            fontSize = 11.sp,
                        )
                    }

                    // Week | Month Champagne Beige Pill Switcher
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(AppColors.Slate950)
                            .border(1.dp, AppColors.Slate800, RoundedCornerShape(999.dp))
                            .padding(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PeriodPill(
                            label = "Week",
                            selected = period == AnalyticsPeriod.WEEK,
                            onClick = { period = AnalyticsPeriod.WEEK },
                        )
                        PeriodPill(
                            label = "Month",
                            selected = period == AnalyticsPeriod.MONTH,
                            onClick = { period = AnalyticsPeriod.MONTH },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                SmoothTrendSparkline(
                    buckets = summary.buckets,
                    peakIndex = summary.peakIndex,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(128.dp),
                )
            }

            // Flush Bottom 7-Segment Old Money Mix Bar (Ordered by Luminance)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
            ) {
                for ((_, color) in PITCH_NOIR_SPECTRUM_COLORS) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .background(color),
                    )
                }
            }
        }

        // Most Listened Tracks Section — #1 Primary Bigger Display + #2–#4 Three Secondary Smaller Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = "Most Listened Tracks",
                color = AppColors.Slate100,
                fontSize = 20.sp,
                fontFamily = EditorialSerif,
            )
            Text(
                text = if (summary.topTracks.isNotEmpty()) {
                    if (period == AnalyticsPeriod.WEEK) "This week" else "This month"
                } else {
                    "Play songs to track"
                },
                color = AppColors.Slate500,
                fontSize = 11.sp,
            )
        }

        if (primaryTrack == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(AppColors.AnalyticsSurface)
                    .border(1.dp, AppColors.AnalyticsBorder, RoundedCornerShape(14.dp))
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Add or download songs to build your listening recap.",
                    color = AppColors.Slate400,
                    fontSize = 12.sp,
                )
            }
        } else {
            // #1 PRIMARY HERO DISPLAY (Bigger)
            val primaryPlaying = primaryTrack.track.relativeKey == currentTrackKey
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AppColors.AnalyticsSurface)
                    .border(
                        1.dp,
                        if (primaryPlaying) AppColors.Teal400 else AppColors.Teal400.copy(alpha = 0.4f),
                        RoundedCornerShape(18.dp),
                    )
                    .clickable { onPlayTrack(primaryTrack.track, displayTracks.map { it.track }) }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                AlbumArtBox(
                    contentUri = primaryTrack.track.contentUri,
                    customCoverPath = primaryTrack.track.customCoverPath,
                    size = 86.dp,
                    cornerRadius = 12.dp,
                    maxDecodePx = 256,
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "#01 · TOP TRACK",
                        color = AppColors.Teal400,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                    )
                    Text(
                        text = primaryTrack.track.title,
                        color = if (primaryPlaying) AppColors.Teal400 else AppColors.Slate100,
                        fontSize = 18.sp,
                        fontFamily = EditorialSerif,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = primaryTrack.track.artist,
                        color = AppColors.Slate400,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (primaryTrack.plays > 0) {
                        Text(
                            text = formatListensCount(primaryTrack.plays),
                            color = AppColors.Slate300,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(AppColors.Teal500),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play #1 Track",
                        tint = if (AppColors.IsLight) Color(0xFFFAF9F6) else AppColors.Slate950,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // #2, #3, #4 THREE SECONDARY SMALLER CARDS
            if (secondaryTracks.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    secondaryTracks.forEachIndexed { idx, item ->
                        val isPlaying = item.track.relativeKey == currentTrackKey
                        val rankNum = idx + 2
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(AppColors.AnalyticsSurface)
                                .border(
                                    1.dp,
                                    if (isPlaying) AppColors.Teal400 else AppColors.AnalyticsBorder,
                                    RoundedCornerShape(14.dp),
                                )
                                .clickable { onPlayTrack(item.track, displayTracks.map { it.track }) }
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                AlbumArtBox(
                                    contentUri = item.track.contentUri,
                                    customCoverPath = item.track.customCoverPath,
                                    size = 92.dp,
                                    cornerRadius = 9.dp,
                                    maxDecodePx = 192,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "#0$rankNum",
                                    color = AppColors.Teal400,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (item.plays > 0) {
                                    Text(
                                        text = formatListensCount(item.plays),
                                        color = AppColors.Slate400,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Text(
                                text = item.track.title,
                                color = if (isPlaying) AppColors.Teal400 else AppColors.Slate100,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.track.artist,
                                color = AppColors.Slate400,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    // Keep 3-column proportions balanced if fewer than 3 secondary tracks exist
                    repeat((3 - secondaryTracks.size).coerceAtLeast(0)) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            // Remaining Top Tracks (#5+) compact list
            if (extraTracks.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(AppColors.AnalyticsSurface)
                        .border(1.dp, AppColors.AnalyticsBorder, RoundedCornerShape(14.dp)),
                ) {
                    extraTracks.forEachIndexed { idx, item ->
                        val rank = idx + 5
                        val isCurrent = item.track.relativeKey == currentTrackKey
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlayTrack(item.track, displayTracks.map { it.track }) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "%02d".format(rank),
                                color = AppColors.Slate500,
                                fontSize = 12.sp,
                                modifier = Modifier.width(26.dp),
                            )
                            AlbumArtBox(
                                contentUri = item.track.contentUri,
                                customCoverPath = item.track.customCoverPath,
                                size = 36.dp,
                                cornerRadius = 6.dp,
                                maxDecodePx = 96,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.track.title,
                                    color = if (isCurrent) AppColors.Teal400 else AppColors.Slate100,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.track.artist,
                                    color = AppColors.Slate400,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (item.plays > 0) {
                                Text(
                                    text = formatListensCount(item.plays),
                                    color = AppColors.Slate400,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                        if (idx < extraTracks.lastIndex) {
                            HorizontalDivider(color = AppColors.Slate800.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }

        // Small App Logo Watermark Footer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(id = R.drawable.app_logo_mark),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(18.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .border(0.5.dp, AppColors.Slate700, RoundedCornerShape(4.dp)),
            )
        }
    }

    // Share Recap Visual Preview Picker & WhatsApp Dialog
    if (showShareSheet) {
        AlertDialog(
            onDismissRequest = { if (!sharingBusy) showShareSheet = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            containerColor = AppColors.Slate900,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Share Listening Recap",
                        color = AppColors.Slate100,
                        fontSize = 17.sp,
                        fontFamily = EditorialSerif,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(
                        onClick = { if (!sharingBusy) showShareSheet = false },
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = AppColors.Slate400)
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // 3 Selectable Recap Card Pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        RecapCardKind.entries.forEach { kind ->
                            val selected = selectedRecapCard == kind
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) AppColors.Teal500 else AppColors.Slate950)
                                    .border(
                                        1.dp,
                                        if (selected) AppColors.Teal400 else AppColors.Slate800,
                                        RoundedCornerShape(8.dp),
                                    )
                                    .clickable { selectedRecapCard = kind }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = kind.label,
                                    color = if (selected) AppColors.Slate950 else AppColors.Slate300,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Visual Image Preview before sharing
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp, max = 380.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AppColors.Slate950)
                            .border(1.dp, AppColors.Slate800, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = previewBitmap
                        if (previewRendering && bmp == null) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp,
                                color = AppColors.Teal400,
                            )
                        } else if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = selectedRecapCard.label,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 370.dp)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                            )
                            if (previewRendering) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp,
                                    color = AppColors.Teal400,
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { triggerShare(preferWhatsApp = true) },
                        enabled = !sharingBusy && !previewRendering,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF25D366),
                            contentColor = Color(0xFF0A140D),
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (sharingBusy) "Sharing…" else "Share to WhatsApp",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                    }
                    OutlinedButton(
                        onClick = { triggerShare(preferWhatsApp = false) },
                        enabled = !sharingBusy && !previewRendering,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Share to Other Apps",
                            color = AppColors.Teal300,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
            confirmButton = {},
        )
    }
}

@Composable
private fun PeriodPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) Color(0xFFD6C7AE) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF111110) else AppColors.Slate400,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SmoothTrendSparkline(
    buckets: List<ChartBucket>,
    peakIndex: Int,
    modifier: Modifier = Modifier,
) {
    val peakBucket = buckets.getOrNull(peakIndex)
    val maxVal = remember(buckets) {
        maxOf(10, buckets.maxOfOrNull { it.minutes } ?: 10)
    }
    val ringBg = AppColors.AnalyticsSurface

    Column(modifier = modifier) {
        Box(modifier = Modifier.fillMaxWidth().height(18.dp)) {
            if (peakBucket != null && peakBucket.minutes > 0) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    buckets.forEachIndexed { idx, b ->
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (idx == peakIndex) {
                                Text(
                                    text = "${b.minutes}m",
                                    color = Color(0xFFD6C7AE),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (buckets.isEmpty()) return@Canvas
            val padX = 18.dp.toPx()
            val padTop = 8.dp.toPx()
            val padBottom = 10.dp.toPx()
            val usableW = (size.width - padX * 2).coerceAtLeast(1f)
            val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)

            val pts = buckets.mapIndexed { i, b ->
                val x = padX + (i.toFloat() / (buckets.size - 1).coerceAtLeast(1)) * usableW
                val ratio = (b.minutes.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val y = padTop + (1f - ratio) * usableH
                Offset(x, y)
            }

            val linePath = Path().apply {
                moveTo(pts.first().x, pts.first().y)
                for (i in 0 until pts.size - 1) {
                    val p0 = pts[maxOf(0, i - 1)]
                    val p1 = pts[i]
                    val p2 = pts[i + 1]
                    val p3 = pts[minOf(pts.lastIndex, i + 2)]
                    val cp1x = p1.x + (p2.x - p0.x) / 6f
                    val cp1y = (p1.y + (p2.y - p0.y) / 6f).coerceIn(padTop, size.height - padBottom)
                    val cp2x = p2.x - (p3.x - p1.x) / 6f
                    val cp2y = (p2.y - (p3.y - p1.y) / 6f).coerceIn(padTop, size.height - padBottom)
                    cubicTo(cp1x, cp1y, cp2x, cp2y, p2.x, p2.y)
                }
            }

            val areaPath = Path().apply {
                addPath(linePath)
                lineTo(pts.last().x, size.height)
                lineTo(pts.first().x, size.height)
                close()
            }

            drawPath(
                path = areaPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFD6C7AE).copy(alpha = 0.25f),
                        Color(0xFF2F5947).copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                ),
            )

            drawPath(
                path = linePath,
                brush = Brush.horizontalGradient(SPARKLINE_DOT_COLORS),
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
            )

            pts.forEachIndexed { idx, pt ->
                val isPeak = idx == peakIndex && buckets[idx].minutes > 0
                val dotColor = SPARKLINE_DOT_COLORS[idx % SPARKLINE_DOT_COLORS.size]
                val outerR = if (isPeak) 7.dp.toPx() else 5.5.dp.toPx()
                val innerR = if (isPeak) 5.dp.toPx() else 3.8.dp.toPx()
                drawCircle(color = ringBg, radius = outerR, center = pt)
                drawCircle(color = dotColor, radius = innerR, center = pt)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
        ) {
            for (b in buckets) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        text = b.label,
                        color = AppColors.Slate500,
                        fontSize = 11.sp,
                    )
                }
            }
        }
    }
}

@Composable
fun UpdateNotificationBanner(
    update: AppUpdateInfo,
    progress: Float?,
    onUpdateClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AppColors.AnalyticsSurface)
            .border(1.dp, AppColors.Teal500.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = null,
                    tint = AppColors.Teal400,
                    modifier = Modifier.size(20.dp),
                )
                Column {
                    Text(
                        text = "Update Available · v${update.versionName}",
                        color = AppColors.Slate100,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Current: v${BuildConfig.VERSION_NAME} · Tap to download & install",
                        color = AppColors.Slate400,
                        fontSize = 11.sp,
                    )
                }
            }
            if (progress == null) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss",
                        tint = AppColors.Slate500,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
                color = AppColors.Teal400,
                trackColor = AppColors.Slate800,
            )
            Text(
                text = "Downloading update… ${(progress * 100).roundToInt()}%",
                color = AppColors.Slate400,
                fontSize = 11.sp,
            )
        } else {
            Button(
                onClick = onUpdateClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.Teal500,
                    contentColor = if (AppColors.IsLight) Color(0xFFFAF9F6) else AppColors.Slate950,
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Update Now", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun SettingsDialog(
    currentThemeId: String,
    showDockLabels: Boolean,
    checkingUpdate: Boolean,
    updateStatusMessage: String?,
    onSelectTheme: (String) -> Unit,
    onOpenSync: () -> Unit,
    onToggleDockLabels: (Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.Slate900,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.Settings, contentDescription = null, tint = AppColors.Teal500, modifier = Modifier.size(20.dp))
                Text(
                    text = "Settings",
                    color = AppColors.Slate100,
                    fontSize = 18.sp,
                    fontFamily = EditorialSerif,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 1. Theme Selector (synced theme IDs with Windows)
                Text(
                    text = "Theme",
                    color = AppColors.Slate100,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    APP_THEME_OPTIONS.chunked(2).forEach { rowThemes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowThemes.forEach { option ->
                                val selected = option.id == currentThemeId
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (selected) option.accentColor.copy(alpha = 0.14f)
                                            else Color.White.copy(alpha = 0.04f)
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (selected) option.accentColor.copy(alpha = 0.6f)
                                            else Color.White.copy(alpha = 0.1f),
                                            shape = RoundedCornerShape(12.dp),
                                        )
                                        .clickable { onSelectTheme(option.id) }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(option.accentColor),
                                    )
                                    Text(
                                        text = option.name,
                                        color = AppColors.Slate100,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                // 2. Sync with another device
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.04f))
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
                        .clickable { onOpenSync() }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.06f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = null,
                            tint = AppColors.Teal500,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sync with another device",
                            color = AppColors.Slate100,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "LAN Wi-Fi pairing & library backup",
                            color = AppColors.Slate400,
                            fontSize = 11.5.sp,
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = AppColors.Slate500,
                        modifier = Modifier.size(20.dp),
                    )
                }

                // 3. Check for Updates
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.04f))
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
                        .clickable(enabled = !checkingUpdate) { onCheckUpdates() }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.06f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (checkingUpdate) {
                            CircularProgressIndicator(
                                color = AppColors.Teal500,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = AppColors.Teal500,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (checkingUpdate) "Checking for Updates…" else "Check for Updates",
                            color = AppColors.Slate100,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME}",
                            color = AppColors.Slate400,
                            fontSize = 11.5.sp,
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = AppColors.Slate500,
                        modifier = Modifier.size(20.dp),
                    )
                }

                if (!updateStatusMessage.isNullOrBlank()) {
                    Text(
                        text = updateStatusMessage,
                        color = AppColors.Slate300,
                        fontSize = 12.sp,
                    )
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                // Dock Labels Toggle Switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onToggleDockLabels(!showDockLabels) }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Dock labels",
                        color = AppColors.Slate100,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Switch(
                        checked = showDockLabels,
                        onCheckedChange = onToggleDockLabels,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = AppColors.Teal500,
                            uncheckedThumbColor = Color(0xFFB5BECD),
                            uncheckedTrackColor = Color(0xFF262932),
                        ),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = AppColors.Teal500, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}
