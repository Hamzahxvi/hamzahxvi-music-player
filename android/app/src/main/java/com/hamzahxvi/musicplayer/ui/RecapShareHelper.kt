package com.hamzahxvi.musicplayer.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import com.hamzahxvi.musicplayer.R
import com.hamzahxvi.musicplayer.data.EmbeddedTagReader
import com.hamzahxvi.musicplayer.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object RecapShareHelper {
    private val SPARKLINE_HEX = intArrayOf(
        0xFF6B2737.toInt(),
        0xFF263B59.toInt(),
        0xFF2F5947.toInt(),
        0xFF9E9173.toInt(),
        0xFFD6C7AE.toInt(),
        0xFFC4C4BE.toInt(),
        0xFFF5F5F2.toInt(),
    )

    private val MIX_BAR_HEX = intArrayOf(
        0xFFF5F5F2.toInt(),
        0xFFC4C4BE.toInt(),
        0xFFD6C7AE.toInt(),
        0xFF9E9173.toInt(),
        0xFF2F5947.toInt(),
        0xFF263B59.toInt(),
        0xFF6B2737.toInt(),
    )

    suspend fun renderRecapImage(
        context: Context,
        summary: AnalyticsSummary,
        displayTracks: List<RankedTrack>,
        period: AnalyticsPeriod,
        palette: OldMoneyPalette,
    ): File = withContext(Dispatchers.IO) {
        val w = 1080
        val h = 1690
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgArgb = palette.slate950.toArgb()
        val cardArgb = palette.analyticsSurface.toArgb()
        val borderArgb = palette.analyticsBorder.toArgb()
        val text1Argb = palette.slate100.toArgb()
        val text3Argb = palette.slate300.toArgb()
        val text4Argb = palette.slate400.toArgb()
        val text5Argb = palette.slate500.toArgb()
        val accentArgb = palette.teal400.toArgb()

        val serifRegular = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        val serifBold = Typeface.create(Typeface.SERIF, Typeface.BOLD)

        // 1. Background
        canvas.drawColor(bgArgb)

        val pad = 64f
        val contentW = w - pad * 2

        // 2. Editorial Recap Header
        val kickerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb
            textSize = 26f
            typeface = serifBold
            letterSpacing = 0.16f
        }
        val periodText = if (period == AnalyticsPeriod.WEEK) "WEEKLY RECAP" else "MONTHLY RECAP"
        canvas.drawText("LISTENING RECAP  ·  $periodText", pad, 108f, kickerPaint)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = text1Argb
            textSize = 62f
            typeface = serifRegular
        }
        canvas.drawText("My Listening Journal", pad, 182f, titlePaint)

        // 3. Elevated Minutes Listened Card
        val cardTop = 224f
        val cardBottom = 694f
        val cardRect = RectF(pad, cardTop, w - pad, cardBottom)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardArgb }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderArgb
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        canvas.drawRoundRect(cardRect, 34f, 34f, cardPaint)
        canvas.drawRoundRect(cardRect, 34f, 34f, borderPaint)

        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = text4Argb
            textSize = 30f
            typeface = serifRegular
        }
        canvas.drawText("Minutes Listened", pad + 40f, cardTop + 62f, subPaint)

        val metricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = text1Argb
            textSize = 76f
            typeface = serifBold
        }
        val metricStr = "${summary.totalMinutes} min"
        canvas.drawText(metricStr, pad + 40f, cardTop + 148f, metricPaint)

        val deltaStr = if (summary.percentDelta >= 0) "+${summary.percentDelta}%" else "${summary.percentDelta}%"
        val metricWidth = metricPaint.measureText(metricStr)
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF4F8A6E.toInt()
            textSize = 26f
            typeface = serifBold
        }
        val badgeW = badgePaint.measureText(deltaStr) + 32f
        val badgeRect = RectF(pad + 60f + metricWidth, cardTop + 104f, pad + 60f + metricWidth + badgeW, cardTop + 146f)
        canvas.drawRoundRect(badgeRect, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgArgb })
        canvas.drawRoundRect(badgeRect, 12f, 12f, borderPaint)
        canvas.drawText(deltaStr, badgeRect.left + 16f, badgeRect.bottom - 12f, badgePaint)

        // Sparkline inside the card
        val chartLeft = pad + 56f
        val chartRight = w - pad - 56f
        val chartTop = cardTop + 218f
        val chartBottom = cardBottom - 90f
        val maxVal = maxOf(10, summary.buckets.maxOfOrNull { it.minutes } ?: 10)
        val buckets = summary.buckets
        if (buckets.isNotEmpty()) {
            val pts = buckets.mapIndexed { i, b ->
                val x = chartLeft + (i.toFloat() / (buckets.size - 1).coerceAtLeast(1)) * (chartRight - chartLeft)
                val ratio = (b.minutes.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val y = chartTop + (1f - ratio) * (chartBottom - chartTop)
                x to y
            }
            val linePath = Path().apply {
                moveTo(pts.first().first, pts.first().second)
                for (i in 0 until pts.size - 1) {
                    val p0 = pts[maxOf(0, i - 1)]
                    val p1 = pts[i]
                    val p2 = pts[i + 1]
                    val p3 = pts[minOf(pts.lastIndex, i + 2)]
                    val cp1x = p1.first + (p2.first - p0.first) / 6f
                    val cp1y = (p1.second + (p2.second - p0.second) / 6f).coerceIn(chartTop, chartBottom)
                    val cp2x = p2.first - (p3.first - p1.first) / 6f
                    val cp2y = (p2.second - (p3.second - p1.second) / 6f).coerceIn(chartTop, chartBottom)
                    cubicTo(cp1x, cp1y, cp2x, cp2y, p2.first, p2.second)
                }
            }
            val areaPath = Path(linePath).apply {
                lineTo(pts.last().first, chartBottom + 16f)
                lineTo(pts.first().first, chartBottom + 16f)
                close()
            }
            val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, chartTop, 0f, chartBottom + 16f,
                    intArrayOf(0x40D6C7AE, 0x142F5947, 0x00000000),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawPath(areaPath, areaPaint)

            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 6f
                strokeCap = Paint.Cap.ROUND
                shader = LinearGradient(chartLeft, 0f, chartRight, 0f, SPARKLINE_HEX, null, Shader.TileMode.CLAMP)
            }
            canvas.drawPath(linePath, strokePaint)

            val lblPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = text5Argb
                textSize = 24f
                typeface = serifRegular
                textAlign = Paint.Align.CENTER
            }
            val peakPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFD6C7AE.toInt()
                textSize = 25f
                typeface = serifBold
                textAlign = Paint.Align.CENTER
            }
            pts.forEachIndexed { idx, (px, py) ->
                val isPeak = idx == summary.peakIndex && buckets[idx].minutes > 0
                if (isPeak) {
                    canvas.drawText("${buckets[idx].minutes}m", px, py - 24f, peakPaint)
                }
                canvas.drawCircle(px, py, if (isPeak) 15f else 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardArgb })
                canvas.drawCircle(px, py, if (isPeak) 10.5f else 8.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SPARKLINE_HEX[idx % SPARKLINE_HEX.size] })
                canvas.drawText(buckets[idx].label, px, chartBottom + 48f, lblPaint)
            }
        }

        // Flush 7-Segment Mix Bar at bottom of Analytics Card
        canvas.save()
        val clipCard = Path().apply { addRoundRect(cardRect, 34f, 34f, Path.Direction.CW) }
        canvas.clipPath(clipCard)
        val segW = contentW / 7f
        for (i in 0 until 7) {
            val sx = pad + i * segW
            canvas.drawRect(sx, cardBottom - 16f, sx + segW + 1f, cardBottom, Paint().apply { color = MIX_BAR_HEX[i] })
        }
        canvas.restore()

        // 4. Most Listened Tracks Heading
        val sectionY = cardBottom + 80f
        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = text1Argb
            textSize = 44f
            typeface = serifRegular
        }
        canvas.drawText("Most Listened Tracks", pad, sectionY, sectionPaint)

        // 5. #1 Primary Featured Hero Track
        val primary = displayTracks.firstOrNull()
        val heroTop = sectionY + 28f
        val heroBottom = heroTop + 290f
        if (primary != null) {
            val heroRect = RectF(pad, heroTop, w - pad, heroBottom)
            canvas.drawRoundRect(heroRect, 28f, 28f, cardPaint)
            canvas.drawRoundRect(heroRect, 28f, 28f, borderPaint)

            val artSize = 226f
            val artRect = RectF(pad + 32f, heroTop + 32f, pad + 32f + artSize, heroTop + 32f + artSize)
            val artBmp = loadTrackBitmap(context, primary.track, 320)
            drawRoundedArtwork(canvas, artBmp, artRect, 22f, bgArgb, borderArgb)

            val textX = artRect.right + 34f
            val maxTextW = (w - pad - 32f) - textX

            val rankPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentArgb
                textSize = 26f
                typeface = serifBold
                letterSpacing = 0.12f
            }
            canvas.drawText("#01  ·  TOP TRACK", textX, heroTop + 76f, rankPaint)

            val heroTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = text1Argb
                textSize = 42f
                typeface = serifBold
            }
            val heroTitle = TextUtils.ellipsize(primary.track.title, heroTitlePaint, maxTextW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(heroTitle, textX, heroTop + 138f, heroTitlePaint)

            val heroArtistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = text4Argb
                textSize = 30f
                typeface = serifRegular
            }
            val heroArtist = TextUtils.ellipsize(primary.track.artist, heroArtistPaint, maxTextW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(heroArtist, textX, heroTop + 186f, heroArtistPaint)

            if (primary.minutes > 0) {
                val minsPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = text3Argb
                    textSize = 26f
                    typeface = serifBold
                }
                canvas.drawText("${primary.minutes} min listened", textX, heroTop + 240f, minsPaint)
            }
        }

        // 6. #2, #3, #4 Three Secondary Smaller Cards
        val secondary = displayTracks.drop(1).take(3)
        val secTop = heroBottom + 26f
        val secBottom = secTop + 422f
        if (secondary.isNotEmpty()) {
            val gap = 22f
            val colW = (contentW - gap * 2) / 3f
            secondary.forEachIndexed { i, item ->
                val left = pad + i * (colW + gap)
                val rect = RectF(left, secTop, left + colW, secBottom)
                canvas.drawRoundRect(rect, 24f, 24f, cardPaint)
                canvas.drawRoundRect(rect, 24f, 24f, borderPaint)

                canvas.save()
                val cardClip = Path().apply { addRoundRect(rect, 24f, 24f, Path.Direction.CW) }
                canvas.clipPath(cardClip)

                val thumbPad = 18f
                val thumbSize = colW - thumbPad * 2
                val thumbRect = RectF(
                    left + thumbPad,
                    secTop + thumbPad,
                    left + thumbPad + thumbSize,
                    secTop + thumbPad + thumbSize,
                )
                val thumbBmp = loadTrackBitmap(context, item.track, 240)
                drawRoundedArtwork(canvas, thumbBmp, thumbRect, 16f, bgArgb, borderArgb)

                val rPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentArgb
                    textSize = 22f
                    typeface = serifBold
                }
                canvas.drawText("#0${i + 2}", left + thumbPad, thumbRect.bottom + 36f, rPaint)

                val tPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = text1Argb
                    textSize = 25f
                    typeface = serifBold
                }
                val ellTitle = TextUtils.ellipsize(item.track.title, tPaint, thumbSize, TextUtils.TruncateAt.END).toString()
                canvas.drawText(ellTitle, left + thumbPad, thumbRect.bottom + 72f, tPaint)

                val aPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = text4Argb
                    textSize = 21f
                    typeface = serifRegular
                }
                val ellArtist = TextUtils.ellipsize(item.track.artist, aPaint, thumbSize, TextUtils.TruncateAt.END).toString()
                canvas.drawText(ellArtist, left + thumbPad, thumbRect.bottom + 104f, aPaint)

                canvas.restore()
            }
        }

        // 7. Small App Logo Watermark Footer
        val wmY = h - 68f
        val logoSize = 48f
        val logoBmp = BitmapFactory.decodeResource(context.resources, R.drawable.app_logo_mark)
        val wmTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = text4Argb
            textSize = 26f
            typeface = serifRegular
        }
        val wmLabel = "hamzahxvi music player"
        val wmLabelW = wmTextPaint.measureText(wmLabel)
        val totalWmW = logoSize + 16f + wmLabelW
        val wmStartX = (w - totalWmW) / 2f

        if (logoBmp != null) {
            val logoRect = RectF(wmStartX, wmY - logoSize + 10f, wmStartX + logoSize, wmY + 10f)
            drawRoundedArtwork(canvas, logoBmp, logoRect, 10f, bgArgb, borderArgb)
        }
        canvas.drawText(wmLabel, wmStartX + logoSize + 16f, wmY - 4f, wmTextPaint)

        // Save PNG into FileProvider-shared cache directory
        val sharesDir = File(context.cacheDir, "shares").apply { mkdirs() }
        val outFile = File(sharesDir, "hamzahxvi-recap.png")
        outFile.outputStream().use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()
        outFile
    }

    private fun loadTrackBitmap(context: Context, track: Track, maxPx: Int): Bitmap? {
        if (!track.customCoverPath.isNullOrBlank()) {
            val f = File(track.customCoverPath)
            if (f.isFile) {
                try {
                    return BitmapFactory.decodeFile(f.absolutePath)
                } catch (_: Exception) {
                }
            }
        }
        return EmbeddedTagReader.loadAlbumArt(context, track.contentUri, maxPx)
    }

    private fun drawRoundedArtwork(
        canvas: Canvas,
        bmp: Bitmap?,
        rect: RectF,
        radius: Float,
        fallbackBg: Int,
        borderColor: Int,
    ) {
        canvas.save()
        val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.clipPath(clip)
        canvas.drawRect(rect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fallbackBg })
        if (bmp != null && !bmp.isRecycled) {
            // Center-crop source rect
            val srcW = bmp.width
            val srcH = bmp.height
            val side = minOf(srcW, srcH)
            val left = (srcW - side) / 2
            val top = (srcH - side) / 2
            val srcRect = Rect(left, top, left + side, top + side)
            canvas.drawBitmap(bmp, srcRect, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        canvas.restore()
        canvas.drawRoundRect(
            rect,
            radius,
            radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = borderColor
                style = Paint.Style.STROKE
                strokeWidth = 2f
            },
        )
    }

    fun launchShareIntent(context: Context, imageFile: File, preferWhatsApp: Boolean) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            imageFile,
        )
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "My Listening Recap · hamzahxvi music player")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        if (preferWhatsApp) {
            for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
                val waIntent = Intent(baseIntent).setPackage(pkg)
                try {
                    context.startActivity(waIntent)
                    return
                } catch (_: ActivityNotFoundException) {
                }
            }
        }

        val chooser = Intent.createChooser(baseIntent, "Share Listening Recap")
        context.startActivity(chooser)
    }
}
