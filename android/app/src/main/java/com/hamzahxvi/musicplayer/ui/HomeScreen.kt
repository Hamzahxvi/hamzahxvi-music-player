package com.hamzahxvi.musicplayer.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import com.hamzahxvi.musicplayer.model.Playlist
import com.hamzahxvi.musicplayer.model.Track
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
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
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Editorial Top Header: subtle hamzahxvi wordmark + compact Share Recap frosted pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "hamzahxvi",
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 18.sp,
                fontFamily = EditorialSerif,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
            )

            Row(
                modifier = Modifier
                    .height(34.dp)
                    .pressScale()
                    .frostedPill(active = false)
                    .clickable(enabled = !sharingBusy) { showShareSheet = true }
                    .padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = "Share Recap",
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(13.5.dp),
                )
                Text(
                    text = if (sharingBusy) "Preparing…" else "Share Recap",
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Listening Recap Section Title
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (period == AnalyticsPeriod.WEEK) "WEEKLY RECAP" else "MONTHLY RECAP",
                color = Color.White.copy(alpha = 0.48f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp,
            )
            Text(
                text = "Listening Recap",
                color = Color.White,
                fontSize = 26.sp,
                fontFamily = EditorialSerif,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            )
        }

        // Tier 1 Borderless Translucent Time Listened Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .restingGlassCard(cornerRadius = 24.dp),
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
                            color = Color.White.copy(alpha = 0.60f),
                            fontSize = 13.sp,
                            fontFamily = EditorialSerif,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = formatListeningTime(summary.totalMinutes),
                            color = Color.White,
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
                            color = Color.White.copy(alpha = 0.44f),
                            fontSize = 11.sp,
                        )
                    }

                    // Sliding Week | Month Frosted Pill Toggle
                    SlidingPeriodToggle(
                        period = period,
                        onSelect = { period = it },
                    )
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

            // Flush Bottom 7-Segment Spectrum Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp),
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

        // Most Listened Tracks Section
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = "Most Listened Tracks",
                color = Color.White,
                fontSize = 20.sp,
                fontFamily = EditorialSerif,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
            )
            Text(
                text = if (summary.topTracks.isNotEmpty()) {
                    if (period == AnalyticsPeriod.WEEK) "This week" else "This month"
                } else {
                    "Play songs to track"
                },
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 11.sp,
            )
        }

        if (primaryTrack == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .restingGlassCard(cornerRadius = 22.dp)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Add or download songs to build your listening recap.",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                )
            }
        } else {
            // #1 PRIMARY DIRECTIONAL VIGNETTE HERO CARD
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(136.dp)
                    .pressScale(0.98f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF0B0D11))
                    .clickable { onPlayTrack(primaryTrack.track, displayTracks.map { it.track }) },
            ) {
                // Right-aligned full-bleed cover artwork
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxWidth(0.58f)
                        .fillMaxHeight(),
                ) {
                    AlbumArtBox(
                        contentUri = primaryTrack.track.contentUri,
                        customCoverPath = primaryTrack.track.customCoverPath,
                        size = 180.dp,
                        cornerRadius = 0.dp,
                        maxDecodePx = 320,
                    )
                }

                // Directional Left-to-Right Dark Vignette Scrim dissolving artwork into #0B0D11
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                0.0f to Color(0xFF0B0D11),
                                0.46f to Color(0xFF0B0D11).copy(alpha = 0.94f),
                                0.72f to Color(0xFF0B0D11).copy(alpha = 0.48f),
                                1.0f to Color(0xFF0B0D11).copy(alpha = 0.14f),
                            ),
                        ),
                )

                // Foreground metadata + crisp floating white Play button
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "#01 · TOP TRACK",
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                        )
                        Text(
                            text = primaryTrack.track.title,
                            color = Color.White,
                            fontSize = 19.sp,
                            fontFamily = EditorialSerif,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = primaryTrack.track.artist,
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (primaryTrack.plays > 0) {
                            Text(
                                text = formatListensCount(primaryTrack.plays),
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .pressScale(0.92f)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play #1 Track",
                            tint = Color(0xFF0A0B0E),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }

            // #2, #3, #4 THREE SECONDARY BORDERLESS CARDS
            if (secondaryTracks.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    secondaryTracks.forEachIndexed { idx, item ->
                        val rankNum = idx + 2
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .pressScale(0.97f)
                                .restingGlassCard(cornerRadius = 18.dp)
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
                                    cornerRadius = 12.dp,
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
                                    color = Color.White.copy(alpha = 0.60f),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (item.plays > 0) {
                                    Text(
                                        text = formatListensCount(item.plays),
                                        color = Color.White.copy(alpha = 0.48f),
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Text(
                                text = item.track.title,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.track.artist,
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    repeat((3 - secondaryTracks.size).coerceAtLeast(0)) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            // Remaining Top Tracks (#5+) compact borderless list
            if (extraTracks.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .restingGlassCard(cornerRadius = 20.dp),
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
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 12.sp,
                                modifier = Modifier.width(26.dp),
                            )
                            AlbumArtBox(
                                contentUri = item.track.contentUri,
                                customCoverPath = item.track.customCoverPath,
                                size = 38.dp,
                                cornerRadius = 9.dp,
                                maxDecodePx = 96,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.track.title,
                                    color = if (isCurrent) Color.White else AppColors.Slate100,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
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

        // Generous bottom clearance so content glides smoothly behind the blurred Mini Player & Bottom Dock
        Spacer(modifier = Modifier.height(168.dp))
    }

    // Share Recap Visual Preview Picker & WhatsApp Dialog (Clear Liquid Glass Tier 2)
    if (showShareSheet) {
        AlertDialog(
            onDismissRequest = { if (!sharingBusy) showShareSheet = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .frostedGlass(
                    cornerRadius = 26.dp,
                    fillColor = GlassColors.ModalFill,
                    elevated = true,
                ),
            containerColor = Color.Transparent,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Share Listening Recap",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontFamily = EditorialSerif,
                        fontWeight = FontWeight.Bold,
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .pressScale()
                            .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
                            .clickable(enabled = !sharingBusy) { showShareSheet = false },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // 3 Selectable Recap Card Frosted Pills
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .frostedCapsule(fillColor = GlassColors.FieldFill, borderColor = GlassColors.SubtleBorder)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        RecapCardKind.entries.forEach { kind ->
                            val selected = selectedRecapCard == kind
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .pressScale()
                                    .frostedPill(active = selected)
                                    .clickable { selectedRecapCard = kind }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = kind.label,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.62f),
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
                            .restingGlassCard(cornerRadius = 18.dp, fillColor = GlassColors.FieldFill),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = previewBitmap
                        if (previewRendering && bmp == null) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp,
                                color = Color.White,
                            )
                        } else if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = selectedRecapCard.label,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 370.dp)
                                    .padding(8.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                            )
                            if (previewRendering) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                )
                            }
                        }
                    }

                    // Primary White Capsule Action
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .pressScale()
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable(enabled = !sharingBusy && !previewRendering) {
                                triggerShare(preferWhatsApp = true)
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = null,
                            tint = Color(0xFF0A0B0E),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (sharingBusy) "Sharing…" else "Share to WhatsApp",
                            color = Color(0xFF0A0B0E),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                        )
                    }

                    // Secondary Frosted Capsule Action
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .pressScale()
                            .frostedPill(active = false)
                            .clickable(enabled = !sharingBusy && !previewRendering) {
                                triggerShare(preferWhatsApp = false)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Share to Other Apps",
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 12.5.sp,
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
private fun SlidingPeriodToggle(
    period: AnalyticsPeriod,
    onSelect: (AnalyticsPeriod) -> Unit,
) {
    val activeIdx = if (period == AnalyticsPeriod.WEEK) 0 else 1
    BoxWithConstraints(
        modifier = Modifier
            .width(116.dp)
            .height(32.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.06f))
            .padding(3.dp),
    ) {
        val pillWidth = maxWidth / 2
        val offsetX by animateDpAsState(
            targetValue = pillWidth * activeIdx,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "periodPillSlide",
        )
        Box(
            modifier = Modifier
                .offset(x = offsetX)
                .width(pillWidth)
                .fillMaxHeight()
                .frostedPill(active = true),
        )
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onSelect(AnalyticsPeriod.WEEK) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Week",
                    color = if (activeIdx == 0) Color.White else Color.White.copy(alpha = 0.55f),
                    fontSize = 11.sp,
                    fontWeight = if (activeIdx == 0) FontWeight.Bold else FontWeight.Medium,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onSelect(AnalyticsPeriod.MONTH) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Month",
                    color = if (activeIdx == 1) Color.White else Color.White.copy(alpha = 0.55f),
                    fontSize = 11.sp,
                    fontWeight = if (activeIdx == 1) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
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
            .frostedGlass(
                cornerRadius = 22.dp,
                fillColor = GlassColors.SurfaceFill,
                elevated = true,
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Update Available · v${update.versionName}",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Current: v${BuildConfig.VERSION_NAME} · Ready to install",
                        color = Color.White.copy(alpha = 0.58f),
                        fontSize = 11.5.sp,
                    )
                }
            }
            if (progress == null) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .pressScale()
                        .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss",
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        if (progress != null) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.14f),
                )
                Text(
                    text = "Downloading update… ${(progress * 100).roundToInt()}%",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 11.5.sp,
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .pressScale()
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable { onUpdateClick() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Update Now",
                    color = Color(0xFF0A0B0E),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
fun SettingsPane(
    currentThemeId: String,
    showDockLabels: Boolean,
    availableUpdate: AppUpdateInfo? = null,
    updateDownloadProgress: Float? = null,
    checkingUpdate: Boolean,
    updateStatusMessage: String?,
    onSelectTheme: (String) -> Unit,
    onOpenSync: () -> Unit,
    onToggleDockLabels: (Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit = {},
    onDismissUpdate: () -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (onBack != null) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .pressScale()
                        .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(
                text = "Settings",
                color = Color.White,
                fontSize = 28.sp,
                fontFamily = EditorialSerif,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            )
        }

        // Relocated App Update Glass Card (top of Settings — never clutters Home)
        if (availableUpdate != null) {
            UpdateNotificationBanner(
                update = availableUpdate,
                progress = updateDownloadProgress,
                onUpdateClick = onInstallUpdate,
                onDismiss = onDismissUpdate,
            )
        }

        // Section 1: Appearance (Tier 1 borderless glass group)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "APPEARANCE",
                color = Color.White.copy(alpha = 0.50f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .restingGlassCard(cornerRadius = 22.dp)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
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
                                    .pressScale()
                                    .frostedGlass(
                                        cornerRadius = 16.dp,
                                        fillColor = if (selected) GlassColors.ActivePillFill else GlassColors.FieldFill,
                                        borderColor = if (selected) GlassColors.ActivePillBorder else GlassColors.SubtleBorder,
                                    )
                                    .clickable { onSelectTheme(option.id) }
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(option.accentColor)
                                        .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                                )
                                Text(
                                    text = option.name,
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (rowThemes.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                // Hairline separator
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(Color.White.copy(alpha = 0.06f)),
                )

                // Dock Labels Toggle (GlassSwitch)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleDockLabels(!showDockLabels) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Dock labels",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Show text labels under bottom dock icons",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                        )
                    }
                    GlassSwitch(
                        checked = showDockLabels,
                        onCheckedChange = onToggleDockLabels,
                    )
                }

                // Hairline separator
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(Color.White.copy(alpha = 0.06f)),
                )

                // Specular Rim Highlights Toggle (GlassSwitch — parity with Windows Settings)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { GlassColors.specularRimsEnabled = !GlassColors.specularRimsEnabled }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Specular rim highlights",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Top-lit optical glass rim on dock & popovers",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                        )
                    }
                    GlassSwitch(
                        checked = GlassColors.specularRimsEnabled,
                        onCheckedChange = { GlassColors.specularRimsEnabled = it },
                    )
                }
            }
        }

        // Section 2: Library & Sync
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "LIBRARY & SYNC",
                color = Color.White.copy(alpha = 0.50f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .restingGlassCard(cornerRadius = 22.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressScale()
                        .clickable { onOpenSync() }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sync with another device",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "LAN Wi-Fi pairing & library backup",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Section 3: Updates & About
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "UPDATES & ABOUT",
                color = Color.White.copy(alpha = 0.50f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .restingGlassCard(cornerRadius = 22.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressScale()
                        .clickable(enabled = !checkingUpdate) { onCheckUpdates() }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (checkingUpdate) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (checkingUpdate) "Checking for Updates…" else "Check for Updates",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME}",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(20.dp),
                    )
                }

                if (!updateStatusMessage.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .height(0.5.dp)
                            .background(Color.White.copy(alpha = 0.06f)),
                    )
                    Text(
                        text = updateStatusMessage,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(168.dp))
    }
}

