package com.hamzahxvi.musicplayer.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hamzahxvi.musicplayer.R
import com.hamzahxvi.musicplayer.data.EmbeddedTagReader
import com.hamzahxvi.musicplayer.model.Track
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

const val DEFAULT_THEME_ID = "clear-glass"

data class AppThemeOption(
    val id: String,
    val name: String,
    val canvasColor: Color,
    val panelColor: Color,
    val cardColor: Color,
    val accentColor: Color,
    val accentLightColor: Color,
)

val APP_THEME_OPTIONS: List<AppThemeOption> = listOf(
    AppThemeOption(
        id = "clear-glass",
        name = "Clear Liquid Glass",
        canvasColor = Color(0xFF08090C),
        panelColor = Color(0xFF14161C),
        cardColor = Color(0xFF1D2029),
        accentColor = Color(0xFFFFFFFF),
        accentLightColor = Color(0xFFE5E8F0),
    ),
    AppThemeOption(
        id = "pitch-noir",
        name = "Obsidian Glass",
        canvasColor = Color(0xFF050507),
        panelColor = Color(0xFF111215),
        cardColor = Color(0xFF191B20),
        accentColor = Color(0xFFFFFFFF),
        accentLightColor = Color(0xFFE2E4EA),
    ),
    AppThemeOption(
        id = "midnight-slate",
        name = "Midnight Slate",
        canvasColor = Color(0xFF070A11),
        panelColor = Color(0xFF111724),
        cardColor = Color(0xFF182133),
        accentColor = Color(0xFFE2F1FF),
        accentLightColor = Color(0xFFC5E1FA),
    ),
    AppThemeOption(
        id = "velvet-dusk",
        name = "Velvet Dusk",
        canvasColor = Color(0xFF0A0810),
        panelColor = Color(0xFF161222),
        cardColor = Color(0xFF201A30),
        accentColor = Color(0xFFEFE6FF),
        accentLightColor = Color(0xFFDDCBF9),
    ),
    AppThemeOption(
        id = "warm-carbon",
        name = "Warm Carbon",
        canvasColor = Color(0xFF0C0B09),
        panelColor = Color(0xFF181613),
        cardColor = Color(0xFF221F1B),
        accentColor = Color(0xFFF3EADB),
        accentLightColor = Color(0xFFE2D6C2),
    ),
)

private val VALID_THEME_IDS = APP_THEME_OPTIONS.map { it.id }.toSet()

fun coerceThemeId(id: String?): String =
    if (id != null && id in VALID_THEME_IDS) id else DEFAULT_THEME_ID

val ManropeFont: FontFamily = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

val EditorialSerif: FontFamily = ManropeFont

val PITCH_NOIR_SPECTRUM_COLORS: List<Pair<String, Color>> = listOf(
    "Panel" to Color(0xFF232630),
    "Border" to Color(0xFF3A3F4E),
    "Faint" to Color(0xFF8C92A8),
    "Muted" to Color(0xFFB4B9CE),
    "Accent" to Color(0xFFC0ADFF),
    "Pink" to Color(0xFFFF83AC),
    "Light" to Color(0xFFF2F4FA),
)

/**
 * 2-Tier Clear Liquid Glass Material System:
 * - Tier 1 (Resting Content Surfaces): Borderless translucent fill (white/055) with a faint
 *   0.5.dp top-only specular hairline — zero full-perimeter wireframe boxes.
 * - Tier 2 (Floating Liquid Glass Chrome): Real-time Haze backdrop blur (28.dp), lighter frosted
 *   tint, top-lit directional specular rim (0.35 -> 0.06 -> 0.02), and soft downward sheen.
 */
object GlassColors {
    val SurfaceFill: Color = Color(0xFF161920).copy(alpha = 0.58f)
    val ModalFill: Color = Color(0xFF14171E).copy(alpha = 0.88f)
    val CardFill: Color = Color.White.copy(alpha = 0.055f)
    val FieldFill: Color = Color.White.copy(alpha = 0.065f)
    val PillFill: Color = Color.White.copy(alpha = 0.07f)
    val ActivePillFill: Color = Color.White.copy(alpha = 0.18f)
    val ActivePillBorder: Color = Color.White.copy(alpha = 0.28f)
    val RimBorder: Color = Color.White.copy(alpha = 0.14f)
    val SubtleBorder: Color = Color.White.copy(alpha = 0.08f)
    val TopHairline: Color = Color.White.copy(alpha = 0.08f)
    val HeartPink: Color = Color(0xFFFF83AC)
    val DestructiveRed: Color = Color(0xFFFF453A)
    val IdleAmbient: Color = Color(0xFF314078)

