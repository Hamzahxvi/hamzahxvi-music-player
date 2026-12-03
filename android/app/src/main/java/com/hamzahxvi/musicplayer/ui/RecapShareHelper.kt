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
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.hamzahxvi.musicplayer.R
import com.hamzahxvi.musicplayer.data.EmbeddedTagReader
import com.hamzahxvi.musicplayer.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.util.Locale

enum class RecapCardKind(val label: String, val slug: String) {
    TOP_SONGS("My Top Songs", "top-songs"),
    TOP_ARTISTS("My Top Artists", "top-artists"),
    SUMMARY("Summary", "summary"),
}

object RecapShareHelper {
    const val RECAP_SHARE_CAPTION =
        "My Listening Recap in Hamzahxvi Music Player. Download https://github.com/Hamzahxvi/hamzahxvi-music-player"

    private val CARD_ACCENTS = intArrayOf(
        0xFFD6C7AE.toInt(),
        0xFF9E9173.toInt(),
        0xFF2F5947.toInt(),
        0xFF263B59.toInt(),
        0xFF6B2737.toInt(),
    )

    suspend fun renderRecapBitmap(
        context: Context,
        kind: RecapCardKind,
        summary: AnalyticsSummary,
        displayTracks: List<RankedTrack>,
        period: AnalyticsPeriod,
        palette: OldMoneyPalette,
    ): Bitmap = withContext(Dispatchers.IO) {
        val w = 1080
        val h = 1920
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgArgb = palette.slate950.toArgb()
        val cardArgb = palette.analyticsSurface.toArgb()
        val borderArgb = palette.analyticsBorder.toArgb()
        val text1Argb = palette.slate100.toArgb()
        val text4Argb = palette.slate400.toArgb()
        val accentArgb = palette.teal400.toArgb()

        val serifRegular = ResourcesCompat.getFont(context, R.font.manrope_regular)
            ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val serifBold = ResourcesCompat.getFont(context, R.font.manrope_bold)
            ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)

        // Background + subtle Old Money editorial top aura
        canvas.drawColor(bgArgb)
        drawTopEditorialAura(canvas, w.toFloat())

        val periodLabel = if (period == AnalyticsPeriod.WEEK) "WEEKLY RECAP" else "MONTHLY RECAP"

        when (kind) {
            RecapCardKind.TOP_SONGS -> drawTopSongsCard(
                context = context,
                canvas = canvas,
                w = w.toFloat(),
                periodLabel = periodLabel,
                displayTracks = displayTracks,
                bgArgb = bgArgb,
                cardArgb = cardArgb,
                borderArgb = borderArgb,
                text1Argb = text1Argb,
                text4Argb = text4Argb,
                accentArgb = accentArgb,
                serifRegular = serifRegular,
                serifBold = serifBold,
            )

            RecapCardKind.TOP_ARTISTS -> drawTopArtistsCard(
                context = context,
                canvas = canvas,
                w = w.toFloat(),
                periodLabel = periodLabel,
                artists = summary.topArtists,
                bgArgb = bgArgb,
                cardArgb = cardArgb,
                borderArgb = borderArgb,
                text1Argb = text1Argb,
                text4Argb = text4Argb,
                accentArgb = accentArgb,
                serifRegular = serifRegular,
                serifBold = serifBold,
            )

            RecapCardKind.SUMMARY -> drawSummaryCard(
                context = context,
                canvas = canvas,
                w = w.toFloat(),
                periodLabel = periodLabel,
                summary = summary,
                displayTracks = displayTracks,
                bgArgb = bgArgb,
                cardArgb = cardArgb,
                borderArgb = borderArgb,
                text1Argb = text1Argb,
                text4Argb = text4Argb,
                accentArgb = accentArgb,
                serifRegular = serifRegular,
                serifBold = serifBold,
            )
        }