private val TonalCardFill = Color(0xFF141519)
private val TonalCardBorder = Color.White.copy(alpha = 0.07f)

@Composable
fun CollapsingEditorialTopBar(
    title: String,
    visible: Boolean,
    hazeState: HazeState? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val barAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(220),
        label = "collapsingHeaderAlpha",
    )
    if (barAlpha <= 0.01f) return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .alpha(barAlpha)
            .background(Color(0xFF0B0C0F).copy(alpha = if (hazeState != null) 0.72f else 0.90f))
            .statusBarsPadding()
            .height(50.dp)
            .padding(horizontal = 16.dp),
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 17.sp,
            fontFamily = EditorialSerif,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center),
        )
        if (trailing != null) {
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                trailing()
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(0.5.dp)
                .background(Color.White.copy(alpha = 0.08f)),
        )
    }
}

@Composable
fun MusicHomePane(
    tracks: List<Track>,
    listeningLog: List<ListeningEntry>,
    playlists: List<Playlist>,
    favourites: Set<String>,
    currentTrackKey: String?,
    onPlayTrack: (Track, List<Track>, String) -> Unit,
    onShuffleAll: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenFavourites: () -> Unit,
    onOpenDownloader: () -> Unit,
    onScroll: (Int, Int) -> Unit,
    hazeState: HazeState? = null,
) {
    val listState = rememberLazyListState()
    var scrolledPastHeader by remember { mutableStateOf(false) }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (idx, off) ->
                scrolledPastHeader = idx > 0 || off > 76
                onScroll(idx, off)
            }
    }

    val dateEyebrow = remember {
        SimpleDateFormat("EEEE, MMM d", Locale.getDefault())
            .format(Date())
            .uppercase(Locale.getDefault())
    }

    val summary = remember(listeningLog, tracks) {
        computeListeningSummary(listeningLog, tracks, AnalyticsPeriod.MONTH)
    }

    val jumpBackIn = remember(summary.topTracks, tracks) {
        val top = summary.topTracks.map { it.track }
        val combined = (top + tracks).distinctBy { it.relativeKey }
        combined.take(4)
    }

    val recentlyAdded = remember(tracks) {
        tracks.sortedByDescending { it.dateAddedSec }.take(10)
    }

    val quickPicks = remember(tracks, jumpBackIn) {
        val used = jumpBackIn.map { it.relativeKey }.toSet()
        val remaining = tracks.filterNot { it.relativeKey in used }
        (remaining.ifEmpty { tracks }).take(12)
    }

    val headerFade by animateFloatAsState(
        targetValue = if (scrolledPastHeader) 0.12f else 1f,
        animationSpec = tween(200),
        label = "homeHeaderFade",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Editorial Header: Date Eyebrow + Bold 32.sp "Home" + Frosted Shuffle Pill
            item(key = "home_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(headerFade),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = dateEyebrow,
                        color = Color.White.copy(alpha = 0.48f),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Home",
                            color = Color.White,
                            fontSize = 32.sp,
                            fontFamily = EditorialSerif,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.6).sp,
                        )
                        if (tracks.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .height(36.dp)
                                    .pressScale()
                                    .frostedPill(active = false)
                                    .clickable(onClick = onShuffleAll)
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Shuffle,
                                    contentDescription = "Shuffle",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Shuffle",
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            if (tracks.isEmpty()) {
                item(key = "home_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(TonalCardFill)
                            .border(0.5.dp, TonalCardBorder, RoundedCornerShape(24.dp))
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "Your music library is empty",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontFamily = EditorialSerif,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Download tracks with the built-in Downloader or sync from your Windows PC.",
                            color = Color.White.copy(alpha = 0.56f),
                            fontSize = 12.5.sp,
                        )
                        Box(
                            modifier = Modifier
                                .height(38.dp)
                                .pressScale()
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable(onClick = onOpenDownloader)
                                .padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Open Downloader",
                                color = Color(0xFF0A0B0E),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            } else {
                // Jump Back In (2x2 compact cards)
                if (jumpBackIn.isNotEmpty()) {
                    item(key = "home_jump_back") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Jump Back In",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontFamily = EditorialSerif,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp,
                            )
                            jumpBackIn.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    pair.forEach { track ->
                                        val isCurrent = track.relativeKey == currentTrackKey
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .pressScale(0.97f)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(if (isCurrent) Color.White.copy(alpha = 0.14f) else TonalCardFill)
                                                .border(
                                                    0.5.dp,
                                                    if (isCurrent) Color.White.copy(alpha = 0.25f) else TonalCardBorder,
                                                    RoundedCornerShape(16.dp),
                                                )
                                                .clickable { onPlayTrack(track, jumpBackIn, "Jump Back In") }
                                                .padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                                        ) {
                                            AlbumArtBox(
                                                contentUri = track.contentUri,
                                                customCoverPath = track.customCoverPath,
                                                size = 44.dp,
                                                cornerRadius = 10.dp,
                                                maxDecodePx = 128,
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = track.title,
                                                    color = Color.White,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = track.artist,
                                                    color = Color.White.copy(alpha = 0.55f),
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                // Recently Added horizontal carousel
                if (recentlyAdded.isNotEmpty()) {
                    item(key = "home_recent") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Recently Added",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontFamily = EditorialSerif,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp,
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(recentlyAdded, key = { "rec_${it.relativeKey}" }) { track ->
                                    val isCurrent = track.relativeKey == currentTrackKey
                                    Column(
                                        modifier = Modifier
                                            .width(136.dp)
                                            .pressScale(0.96f)
                                            .clickable { onPlayTrack(track, recentlyAdded, "Recently Added") },
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        AlbumArtBox(
                                            contentUri = track.contentUri,
                                            customCoverPath = track.customCoverPath,
                                            size = 136.dp,
                                            cornerRadius = 18.dp,
                                            maxDecodePx = 320,
                                        )
                                        Text(
                                            text = track.title,
                                            color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.92f),
                                            fontSize = 12.5.sp,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = track.artist,
                                            color = Color.White.copy(alpha = 0.52f),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Playlists & Favourites quick shelf
                if (favourites.isNotEmpty() || playlists.isNotEmpty()) {
                    item(key = "home_collections") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Your Collections",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontFamily = EditorialSerif,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp,
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (favourites.isNotEmpty()) {
                                    item(key = "home_fav_card") {
                                        Row(
                                            modifier = Modifier
                                                .pressScale(0.97f)
                                                .clip(RoundedCornerShape(18.dp))
                                                .background(TonalCardFill)
                                                .border(0.5.dp, TonalCardBorder, RoundedCornerShape(18.dp))
                                                .clickable(onClick = onOpenFavourites)
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(RoundedCornerShape(11.dp))
                                                    .background(GlassColors.HeartPink.copy(alpha = 0.18f)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Favorite,
                                                    contentDescription = "Favourites",
                                                    tint = GlassColors.HeartPink,
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = "Favourites",
                                                    color = Color.White,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                Text(
                                                    text = "${favourites.size} ${if (favourites.size == 1) "song" else "songs"}",
                                                    color = Color.White.copy(alpha = 0.52f),
                                                    fontSize = 11.sp,
                                                )
                                            }
                                        }
                                    }
                                }
                                items(playlists, key = { "home_pl_${it.id}" }) { pl ->
                                    Row(
                                        modifier = Modifier
                                            .pressScale(0.97f)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(TonalCardFill)
                                            .border(0.5.dp, TonalCardBorder, RoundedCornerShape(18.dp))
                                            .clickable { onOpenPlaylist(pl.id) }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        val plTracks = remember(pl.trackKeys, tracks) {
                                            val byKey = tracks.associateBy { it.relativeKey }
                                            pl.trackKeys.mapNotNull { byKey[it] }
                                        }
                                        PlaylistCoverBox(
                                            playlist = pl,
                                            tracks = plTracks,
                                            size = 38.dp,
                                            cornerRadius = 11.dp,
                                        )
                                        Column {
                                            Text(
                                                text = pl.name,
                                                color = Color.White,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "${pl.trackKeys.size} ${if (pl.trackKeys.size == 1) "song" else "songs"}",
                                                color = Color.White.copy(alpha = 0.52f),
                                                fontSize = 11.sp,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick Picks tonal card
                if (quickPicks.isNotEmpty()) {
                    item(key = "home_quick_picks") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Quick Picks",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontFamily = EditorialSerif,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp,
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(TonalCardFill)
                                    .border(0.5.dp, TonalCardBorder, RoundedCornerShape(24.dp)),
                            ) {
                                quickPicks.forEachIndexed { idx, track ->
                                    val isCurrent = track.relativeKey == currentTrackKey
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onPlayTrack(track, quickPicks, "Quick Picks") }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        AlbumArtBox(
                                            contentUri = track.contentUri,
                                            customCoverPath = track.customCoverPath,
                                            size = 44.dp,
                                            cornerRadius = 11.dp,
                                            maxDecodePx = 128,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = track.title,
                                                color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.92f),
                                                fontSize = 13.5.sp,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = track.artist,
                                                color = Color.White.copy(alpha = 0.52f),
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Text(
                                            text = formatDuration(track.durationMs),
                                            color = Color.White.copy(alpha = 0.42f),
                                            fontSize = 11.5.sp,
                                        )
                                    }
                                    if (idx < quickPicks.lastIndex) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 70.dp, end = 14.dp)
                                                .height(0.5.dp)
                                                .background(Color.White.copy(alpha = 0.06f)),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "home_bottom_spacer") {
                Spacer(modifier = Modifier.height(168.dp))
            }
        }

        CollapsingEditorialTopBar(
            title = "Home",
            visible = scrolledPastHeader,
            hazeState = hazeState,
            trailing = if (tracks.isNotEmpty()) {
                {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .pressScale()
                            .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
                            .clickable(onClick = onShuffleAll),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            } else {
                null
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
fun YouTabPane(
    tracks: List<Track>,
    listeningLog: List<ListeningEntry>,
    currentTrackKey: String?,
    availableUpdate: AppUpdateInfo?,
    updateDownloadProgress: Float?,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenSync: () -> Unit,
    onOpenSettings: () -> Unit,
    onInstallUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onScrollPx: (Int) -> Unit,
    hazeState: HazeState? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    var period by remember { mutableStateOf(AnalyticsPeriod.WEEK) }
    var sharingBusy by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var selectedRecapCard by remember { mutableStateOf(RecapCardKind.SUMMARY) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewRendering by remember { mutableStateOf(false) }

    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.value }.collect { px ->
            onScrollPx(px)
        }
    }

    val scrolledPastHeader = scrollState.value > 76
    val headerFade by animateFloatAsState(
        targetValue = if (scrolledPastHeader) 0.12f else 1f,
        animationSpec = tween(200),
        label = "youHeaderFade",
    )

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

    LaunchedEffect(showShareSheet, selectedRecapCard, period, summary, displayTracks) {
        if (!showShareSheet) return@LaunchedEffect
        previewRendering = true
        try {
            previewBitmap = RecapShareHelper.renderRecapBitmap(
                context = context,
                kind = selectedRecapCard,
                summary = summary,
                displayTracks = displayTracks,
                period = period,
            )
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

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Editorial Header: "You" + Share Recap pill + Circular Settings pill (with update dot)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(headerFade),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "You",
                    color = Color.White,
                    fontSize = 32.sp,
                    fontFamily = EditorialSerif,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.6).sp,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .pressScale()
                            .frostedPill(active = false)
                            .clickable(enabled = !sharingBusy) { showShareSheet = true }
                            .padding(horizontal = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share Recap",
                            tint = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (sharingBusy) "Preparing…" else "Share Recap",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .pressScale()
                            .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
                            .clickable(onClick = onOpenSettings),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = Color.White.copy(alpha = 0.90f),
                            modifier = Modifier.size(19.dp),
                        )
                        if (availableUpdate != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(7.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(GlassColors.HeartPink),
                            )
                        }
                    }
                }
            }

            // Update card right at top of You when available
            if (availableUpdate != null) {
                UpdateNotificationBanner(
                    update = availableUpdate,
                    progress = updateDownloadProgress,
                    onUpdateClick = onInstallUpdate,
                    onDismiss = onDismissUpdate,
                )
            }

            // Listening Time / Recap Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(TonalCardFill)
                    .border(0.5.dp, TonalCardBorder, RoundedCornerShape(24.dp)),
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
                                color = Color.White.copy(alpha = 0.60f),
                                fontSize = 13.sp,
                                fontFamily = EditorialSerif,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = formatListeningTime(summary.totalMinutes),
                                color = Color.White,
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
                                color = Color.White.copy(alpha = 0.44f),
                                fontSize = 11.sp,
                            )
                        }
                        SlidingPeriodToggle(
                            period = period,
                            onSelect = { period = it },
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    SmoothTrendSparkline(
                        buckets = summary.chartBuckets,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp),
                    )
                }

                if (displayTracks.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.5.dp)
                            .background(Color.White.copy(alpha = 0.06f)),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "TOP TRACKS",
                            color = Color.White.copy(alpha = 0.46f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                        )
                        displayTracks.take(4).forEachIndexed { idx, ranked ->
                            val isCurrent = ranked.track.relativeKey == currentTrackKey
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onPlayTrack(ranked.track, displayTracks.map { it.track }) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    color = Color.White.copy(alpha = 0.44f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(16.dp),
                                )
                                AlbumArtBox(
                                    contentUri = ranked.track.contentUri,
                                    customCoverPath = ranked.track.customCoverPath,
                                    size = 38.dp,
                                    cornerRadius = 9.dp,
                                    maxDecodePx = 96,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ranked.track.title,
                                        color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.90f),
                                        fontSize = 13.sp,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = ranked.track.artist,
                                        color = Color.White.copy(alpha = 0.52f),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (ranked.plays > 0) {
                                    Text(
                                        text = formatListensCount(ranked.plays),
                                        color = Color.White.copy(alpha = 0.46f),
                                        fontSize = 11.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Wi-Fi Sync & Settings Tonal Group
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(TonalCardFill)
                    .border(0.5.dp, TonalCardBorder, RoundedCornerShape(24.dp)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenSync)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(Color.White.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Wi-Fi Sync",
                            color = Color.White,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Sync music & playlists with your Windows PC",
                            color = Color.White.copy(alpha = 0.52f),
                            fontSize = 12.sp,
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.42f),
                        modifier = Modifier.size(20.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 66.dp, end = 16.dp)
                        .height(0.5.dp)
                        .background(Color.White.copy(alpha = 0.07f)),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenSettings)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(Color.White.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Settings",
                            color = Color.White,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (availableUpdate != null) {
                                "Update v${availableUpdate.versionName} available"
                            } else {
                                "Appearance, dock labels & updates"
                            },
                            color = if (availableUpdate != null) GlassColors.HeartPink else Color.White.copy(alpha = 0.52f),
                            fontSize = 12.sp,
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.42f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(168.dp))
        }

        CollapsingEditorialTopBar(
            title = "You",
            visible = scrolledPastHeader,
            hazeState = hazeState,
            trailing = {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .pressScale()
                        .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    if (availableUpdate != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(GlassColors.HeartPink),
                        )
                    }
                }
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }

    if (showShareSheet) {
        AlertDialog(
            onDismissRequest = { if (!sharingBusy) showShareSheet = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .frostedGlass(
                    cornerRadius = 26.dp,
                    fillColor = GlassColors.ModalFill,
                    elevated = true,
                ),
            containerColor = Color.Transparent,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Share Listening Recap",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontFamily = EditorialSerif,
                        fontWeight = FontWeight.Bold,
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .pressScale()
                            .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
                            .clickable(enabled = !sharingBusy) { showShareSheet = false },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .frostedCapsule(fillColor = GlassColors.FieldFill, borderColor = GlassColors.SubtleBorder)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        RecapCardKind.entries.forEach { kind ->
                            val selected = selectedRecapCard == kind
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .pressScale()
                                    .frostedPill(active = selected)
                                    .clickable { selectedRecapCard = kind }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = kind.label,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.62f),
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp, max = 380.dp)
                            .restingGlassCard(cornerRadius = 18.dp, fillColor = GlassColors.FieldFill),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = previewBitmap
                        if (previewRendering && bmp == null) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp,
                                color = Color.White,
                            )
                        } else if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = selectedRecapCard.label,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 370.dp)
                                    .padding(8.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                            )
                            if (previewRendering) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .pressScale()
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable(enabled = !sharingBusy && !previewRendering) {
                                triggerShare(preferWhatsApp = true)
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = null,
                            tint = Color(0xFF0A0B0E),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (sharingBusy) "Sharing…" else "Share to WhatsApp",
                            color = Color(0xFF0A0B0E),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .pressScale()
                            .frostedPill(active = false)
                            .clickable(enabled = !sharingBusy && !previewRendering) {
                                triggerShare(preferWhatsApp = false)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Share to Other Apps",
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
            confirmButton = {},
        )
    }
}