    val SpecularRimBrush: Brush = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = 0.35f),
        0.48f to Color.White.copy(alpha = 0.06f),
        1.0f to Color.White.copy(alpha = 0.02f),
    )

    val SubtleRimBrush: Brush = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = 0.16f),
        0.50f to Color.White.copy(alpha = 0.04f),
        1.0f to Color.Transparent,
    )

    val SpecularSheenBrush: Brush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.12f),
            Color.Transparent,
        ),
    )

    val DockHazeStyle: HazeStyle = HazeStyle(
        backgroundColor = Color(0xFF161920),
        blurRadius = 28.dp,
        tint = HazeTint(Color(0xFF161920).copy(alpha = 0.52f)),
        noiseFactor = 0.03f,
    )

    val ModalHazeStyle: HazeStyle = HazeStyle(
        backgroundColor = Color(0xFF14171E),
        blurRadius = 30.dp,
        tint = HazeTint(Color(0xFF14171E).copy(alpha = 0.76f)),
        noiseFactor = 0.03f,
    )

    val FavouriteTileGradient: Brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF6366F1),
            Color(0xFF8B7BF7),
            Color(0xFFB8A4FF),
        ),
    )
}

/**
 * Tier 1 Resting Content Surface: borderless translucent fill + subtle 0.5.dp top-only highlight.
 */
fun Modifier.restingGlassCard(
    cornerRadius: Dp = 20.dp,
    fillColor: Color = GlassColors.CardFill,
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    return this
        .clip(shape)
        .background(fillColor)
        .drawWithContent {
            drawContent()
            val inset = cornerRadius.toPx().coerceAtMost(size.width * 0.25f)
            drawLine(
                color = GlassColors.TopHairline,
                start = Offset(inset, 0.25.dp.toPx()),
                end = Offset(size.width - inset, 0.25.dp.toPx()),
                strokeWidth = 0.5.dp.toPx(),
            )
        }
}

/**
 * Tier 1 / Tier 2 Glass Surface:
 * - When [hazeState] is provided (or [elevated] is true), renders Tier 2 floating Liquid Glass
 *   with live Haze blur, top-lit specular rim (0.35 -> 0.06 -> 0.02), and soft downward sheen.
 * - Otherwise renders Tier 1 borderless resting surface with subtle 0.5.dp top highlight.
 */
fun Modifier.frostedGlass(
    cornerRadius: Dp = 22.dp,
    fillColor: Color = GlassColors.CardFill,
    borderColor: Color? = null,
    hazeState: HazeState? = null,
    hazeStyle: HazeStyle = GlassColors.DockHazeStyle,
    elevated: Boolean = false,
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    if (hazeState != null) {
        val base = this
            .clip(shape)
            .hazeEffect(state = hazeState, style = hazeStyle)
            .background(GlassColors.SpecularSheenBrush)
        return if (borderColor != null) {
            base.border(1.dp, borderColor, shape)
        } else {
            base.border(1.dp, GlassColors.SpecularRimBrush, shape)
        }
    }
    if (elevated || borderColor != null) {
        val base = this
            .clip(shape)
            .background(fillColor)
            .background(GlassColors.SpecularSheenBrush)
        return if (borderColor != null) {
            base.border(1.dp, borderColor, shape)
        } else {
            base.border(1.dp, GlassColors.SpecularRimBrush, shape)
        }
    }
    return this.restingGlassCard(cornerRadius = cornerRadius, fillColor = fillColor)
}

/**
 * Tier 2 Floating Liquid Glass Capsule (Bottom Dock, Segmented Pills, Floating Icon Buttons).
 */
fun Modifier.frostedCapsule(
    fillColor: Color = GlassColors.SurfaceFill,
    borderColor: Color? = null,
    hazeState: HazeState? = null,
    hazeStyle: HazeStyle = GlassColors.DockHazeStyle,
): Modifier {
    val base = if (hazeState != null) {
        this
            .clip(CircleShape)
            .hazeEffect(state = hazeState, style = hazeStyle)
            .background(GlassColors.SpecularSheenBrush)
    } else {
        this
            .clip(CircleShape)
            .background(fillColor)
            .background(GlassColors.SpecularSheenBrush)
    }
    return if (borderColor != null) {
        base.border(1.dp, borderColor, CircleShape)
    } else {
        base.border(1.dp, GlassColors.SpecularRimBrush, CircleShape)
    }
}