        // Divider + Small App Logo Watermark Footer
        val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderArgb
            strokeWidth = 2f
        }
        canvas.drawLine(72f, h - 148f, w - 72f, h - 148f, divPaint)
        drawWatermarkFooter(context, canvas, w.toFloat(), h.toFloat(), bgArgb, borderArgb, accentArgb, serifBold)

        bmp
    }

    suspend fun saveBitmapForShare(
        context: Context,
        bitmap: Bitmap,
        kind: RecapCardKind,
    ): File = withContext(Dispatchers.IO) {
        val sharesDir = File(context.cacheDir, "shares").apply { mkdirs() }
        val outFile = File(sharesDir, "hamzahxvi-recap-${kind.slug}.png")
        outFile.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        outFile
    }

    private fun drawTopEditorialAura(canvas: Canvas, w: Float) {
        val p1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.22f, 50f, 480f,
                intArrayOf(0x38D6C7AE, 0x222F5947, 0x00000000),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, 520f, p1)

        val p2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.82f, 80f, 420f,
                intArrayOf(0x336B2737, 0x22263B59, 0x00000000),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, 520f, p2)
    }

    private fun drawTopSongsCard(
        context: Context,
        canvas: Canvas,
        w: Float,
        periodLabel: String,
        displayTracks: List<RankedTrack>,
        bgArgb: Int,
        cardArgb: Int,
        borderArgb: Int,
        text1Argb: Int,
        text4Argb: Int,
        accentArgb: Int,
        serifRegular: Typeface,
        serifBold: Typeface,
    ) {
        val kickerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb
            textSize = 26f
            typeface = serifBold
            letterSpacing = 0.16f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(periodLabel, w / 2f, 165f, kickerPaint)

        val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = text1Argb
            textSize = 68f
            typeface = serifBold
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("My Top Songs", w / 2f, 250f, headingPaint)

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardArgb }
        val top5 = displayTracks.take(5)
        val padX = 76f
        var y = 335f

        top5.forEachIndexed { idx, item ->
            val artSize = if (idx == 0) 224f else 192f
            val rowH = artSize + 36f
            val rect = RectF(padX, y, w - padX, y + rowH)
            canvas.drawRoundRect(rect, 24f, 24f, cardPaint)
            canvas.drawRoundRect(
                rect, 24f, 24f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (idx == 0) accentArgb else borderArgb
                    style = Paint.Style.STROKE
                    strokeWidth = if (idx == 0) 2.5f else 1.8f
                },
            )

            canvas.save()
            val clip = Path().apply { addRoundRect(rect, 24f, 24f, Path.Direction.CW) }
            canvas.clipPath(clip)

            val rankPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 0) accentArgb else text4Argb
                textSize = if (idx == 0) 50f else 40f
                typeface = serifBold
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("${idx + 1}", padX + 46f, y + rowH / 2f + 16f, rankPaint)

            val artX = padX + 94f
            val artY = y + 18f
            val artRect = RectF(artX, artY, artX + artSize, artY + artSize)
            val artBmp = loadTrackBitmap(context, item.track, 320)
            drawRoundedArtwork(canvas, artBmp, artRect, 16f, bgArgb, borderArgb)

            val textX = artX + artSize + 32f
            val maxTextW = (w - padX - 28f) - textX

            val tPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = text1Argb
                textSize = if (idx == 0) 40f else 34f
                typeface = serifBold
            }
            val ellTitle = TextUtils.ellipsize(item.track.title, tPaint, maxTextW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(ellTitle, textX, y + rowH / 2f - 10f, tPaint)

            val aPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = text4Argb
                textSize = 28f
                typeface = serifRegular
            }
            val ellArtist = TextUtils.ellipsize(item.track.artist, aPaint, maxTextW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(ellArtist, textX, y + rowH / 2f + 34f, aPaint)

            if (item.minutes > 0) {
                val mPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentArgb
                    textSize = 23f
                    typeface = serifBold
                }
                canvas.drawText("${item.minutes} min", textX, y + rowH / 2f + 72f, mPaint)
            }

            canvas.restore()
            y += rowH + 24f
        }
    }

    private fun drawTopArtistsCard(
        context: Context,
        canvas: Canvas,
        w: Float,
        periodLabel: String,
        artists: List<RankedArtist>,
        bgArgb: Int,
        cardArgb: Int,
        borderArgb: Int,
        text1Argb: Int,
        text4Argb: Int,
        accentArgb: Int,
        serifRegular: Typeface,
        serifBold: Typeface,
    ) {
        val kickerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb
            textSize = 26f
            typeface = serifBold
            letterSpacing = 0.16f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(periodLabel, w / 2f, 145f, kickerPaint)

        val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = text1Argb
            textSize = 68f
            typeface = serifBold
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("My Top Artists", w / 2f, 230f, headingPaint)

        fun drawArtistTile(idx: Int, x: Float, y: Float, cw: Float, ch: Float) {
            val item = artists.getOrNull(idx) ?: return
            val rect = RectF(x, y, x + cw, y + ch)
            val accentCol = CARD_ACCENTS[idx % CARD_ACCENTS.size]

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(x, y, x, y + ch, cardArgb, bgArgb, Shader.TileMode.CLAMP)
            }
            canvas.drawRoundRect(rect, 30f, 30f, bgPaint)
            canvas.drawRoundRect(
                rect, 30f, 30f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentCol
                    style = Paint.Style.STROKE
                    strokeWidth = 2.5f
                },
            )

            canvas.save()
            val clip = Path().apply { addRoundRect(rect, 30f, 30f, Path.Direction.CW) }
            canvas.clipPath(clip)

            // Top accent ribbon
            canvas.drawRect(x, y, x + cw, y + 10f, Paint().apply { color = accentCol })

            // Circular artist/track artwork
            val diam = minOf(cw - 64f, ch * 0.50f)
            val cx = x + cw / 2f
            val cy = y + 36f + diam / 2f
            val artBmp = item.sampleTrack?.let { loadTrackBitmap(context, it, 280) }
            drawCircularArtwork(canvas, artBmp, cx, cy, diam / 2f, bgArgb, borderArgb)

            val isWide = cw > 340f
            val textTop = cy + diam / 2f + 42f
            val rankPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentArgb
                textSize = if (isWide) 22f else 18f
                typeface = serifBold
            }
            canvas.drawText("#0${idx + 1} TOP ARTIST", x + 24f, textTop, rankPaint)

            val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = text1Argb
                textSize = if (isWide) 36f else 28f
                typeface = serifBold
            }
            val ellName = TextUtils.ellipsize(item.artist, namePaint, cw - 48f, TextUtils.TruncateAt.END).toString()
            canvas.drawText(ellName, x + 24f, textTop + 44f, namePaint)

            val minPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = text4Argb
                textSize = if (isWide) 23f else 19f
                typeface = serifRegular
            }
            val minLabel = if (item.minutes > 0) "${item.minutes} min listened" else "Featured Artist"
            canvas.drawText(minLabel, x + 24f, y + ch - 26f, minPaint)

            canvas.restore()
        }

        val padX = 72f
        val row1Gap = 28f
        val row1W = (w - padX * 2f - row1Gap) / 2f
        val row1H = 470f
        drawArtistTile(0, padX, 290f, row1W, row1H)
        drawArtistTile(1, padX + row1W + row1Gap, 290f, row1W, row1H)

        val row2Gap = 20f
        val row2W = (w - padX * 2f - row2Gap * 2f) / 3f
        val row2H = 400f
        val row2Y = 290f + row1H + 26f
        drawArtistTile(2, padX, row2Y, row2W, row2H)
        drawArtistTile(3, padX + row2W + row2Gap, row2Y, row2W, row2H)
        drawArtistTile(4, padX + (row2W + row2Gap) * 2f, row2Y, row2W, row2H)

        // Ranked 1..5 list below cards
        var listY = row2Y + row2H + 88f
        val numPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = text4Argb
            textSize = 34f
            typeface = serifBold
        }
        artists.take(5).forEachIndexed { idx, a ->
            canvas.drawText("${idx + 1}", 290f, listY, numPaint)
            val aPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 0) accentArgb else text1Argb
                textSize = 36f
                typeface = serifBold
            }
            val ell = TextUtils.ellipsize(a.artist, aPaint, 520f, TextUtils.TruncateAt.END).toString()
            canvas.drawText(ell, 348f, listY, aPaint)
            listY += 66f
        }
    }

    private fun drawSummaryCard(
        context: Context,
        canvas: Canvas,
        w: Float,
        periodLabel: String,
        summary: AnalyticsSummary,
        displayTracks: List<RankedTrack>,
        bgArgb: Int,
        cardArgb: Int,
        borderArgb: Int,
        text1Argb: Int,
        text4Argb: Int,
        accentArgb: Int,
        serifRegular: Typeface,
        serifBold: Typeface,
    ) {
        val padX = 80f
        val heroSize = 680f
        val heroX = (w - heroSize) / 2f
        val heroY = 130f

        val heroTrack = summary.topArtists.firstOrNull()?.sampleTrack ?: displayTracks.firstOrNull()?.track
        val heroBmp = heroTrack?.let { loadTrackBitmap(context, it, 512) }
        val heroRect = RectF(heroX, heroY, heroX + heroSize, heroY + heroSize)
        drawRoundedArtwork(canvas, heroBmp, heroRect, 36f, cardArgb, accentArgb)

        val periodPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb
            textSize = 24f
            typeface = serifBold
            letterSpacing = 0.14f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("LISTENING SUMMARY  ·  $periodLabel", w / 2f, heroY + heroSize + 64f, periodPaint)

        val colTop = heroY + heroSize + 140f
        val leftX = padX
        val rightX = w / 2f + 24f
        val colMaxW = w / 2f - padX - 36f

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = text4Argb
            textSize = 28f
            typeface = serifRegular
        }
        canvas.drawText("Top Artists", leftX, colTop, labelPaint)
        canvas.drawText("Top Songs", rightX, colTop, labelPaint)

        val rankPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb
            textSize = 34f
            typeface = serifBold
        }
        val itemPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = text1Argb
            textSize = 34f
            typeface = serifBold
        }

        val artists5 = summary.topArtists.take(5)
        val songs5 = displayTracks.take(5)
        for (i in 0 until 5) {
            val rowY = colTop + 62f + i * 62f
            artists5.getOrNull(i)?.let { a ->
                canvas.drawText("${i + 1}", leftX, rowY, rankPaint)
                val ell = TextUtils.ellipsize(a.artist, itemPaint, colMaxW - 44f, TextUtils.TruncateAt.END).toString()
                canvas.drawText(ell, leftX + 42f, rowY, itemPaint)
            }
            songs5.getOrNull(i)?.let { s ->
                canvas.drawText("${i + 1}", rightX, rowY, rankPaint)
                val ell = TextUtils.ellipsize(s.track.title, itemPaint, colMaxW - 44f, TextUtils.TruncateAt.END).toString()
                canvas.drawText(ell, rightX + 42f, rowY, itemPaint)
            }
        }

        val metricsY = colTop + 430f
        canvas.drawText("Minutes Listened", leftX, metricsY, labelPaint)
        canvas.drawText("Top Genre", rightX, metricsY, labelPaint)

        val bigNumPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = text1Argb
            textSize = 74f
            typeface = serifBold
        }
        val formattedMins = NumberFormat.getIntegerInstance(Locale.US).format(summary.totalMinutes)
        canvas.drawText(formattedMins, leftX, metricsY + 86f, bigNumPaint)

        val genrePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb
            textSize = 50f
            typeface = serifBold
        }
        val genreLines = wrapTwoLines(summary.topGenre.ifBlank { "Eclectic" }, genrePaint, colMaxW)
        genreLines.forEachIndexed { idx, line ->
            canvas.drawText(line, rightX, metricsY + 68f + idx * 60f, genrePaint)
        }
    }

    private fun wrapTwoLines(text: String, paint: TextPaint, maxW: Float): List<String> {
        if (paint.measureText(text) <= maxW) return listOf(text)
        val words = text.split(Regex("""\s+"""))
        if (words.size <= 1) {
            return listOf(TextUtils.ellipsize(text, paint, maxW, TextUtils.TruncateAt.END).toString())
        }
        var line1 = ""
        var idx = 0
        while (idx < words.size) {
            val cand = if (line1.isEmpty()) words[idx] else "$line1 ${words[idx]}"
            if (paint.measureText(cand) <= maxW) {
                line1 = cand
                idx++
            } else {
                break
            }
        }
        if (line1.isEmpty()) {
            return listOf(TextUtils.ellipsize(text, paint, maxW, TextUtils.TruncateAt.END).toString())
        }
        val rest = words.drop(idx).joinToString(" ")
        return listOf(line1, TextUtils.ellipsize(rest, paint, maxW, TextUtils.TruncateAt.END).toString())
    }

    private fun drawWatermarkFooter(
        context: Context,
        canvas: Canvas,
        w: Float,
        h: Float,
        bgArgb: Int,
        borderArgb: Int,
        accentArgb: Int,
        serifBold: Typeface,
    ) {
        val pad = 72f
        val footY = h - 78f
        val logoSize = 56f
        val logoBmp = BitmapFactory.decodeResource(context.resources, R.drawable.app_logo_mark)
        if (logoBmp != null) {
            val logoRect = RectF(pad, footY - 46f, pad + logoSize, footY - 46f + logoSize)
            drawRoundedArtwork(canvas, logoBmp, logoRect, 14f, bgArgb, borderArgb)
        }

        val wmPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb
            textSize = 24f
            typeface = serifBold
            letterSpacing = 0.08f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("HAMZAHXVI MUSIC PLAYER", w - pad, footY - 10f, wmPaint)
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
            rect, radius, radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = borderColor
                style = Paint.Style.STROKE
                strokeWidth = 2f
            },
        )
    }

    private fun drawCircularArtwork(
        canvas: Canvas,
        bmp: Bitmap?,
        cx: Float,
        cy: Float,
        radius: Float,
        fallbackBg: Int,
        borderColor: Int,
    ) {
        val rect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.save()
        val clip = Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) }
        canvas.clipPath(clip)
        canvas.drawRect(rect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fallbackBg })
        if (bmp != null && !bmp.isRecycled) {
            val srcW = bmp.width
            val srcH = bmp.height
            val side = minOf(srcW, srcH)
            val left = (srcW - side) / 2
            val top = (srcH - side) / 2
            val srcRect = Rect(left, top, left + side, top + side)
            canvas.drawBitmap(bmp, srcRect, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        canvas.restore()

        canvas.drawCircle(
            cx, cy, radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = borderColor
                style = Paint.Style.STROKE
                strokeWidth = 3f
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
            putExtra(Intent.EXTRA_TEXT, RECAP_SHARE_CAPTION)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (preferWhatsApp) {
            val waIntent = Intent(baseIntent).setPackage("com.whatsapp")
            try {
                context.startActivity(waIntent)
                return
            } catch (_: ActivityNotFoundException) {
                val waBiz = Intent(baseIntent).setPackage("com.whatsapp.w4b")
                try {
                    context.startActivity(waBiz)
                    return
                } catch (_: ActivityNotFoundException) {
                    // Fall through to system share sheet
                }
            }
        }
        context.startActivity(Intent.createChooser(baseIntent, "Share Listening Recap"))
    }
}
