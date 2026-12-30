package com.hamzahxvi.musicplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hamzahxvi.musicplayer.R
import com.hamzahxvi.musicplayer.model.Track
import kotlinx.coroutines.delay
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
        canvasColor = Color(0xFF07090D),
        panelColor = Color(0xFF12161E),
        cardColor = Color(0xFF1B202B),
        accentColor = Color(0xFF1ED760),
        accentLightColor = Color(0xFF3BE477),
    ),
    AppThemeOption(
        id = "pitch-noir",
        name = "Obsidian Glass",
        canvasColor = Color(0xFF08090B),
        panelColor = Color(0xFF111317),
        cardColor = Color(0xFF181B20),
        accentColor = Color(0xFF1ED760),
        accentLightColor = Color(0xFF3BE477),
    ),
    AppThemeOption(
        id = "midnight-slate",
        name = "Midnight Slate",
        canvasColor = Color(0xFF080B12),
        panelColor = Color(0xFF101622),
        cardColor = Color(0xFF161F30),
        accentColor = Color(0xFF38BDF8),
        accentLightColor = Color(0xFF5CCBFA),
    ),
    AppThemeOption(
        id = "velvet-dusk",
        name = "Velvet Dusk",
        canvasColor = Color(0xFF0B0911),
        panelColor = Color(0xFF151220),
        cardColor = Color(0xFF1D192B),
        accentColor = Color(0xFFC084FC),
        accentLightColor = Color(0xFFD1A0FD),
    ),
    AppThemeOption(
        id = "warm-carbon",
        name = "Warm Carbon",
        canvasColor = Color(0xFF0D0C0A),
        panelColor = Color(0xFF171512),
        cardColor = Color(0xFF211E1A),
        accentColor = Color(0xFFD6C7AE),
        accentLightColor = Color(0xFFE2D6C2),
    ),
)

private val VALID_THEME_IDS = APP_THEME_OPTIONS.map { it.id }.toSet()

/**
 * Coerces any legacy saved theme ID to a supported theme (defaulting to "pitch-noir").
 */
fun coerceThemeId(id: String?): String =
    if (id != null && id in VALID_THEME_IDS) id else DEFAULT_THEME_ID

/**
 * Bundled Manrope font family applied across the entire app (offline-ready).
 */
val ManropeFont: FontFamily = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

/**
 * Display font alias mapped cleanly to Manrope.
 */
val EditorialSerif: FontFamily = ManropeFont

/**
 * Accent bar spectrum for the Weekly Recap footer bar.
 */
val PITCH_NOIR_SPECTRUM_COLORS: List<Pair<String, Color>> = listOf(
    "Panel" to Color(0xFF1F1F1F),
    "Border" to Color(0xFF2E2E34),
    "Faint" to Color(0xFF9896AF),
    "Muted" to Color(0xFFB9B7CB),
    "Accent" to Color(0xFFC0ADFF),
    "Pink" to Color(0xFFFF83AC),
    "Green" to Color(0xFF1ED760),
)

/**
 * Single monochrome dark palette ("pitch-noir"):
 * Pure black canvas (#000000), flat dark panels (#121212), elevated cards (#1F1F1F),
 * hairline borders, high-contrast light text, and emerald active accent (#1ED760).
 */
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
    val Danger: Color = Color(0xFFFF3B48)

    val HairlineBorder: Color = Color(0x1AFFFFFF) // rgba(255, 255, 255, 0.10)
    val SurfaceHover: Color = Color(0x12FFFFFF)   // rgba(255, 255, 255, 0.07)
    val PlayBg: Color = Color(0xFFFFFFFF)
    val PlayFg: Color = Color(0xFF000000)

    val AnalyticsSurface: Color get() = activeTheme.panelColor
    val AnalyticsBorder: Color = Color(0x1AFFFFFF)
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

private val PitchNoirColorScheme = darkColorScheme(
    primary = AppColors.Teal500,
    onPrimary = Color(0xFF000000),
    secondary = AppColors.Teal400,
    background = AppColors.Slate950,
    onBackground = AppColors.Slate100,
    surface = AppColors.Slate900,
    onSurface = AppColors.Slate100,
    surfaceVariant = AppColors.Slate800,
    onSurfaceVariant = AppColors.Slate400,
    outline = AppColors.HairlineBorder,
)

/**
 * Lightweight flat pure-black canvas backdrop (zero full-screen blur passes).
 */
@Composable
fun AppBackdropLayer(
    @Suppress("UNUSED_PARAMETER") currentTrack: Track? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AppColors.Slate950),
    )
}

/**
 * Minimalist ambient digital music equalizer positioned behind the bottom dock,
 * rising gently from the bottom edge up to ~40% of the screen.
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
    val baseAlpha = if (isPlaying) 0.18f else 0.07f

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.40f),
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
                    val alpha = (baseAlpha * fade * fade).coerceIn(0.01f, 0.24f)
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
        onPrimary = Color(0xFF000000),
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