fun Modifier.frostedPill(
    active: Boolean,
    activeFill: Color = GlassColors.ActivePillFill,
    inactiveFill: Color = GlassColors.PillFill,
): Modifier = this
    .clip(CircleShape)
    .background(if (active) activeFill else inactiveFill)
    .border(
        width = if (active) 1.dp else 0.75.dp,
        brush = if (active) GlassColors.SpecularRimBrush else GlassColors.SubtleRimBrush,
        shape = CircleShape,
    )

/**
 * Tactile 60 FPS spring press-scale feedback for buttons, pills, and cards.
 * Uses non-consuming pointer observation so it pairs cleanly with Modifier.clickable().
 */
fun Modifier.pressScale(pressedScale: Float = 0.96f): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "pressScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            while (true) {
                awaitPointerEventScope {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    waitForUpOrCancellation()
                    pressed = false
                }
            }
        }
}

/**
 * Smooth vertical top/bottom fade mask for lyrics lists without hard edge clipping.
 */
fun Modifier.verticalEdgeFade(
    topFraction: Float = 0.10f,
    bottomFraction: Float = 0.12f,
): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                topFraction.coerceIn(0.01f, 0.45f) to Color.Black,
                (1f - bottomFraction.coerceIn(0.01f, 0.45f)) to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

object AppColors {
    const val IsLight: Boolean = false

    private var activeTheme by mutableStateOf(APP_THEME_OPTIONS.first())

    fun applyTheme(themeId: String) {
        val canonical = coerceThemeId(themeId)
        activeTheme = APP_THEME_OPTIONS.find { it.id == canonical } ?: APP_THEME_OPTIONS.first()
    }

    val Slate950: Color get() = activeTheme.canvasColor
    val Slate900: Color get() = activeTheme.panelColor
    val Slate800: Color get() = activeTheme.cardColor
    val Slate700: Color = Color(0xFF2B2F38)
    val Slate500: Color = Color(0xFF8E93A2)
    val Slate400: Color = Color(0xFFB4B8C5)
    val Slate300: Color = Color(0xFFD7DAE4)
    val Slate200: Color = Color(0xFFEEF0F6)
    val Slate100: Color = Color(0xFFF8F9FC)

    val Teal500: Color get() = activeTheme.accentColor
    val Teal400: Color get() = activeTheme.accentLightColor
    val Teal300: Color get() = activeTheme.accentLightColor
    val Rose400: Color = Color(0xFFFF83AC)
    val Danger: Color = Color(0xFFFF453A)

    val HairlineBorder: Color = Color(0x24FFFFFF)
    val SurfaceHover: Color = Color(0x12FFFFFF)
    val PlayBg: Color = Color(0xFFFFFFFF)
    val PlayFg: Color = Color(0xFF0A0B0E)

    val AnalyticsSurface: Color get() = GlassColors.CardFill
    val AnalyticsBorder: Color = GlassColors.TopHairline
}

private val DefaultTypography = Typography()

private val PitchNoirTypography = Typography(
    displayLarge = DefaultTypography.displayLarge.copy(fontFamily = ManropeFont),
    displayMedium = DefaultTypography.displayMedium.copy(fontFamily = ManropeFont),
    displaySmall = DefaultTypography.displaySmall.copy(fontFamily = ManropeFont),
    headlineLarge = DefaultTypography.headlineLarge.copy(fontFamily = ManropeFont),
    headlineMedium = DefaultTypography.headlineMedium.copy(fontFamily = ManropeFont),
    headlineSmall = DefaultTypography.headlineSmall.copy(fontFamily = ManropeFont),
    titleLarge = DefaultTypography.titleLarge.copy(fontFamily = ManropeFont),
    titleMedium = DefaultTypography.titleMedium.copy(fontFamily = ManropeFont),
    titleSmall = DefaultTypography.titleSmall.copy(fontFamily = ManropeFont),
    bodyLarge = DefaultTypography.bodyLarge.copy(fontFamily = ManropeFont),
    bodyMedium = DefaultTypography.bodyMedium.copy(fontFamily = ManropeFont),
    bodySmall = DefaultTypography.bodySmall.copy(fontFamily = ManropeFont),
    labelLarge = DefaultTypography.labelLarge.copy(fontFamily = ManropeFont),
    labelMedium = DefaultTypography.labelMedium.copy(fontFamily = ManropeFont),
    labelSmall = DefaultTypography.labelSmall.copy(fontFamily = ManropeFont),
)

private val ambientTintCache = LruCache<String, Int>(64)

private fun extractAmbientColor(bitmap: Bitmap): Color {
    val scaled = Bitmap.createScaledBitmap(bitmap, 16, 16, true)
    var rSum = 0L
    var gSum = 0L
    var bSum = 0L
    var weightSum = 0L
    val hsv = FloatArray(3)
    for (y in 0 until scaled.height) {
        for (x in 0 until scaled.width) {
            val px = scaled.getPixel(x, y)
            val r = AndroidColor.red(px)
            val g = AndroidColor.green(px)
            val b = AndroidColor.blue(px)
            AndroidColor.RGBToHSV(r, g, b, hsv)
            val satWeight = (hsv[1] * 3.5f).toInt().coerceAtLeast(1)
            val valWeight = if (hsv[2] in 0.12f..0.92f) 2 else 1
            val w = (satWeight * valWeight).toLong()
            rSum += r * w
            gSum += g * w
            bSum += b * w
            weightSum += w
        }
    }
    if (scaled !== bitmap) scaled.recycle()
    if (weightSum <= 0L) return GlassColors.IdleAmbient
    val avgR = (rSum / weightSum).toInt().coerceIn(0, 255)
    val avgG = (gSum / weightSum).toInt().coerceIn(0, 255)
    val avgB = (bSum / weightSum).toInt().coerceIn(0, 255)
    AndroidColor.RGBToHSV(avgR, avgG, avgB, hsv)
    hsv[1] = (hsv[1] * 1.38f).coerceIn(0.28f, 0.82f)
    hsv[2] = hsv[2].coerceIn(0.38f, 0.72f)
    return Color(AndroidColor.HSVToColor(hsv))
}

/**
 * Extracts and smoothly animates (650ms) the cover-art-derived ambient tint color.
 */
@Composable
fun rememberAmbientTintColor(currentTrack: Track?): Color {
    val context = LocalContext.current
    val artKey = currentTrack?.customCoverPath ?: currentTrack?.contentUri
    var targetAmbient by remember { mutableStateOf(GlassColors.IdleAmbient) }

    LaunchedEffect(artKey) {
        if (artKey.isNullOrBlank()) {
            targetAmbient = GlassColors.IdleAmbient
            return@LaunchedEffect
        }
        ambientTintCache.get(artKey)?.let { cachedArgb ->
            targetAmbient = Color(cachedArgb)
            return@LaunchedEffect
        }
        val computed = withContext(Dispatchers.IO) {
            try {
                val bmp: Bitmap? = if (!currentTrack?.customCoverPath.isNullOrBlank()) {
                    val f = File(currentTrack!!.customCoverPath!!)
                    if (f.isFile) {
                        BitmapFactory.decodeFile(
                            f.absolutePath,
                            BitmapFactory.Options().apply { inSampleSize = 4 },
                        )
                    } else {
                        null
                    }
                } else {
                    EmbeddedTagReader.loadAlbumArt(context, currentTrack!!.contentUri, 96)
                }
                if (bmp != null) extractAmbientColor(bmp) else GlassColors.IdleAmbient
            } catch (_: Exception) {
                GlassColors.IdleAmbient
            }
        }
        ambientTintCache.put(
            artKey,
            AndroidColor.rgb(
                (computed.red * 255f).toInt(),
                (computed.green * 255f).toInt(),
                (computed.blue * 255f).toInt(),
            ),
        )
        targetAmbient = computed
    }

    val animatedAmbient by animateColorAsState(
        targetValue = targetAmbient,
        animationSpec = tween(durationMillis = 650),
        label = "ambientWashTint",
    )
    return animatedAmbient
}

/**
 * Rich dual-bloom full-screen ambient gradient derived from the active track's artwork
 * so Haze-blurred floating chrome visibly refracts living color.
 */
@Composable
fun AppBackdropLayer(
    currentTrack: Track? = null,
    modifier: Modifier = Modifier,
) {
    val animatedAmbient = rememberAmbientTintColor(currentTrack)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AppColors.Slate950),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            // Primary upper hero radial bloom (0.34f peak alpha)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animatedAmbient.copy(alpha = 0.34f),
                        animatedAmbient.copy(alpha = 0.14f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.52f, h * 0.14f),
                    radius = maxOf(w, h) * 0.82f,
                ),
            )

            // Secondary bottom bloom behind Mini Player & Dock (0.22f peak alpha)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animatedAmbient.copy(alpha = 0.22f),
                        animatedAmbient.copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.78f, h * 0.88f),
                    radius = maxOf(w, h) * 0.62f,
                ),
            )
        }
    }
}

/**
 * Minimalist ambient digital music equalizer positioned behind the bottom dock.
 */
@Composable
fun DigitalEqualizerBackdrop(
    isPlaying: Boolean,
    seedKey: String = "",
    modifier: Modifier = Modifier,
) {
    val barCount = 26
    val seedOffset = remember(seedKey) {
        var h = 19
        for (ch in seedKey) {
            h = (h * 31 + ch.code) and 0xFFFF
        }
        (h % 360) * 0.01745f
    }
    var phase by remember { mutableFloatStateOf(0f) }
    val heights = remember { FloatArray(barCount) { 0.04f } }

    LaunchedEffect(isPlaying, seedOffset) {
        while (true) {
            phase += if (isPlaying) 0.095f else 0.012f
            for (i in 0 until barCount) {
                val nx = i.toFloat() / (barCount - 1).coerceAtLeast(1)
                val centerBias = 0.58f + 0.42f * sin(nx * PI.toFloat())
                val target = if (isPlaying) {
                    val w1 = sin(phase * 1.45f + i * 0.62f + seedOffset) * 0.5f + 0.5f
                    val w2 = sin(phase * 2.55f - i * 0.43f + seedOffset * 1.7f) * 0.5f + 0.5f
                    val w3 = abs(sin(phase * 0.85f + i * 1.15f))
                    val raw = (w1 * 0.46f + w2 * 0.34f + w3 * 0.20f) * centerBias
                    (0.08f + raw * 0.78f).coerceIn(0.06f, 0.90f)
                } else {
                    val idle = sin(phase + i * 0.45f) * 0.5f + 0.5f
                    0.04f + idle * 0.04f * centerBias
                }
                val lerp = if (isPlaying) 0.24f else 0.10f
                heights[i] += (target - heights[i]) * lerp
            }
            delay(if (isPlaying) 36L else 85L)
        }
    }

    val barTint = AppColors.Teal500
    val baseAlpha = if (isPlaying) 0.12f else 0.04f

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.36f),
        ) {
            @Suppress("UNUSED_VARIABLE")
            val tick = phase
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val padX = 10.dp.toPx()
            val usableW = (w - padX * 2f).coerceAtLeast(1f)
            val stepW = usableW / barCount
            val barW = (stepW * 0.58f).coerceIn(3.dp.toPx(), 10.dp.toPx())
            val segH = 3.2.dp.toPx()
            val segGap = 3.0.dp.toPx()
            val segPitch = segH + segGap
            val corner = CornerRadius(barW * 0.3f, barW * 0.3f)

            for (i in 0 until barCount) {
                val ratio = heights[i]
                val barTotalH = ratio * h * 0.90f
                val segments = (barTotalH / segPitch).toInt().coerceAtLeast(2)
                val x = padX + i * stepW + (stepW - barW) * 0.5f

                for (s in 0 until segments) {
                    val y = h - (s + 1) * segPitch
                    if (y < 0f) break
                    val verticalProgress = 1f - (y / h).coerceIn(0f, 1f)
                    val fade = (1f - verticalProgress * 0.92f).coerceIn(0.03f, 1f)
                    val alpha = (baseAlpha * fade * fade).coerceIn(0.01f, 0.18f)
                    drawRoundRect(
                        color = barTint.copy(alpha = alpha),
                        topLeft = Offset(x, y),
                        size = Size(barW, segH),
                        cornerRadius = corner,
                    )
                }
            }
        }
    }
}

@Composable
fun HamzahxviTheme(
    themeId: String = DEFAULT_THEME_ID,
    content: @Composable () -> Unit,
) {
    AppColors.applyTheme(themeId)
    val colorScheme = darkColorScheme(
        primary = AppColors.Teal500,
        onPrimary = Color(0xFF0A0B0E),
        secondary = AppColors.Teal400,
        background = AppColors.Slate950,
        onBackground = AppColors.Slate100,
        surface = AppColors.Slate900,
        onSurface = AppColors.Slate100,
        surfaceVariant = AppColors.Slate800,
        onSurfaceVariant = AppColors.Slate400,
        outline = AppColors.HairlineBorder,
    )
    MaterialTheme(
        colorScheme = colorScheme,
        typography = PitchNoirTypography,
    ) {
        ProvideTextStyle(value = TextStyle(fontFamily = ManropeFont)) {
            content()
        }
    }
}
