package com.hamzahxvi.musicplayer.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hamzahxvi.musicplayer.R
import com.hamzahxvi.musicplayer.data.EmbeddedTagReader
import com.hamzahxvi.musicplayer.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Bundled Manrope font family applied across the entire app.
 */
val ManropeFont: FontFamily = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

/**
 * Bundled Impact Oblique (condensed heavy italic) font family applied across the app in Comic Ink themes.
 */
val ImpactObliqueFont: FontFamily = FontFamily(
    Font(R.font.impact_oblique_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.impact_oblique_regular, FontWeight.Medium, FontStyle.Normal),
    Font(R.font.impact_oblique_bold, FontWeight.SemiBold, FontStyle.Normal),
    Font(R.font.impact_oblique_bold, FontWeight.Bold, FontStyle.Normal),
    Font(R.font.impact_oblique_black, FontWeight.ExtraBold, FontStyle.Normal),
    Font(R.font.impact_oblique_black, FontWeight.Black, FontStyle.Normal),
    Font(R.font.impact_oblique_regular, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.impact_oblique_bold, FontWeight.Bold, FontStyle.Italic),
    Font(R.font.impact_oblique_black, FontWeight.ExtraBold, FontStyle.Italic),
)

/**
 * Bundled Cinzel serif font family applied across the app in Glacial Cadence (Cryo) theme.
 */
val CinzelFont: FontFamily = FontFamily(
    Font(R.font.cinzel_regular, FontWeight.Normal),
    Font(R.font.cinzel_regular, FontWeight.Medium),
    Font(R.font.cinzel_semibold, FontWeight.SemiBold),
    Font(R.font.cinzel_bold, FontWeight.Bold),
    Font(R.font.cinzel_bold, FontWeight.ExtraBold),
)

/**
 * Dynamic display font alias: uses Impact Oblique in Comic Ink, Cinzel in Glacial Cadence, Manrope otherwise.
 */
val EditorialSerif: FontFamily
    get() = when {
        AppColors.IsComicInk -> ImpactObliqueFont
        AppColors.IsGlacialCadence -> CinzelFont
        else -> ManropeFont
    }

/**
 * Recommended 7-Color Old Money Sequence (Ordered by Luminance):
 * White, Light Grey, Beige, Khaki, Dark Green, Navy Blue, Maroon
 */
val OLD_MONEY_7_COLORS: List<Pair<String, Color>> = listOf(
    "White" to Color(0xFFF5F5F2),
    "Light Grey" to Color(0xFFC4C4BE),
    "Beige" to Color(0xFFD6C7AE),
    "Khaki" to Color(0xFF9E9173),
    "Dark Green" to Color(0xFF2F5947),
    "Navy Blue" to Color(0xFF263B59),
    "Maroon" to Color(0xFF6B2737),
)

enum class ThemeCategory(val header: String) {
    DYNAMIC("DYNAMIC BACKGROUND"),
    GRADIENT("SMOOTH GRADIENT"),
    COMIC("COMIC INK"),
    SOLID("BACKGROUND COLOR"),
}

enum class OldMoneyThemeId(
    val id: String,
    val label: String,
    val subtitle: String?,
    val category: ThemeCategory,
    val swatch: Color,
    val swatchGradient: List<Color>?,
    val isLight: Boolean,
) {
    FROSTED_GLASS(
        id = "frosted-glass",
        label = "Frosted Glass",
        subtitle = "Lit by current cover",
        category = ThemeCategory.DYNAMIC,
        swatch = Color(0xFF6B5CE7),
        swatchGradient = listOf(Color(0xFF3B82F6), Color(0xFFA855F7), Color(0xFFEC4899), Color(0xFFF59E0B)),
        isLight = false,
    ),
    GRADIENT_ONYX_CHARCOAL(
        id = "gradient-onyx-charcoal",
        label = "Onyx & Charcoal",
        subtitle = "Option 1 · Smooth Gradient",
        category = ThemeCategory.GRADIENT,
        swatch = Color(0xFF1F242E),
        swatchGradient = listOf(Color(0xFF06070A), Color(0xFF1B1F29), Color(0xFF343B4A)),
        isLight = false,
    ),
    GRADIENT_YACHT_IVY(
        id = "gradient-yacht-ivy",
        label = "Yacht Club & Ivy",
        subtitle = "Option 2 · Smooth Gradient",
        category = ThemeCategory.GRADIENT,
        swatch = Color(0xFF133A49),
        swatchGradient = listOf(Color(0xFF0B1E38), Color(0xFF123B4F), Color(0xFF1D4D3E)),
        isLight = false,
    ),
    GRADIENT_ESTATE_TWEED(
        id = "gradient-estate-tweed",
        label = "Estate & Tweed",
        subtitle = "Option 3 · Smooth Gradient",
        category = ThemeCategory.GRADIENT,
        swatch = Color(0xFF372A1D),
        swatchGradient = listOf(Color(0xFF1E160F), Color(0xFF3A2B1D), Color(0xFF3D3B26)),
        isLight = false,
    ),
    GLACIAL_CADENCE(
        id = "glacial-cadence",
        label = "Glacial Cadence",
        subtitle = "Midnight Navy · Ice & Gold",
        category = ThemeCategory.GRADIENT,
        swatch = Color(0xFF162338),
        swatchGradient = listOf(Color(0xFF0B121E), Color(0xFF162338), Color(0xFF88CCF1), Color(0xFFC8B282)),
        isLight = false,
    ),
    COMIC_INK_LIGHT(
        id = "comic-ink-light",
        label = "Comic Ink Light",
        subtitle = "Monochrome Comic Panel · Light",
        category = ThemeCategory.COMIC,
        swatch = Color(0xFFF7F7F7),
        swatchGradient = listOf(Color(0xFFF7F7F7), Color(0xFFF7F7F7), Color(0xFF111111), Color(0xFF111111)),
        isLight = true,
    ),
    COMIC_INK_DARK(
        id = "comic-ink-dark",
        label = "Comic Ink Dark",
        subtitle = "Monochrome Comic Panel · Dark",
        category = ThemeCategory.COMIC,
        swatch = Color(0xFF121212),
        swatchGradient = listOf(Color(0xFF121212), Color(0xFF121212), Color(0xFFF2F2F2), Color(0xFFF2F2F2)),
        isLight = false,
    );

    val isFrostedGlass: Boolean get() = this == FROSTED_GLASS
    val isComicInk: Boolean get() = this == COMIC_INK_LIGHT || this == COMIC_INK_DARK
    val isGlacialCadence: Boolean get() = this == GLACIAL_CADENCE
    val isRichBackdrop: Boolean get() = category == ThemeCategory.DYNAMIC || category == ThemeCategory.GRADIENT

    companion object {
        fun fromId(id: String?): OldMoneyThemeId =
            entries.find { it.id == id } ?: GRADIENT_ONYX_CHARCOAL
    }
}

data class OldMoneyPalette(
    val isLight: Boolean,
    val isFrostedGlass: Boolean = false,
    val isComicInk: Boolean = false,
    val isGlacialCadence: Boolean = false,
    val isRichBackdrop: Boolean = false,
    val gradientStops: List<Color>? = null,
    val comicShadow: Color = Color(0xFF111111),
    val comicTrackBg: Color = Color(0xFFFFFFFF),
    val slate950: Color,
    val slate900: Color,
    val slate800: Color,
    val slate700: Color,
    val slate500: Color,
    val slate400: Color,
    val slate300: Color,
    val slate200: Color,
    val slate100: Color,
    val teal500: Color,
    val teal400: Color,
    val teal300: Color,
    val rose400: Color,
    val analyticsSurface: Color,
    val analyticsBorder: Color,
)

private fun paletteFor(theme: OldMoneyThemeId): OldMoneyPalette = when (theme) {
    OldMoneyThemeId.FROSTED_GLASS -> OldMoneyPalette(
        isLight = false,
        isFrostedGlass = true,
        isRichBackdrop = true,
        gradientStops = listOf(Color(0xFF0E1424), Color(0xFF1B1930), Color(0xFF0B0D14)),
        slate950 = Color(0xFF0A0C12),
        slate900 = Color(0xA611141E),
        slate800 = Color(0x30FFFFFF),
        slate700 = Color(0x47FFFFFF),
        slate500 = Color(0xFFB5BECD),
        slate400 = Color(0xFFD5DCE8),
        slate300 = Color(0xFFEAF0F7),
        slate200 = Color(0xFFF6F9FC),
        slate100 = Color(0xFFFFFFFF),
        teal500 = Color(0xFFF2E8D5),
        teal400 = Color(0xFFF7EFE0),
        teal300 = Color(0xFFFFFFFF),
        rose400 = Color(0xFFF292A4),
        analyticsSurface = Color(0x9E10131C),
        analyticsBorder = Color(0x2EFFFFFF),
    )

    OldMoneyThemeId.GRADIENT_ONYX_CHARCOAL -> OldMoneyPalette(
        isLight = false,
        isFrostedGlass = false,
        isRichBackdrop = true,
        gradientStops = listOf(Color(0xFF050608), Color(0xFF151922), Color(0xFF272D39), Color(0xFF0B0D12)),
        slate950 = Color(0xFF0A0C10),
        slate900 = Color(0xBF151821),
        slate800 = Color(0x24FFFFFF),
        slate700 = Color(0x38FFFFFF),
        slate500 = Color(0xFFA2ABBC),
        slate400 = Color(0xFFC8D0DE),
        slate300 = Color(0xFFE3E8F0),
        slate200 = Color(0xFFF3F6FA),
        slate100 = Color(0xFFFFFFFF),
        teal500 = Color(0xFFE7DBC5),
        teal400 = Color(0xFFF0E6D4),
        teal300 = Color(0xFFFFFFFF),
        rose400 = Color(0xFFEA889B),
        analyticsSurface = Color(0xB8141821),
        analyticsBorder = Color(0x26FFFFFF),
    )

    OldMoneyThemeId.GRADIENT_YACHT_IVY -> OldMoneyPalette(
        isLight = false,
        isFrostedGlass = false,
        isRichBackdrop = true,
        gradientStops = listOf(Color(0xFF071324), Color(0xFF0E2B45), Color(0xFF16433E), Color(0xFF0A1F1A)),
        slate950 = Color(0xFF081524),
        slate900 = Color(0xBA0D202D),
        slate800 = Color(0x28D6EFEA),
        slate700 = Color(0x3ED6EFEA),
        slate500 = Color(0xFFA0BEC7),
        slate400 = Color(0xFFC7DEE3),
        slate300 = Color(0xFFE2EFF2),
        slate200 = Color(0xFFF2F8F9),
        slate100 = Color(0xFFFFFFFF),
        teal500 = Color(0xFFE9DCC4),
        teal400 = Color(0xFFF3E9D6),
        teal300 = Color(0xFFFFFFFF),
        rose400 = Color(0xFFEA8B9D),
        analyticsSurface = Color(0xB30E222E),
        analyticsBorder = Color(0x2BD6EFEA),
    )

    OldMoneyThemeId.GRADIENT_ESTATE_TWEED -> OldMoneyPalette(
        isLight = false,
        isFrostedGlass = false,
        isRichBackdrop = true,
        gradientStops = listOf(Color(0xFF16100B), Color(0xFF2F2317), Color(0xFF363421), Color(0xFF15120D)),
        slate950 = Color(0xFF17120C),
        slate900 = Color(0xBA231B13),
        slate800 = Color(0x29F0E2CA),
        slate700 = Color(0x3EF0E2CA),
        slate500 = Color(0xFFBDB29C),
        slate400 = Color(0xFFD9D0BC),
        slate300 = Color(0xFFEDE7D8),
        slate200 = Color(0xFFF8F4EC),
        slate100 = Color(0xFFFFFFFF),
        teal500 = Color(0xFFF0E2C7),
        teal400 = Color(0xFFF8EED9),
        teal300 = Color(0xFFFFFFFF),
        rose400 = Color(0xFFEC8E9E),
        analyticsSurface = Color(0xB3241C14),
        analyticsBorder = Color(0x2BF0E2CA),
    )

    OldMoneyThemeId.GLACIAL_CADENCE -> OldMoneyPalette(
        isLight = false,
        isGlacialCadence = true,
        isRichBackdrop = true,
        gradientStops = listOf(Color(0xFF0B121E), Color(0xFF0F1929), Color(0xFF131E30)),
        slate950 = Color(0xFF0B121E),
        slate900 = Color(0xFF121D2F),
        slate800 = Color(0x40A5D8FF),
        slate700 = Color(0x59A5D8FF),
        slate500 = Color(0xFF768DAB),
        slate400 = Color(0xFF8FA3BF),
        slate300 = Color(0xFFC7D6E8),
        slate200 = Color(0xFFE2ECF5),
        slate100 = Color(0xFFF0F4F8),
        teal500 = Color(0xFF88CCF1),
        teal400 = Color(0xFFB8E1FF),
        teal300 = Color(0xFFF0F4F8),
        rose400 = Color(0xFFC8B282),
        analyticsSurface = Color(0xFF162338),
        analyticsBorder = Color(0x40A5D8FF),
    )

    OldMoneyThemeId.COMIC_INK_LIGHT -> OldMoneyPalette(
        isLight = true,
        isComicInk = true,
        comicShadow = Color(0xFF111111),
        comicTrackBg = Color(0xFFFFFFFF),
        slate950 = Color(0xFFE2E2E2),
        slate900 = Color(0xFFF7F7F7),
        slate800 = Color(0xFF111111),
        slate700 = Color(0xFF2B2B2B),
        slate500 = Color(0xFF4A4A4A),
        slate400 = Color(0xFF4A4A4A),
        slate300 = Color(0xFF222222),
        slate200 = Color(0xFF111111),
        slate100 = Color(0xFF111111),
        teal500 = Color(0xFF111111),
        teal400 = Color(0xFF111111),
        teal300 = Color(0xFF111111),
        rose400 = Color(0xFF111111),
        analyticsSurface = Color(0xFFF7F7F7),
        analyticsBorder = Color(0xFF111111),
    )

    OldMoneyThemeId.COMIC_INK_DARK -> OldMoneyPalette(
        isLight = false,
        isComicInk = true,
        comicShadow = Color(0xFF000000),
        comicTrackBg = Color(0xFF2A2A2A),
        slate950 = Color(0xFF121212),
        slate900 = Color(0xFF1E1E1E),
        slate800 = Color(0xFFF2F2F2),
        slate700 = Color(0xFFD4D4D4),
        slate500 = Color(0xFFA3A3A3),
        slate400 = Color(0xFFA3A3A3),
        slate300 = Color(0xFFD9D9D9),
        slate200 = Color(0xFFF2F2F2),
        slate100 = Color(0xFFF2F2F2),
        teal500 = Color(0xFFF2F2F2),
        teal400 = Color(0xFFF2F2F2),
        teal300 = Color(0xFFF2F2F2),
        rose400 = Color(0xFFF2F2F2),
        analyticsSurface = Color(0xFF1E1E1E),
        analyticsBorder = Color(0xFFF2F2F2),
    )
}

object AppColors {
    var activeTheme by mutableStateOf(OldMoneyThemeId.GRADIENT_ONYX_CHARCOAL)
        private set

    var activePalette by mutableStateOf(paletteFor(OldMoneyThemeId.GRADIENT_ONYX_CHARCOAL))
        private set

    fun applyTheme(id: String?) {
        val next = OldMoneyThemeId.fromId(id)
        if (next != activeTheme) {
            activeTheme = next
            activePalette = paletteFor(next)
        }
    }

    val IsLight: Boolean get() = activePalette.isLight
    val IsFrostedGlass: Boolean get() = activePalette.isFrostedGlass
    val IsComicInk: Boolean get() = activePalette.isComicInk
    val IsGlacialCadence: Boolean get() = activePalette.isGlacialCadence
    val IsRichBackdrop: Boolean get() = activePalette.isRichBackdrop
    val GradientStops: List<Color>? get() = activePalette.gradientStops
    val ComicShadow: Color get() = activePalette.comicShadow
    val ComicTrackBg: Color get() = activePalette.comicTrackBg
    val Slate950: Color get() = activePalette.slate950
    val Slate900: Color get() = activePalette.slate900
    val Slate800: Color get() = activePalette.slate800
    val Slate700: Color get() = activePalette.slate700
    val Slate500: Color get() = activePalette.slate500
    val Slate400: Color get() = activePalette.slate400
    val Slate300: Color get() = activePalette.slate300
    val Slate200: Color get() = activePalette.slate200
    val Slate100: Color get() = activePalette.slate100
    val Teal500: Color get() = activePalette.teal500
    val Teal400: Color get() = activePalette.teal400
    val Teal300: Color get() = activePalette.teal300
    val Rose400: Color get() = activePalette.rose400
    val AnalyticsSurface: Color get() = activePalette.analyticsSurface
    val AnalyticsBorder: Color get() = activePalette.analyticsBorder
}

private val DefaultTypography = Typography()
private val BrightTextGlowShadow = Shadow(
    color = Color(0x45FFFFFF),
    offset = Offset(0f, 0f),
    blurRadius = 6f,
)

private fun appTypography(fontFamily: FontFamily, noShadow: Boolean): Typography {
    val textShadow = if (noShadow) null else BrightTextGlowShadow
    return Typography(
        displayLarge = DefaultTypography.displayLarge.copy(fontFamily = fontFamily, shadow = textShadow),
        displayMedium = DefaultTypography.displayMedium.copy(fontFamily = fontFamily, shadow = textShadow),
        displaySmall = DefaultTypography.displaySmall.copy(fontFamily = fontFamily, shadow = textShadow),
        headlineLarge = DefaultTypography.headlineLarge.copy(fontFamily = fontFamily, shadow = textShadow),
        headlineMedium = DefaultTypography.headlineMedium.copy(fontFamily = fontFamily, shadow = textShadow),
        headlineSmall = DefaultTypography.headlineSmall.copy(fontFamily = fontFamily, shadow = textShadow),
        titleLarge = DefaultTypography.titleLarge.copy(fontFamily = fontFamily, shadow = textShadow),
        titleMedium = DefaultTypography.titleMedium.copy(fontFamily = fontFamily, shadow = textShadow),
        titleSmall = DefaultTypography.titleSmall.copy(fontFamily = fontFamily, shadow = textShadow),
        bodyLarge = DefaultTypography.bodyLarge.copy(fontFamily = fontFamily, shadow = textShadow),
        bodyMedium = DefaultTypography.bodyMedium.copy(fontFamily = fontFamily, shadow = textShadow),
        bodySmall = DefaultTypography.bodySmall.copy(fontFamily = fontFamily, shadow = textShadow),
        labelLarge = DefaultTypography.labelLarge.copy(fontFamily = fontFamily, shadow = textShadow),
        labelMedium = DefaultTypography.labelMedium.copy(fontFamily = fontFamily, shadow = textShadow),
        labelSmall = DefaultTypography.labelSmall.copy(fontFamily = fontFamily, shadow = textShadow),
    )
}

/**
 * Full-screen atmospheric backdrop for Frosted Glass (lit by current album cover),
 * Smooth Gradients (Onyx & Charcoal, Yacht Club & Ivy, Estate & Tweed), or Solid colors.
 */
@Composable
fun AppBackdropLayer(
    currentTrack: Track?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isFrosted = AppColors.IsFrostedGlass
    val gradientStops = AppColors.GradientStops
    val artKey = if (isFrosted) {
        currentTrack?.customCoverPath ?: currentTrack?.contentUri
    } else {
        null
    }
    var blurredCover by remember(artKey) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(artKey) {
        if (!isFrosted || artKey == null) {
            blurredCover = null
            return@LaunchedEffect
        }
        blurredCover = withContext(Dispatchers.IO) {
            val raw = if (!currentTrack?.customCoverPath.isNullOrBlank()) {
                val f = File(currentTrack!!.customCoverPath!!)
                if (f.isFile) BitmapFactory.decodeFile(f.absolutePath) else null
            } else {
                currentTrack?.contentUri?.let { EmbeddedTagReader.loadAlbumArt(context, it, 128) }
            }
            raw?.let { createAmbientBlurredBitmap(it) }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (gradientStops != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = gradientStops,
                            start = Offset(0f, 0f),
                            end = Offset(900f, 1900f),
                        ),
                    ),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AppColors.Slate950),
            )
        }

        if (isFrosted) {
            val coverBmp = blurredCover
            if (coverBmp != null) {
                Image(
                    bitmap = coverBmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // Luminous fallback frosted-glass wash when no cover is loaded
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0x555E7CE2), Color.Transparent),
                            center = Offset(size.width * 0.2f, size.height * 0.18f),
                            radius = size.width * 0.85f,
                        ),
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0x4CB972A5), Color.Transparent),
                            center = Offset(size.width * 0.82f, size.height * 0.78f),
                            radius = size.width * 0.85f,
                        ),
                    )
                }
            }

            // Frosted glass sheen + dark readability veil
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x7807090E),
                                Color(0x66090C13),
                                Color(0xA606080D),
                            ),
                        ),
                    ),
            )
        }
    }
}

/**
 * Fast, API-26+ compatible multi-pass blur for full-bleed album-art cover glow.
 */
private fun createAmbientBlurredBitmap(source: Bitmap): Bitmap {
    val w = 36
    val h = 36
    val scaled = Bitmap.createScaledBitmap(source, w, h, true)
    val argb = if (scaled.config == Bitmap.Config.ARGB_8888) {
        scaled.copy(Bitmap.Config.ARGB_8888, true)
    } else {
        scaled.copy(Bitmap.Config.ARGB_8888, true)
    }
    val pixels = IntArray(w * h)
    val temp = IntArray(w * h)
    argb.getPixels(pixels, 0, w, 0, 0, w, h)

    // 4 passes of 5x5 box blur produce a silky smooth Gaussian-like frosted glow
    repeat(4) {
        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var r = 0
                var g = 0
                var b = 0
                var count = 0
                for (dx in -2..2) {
                    val nx = (x + dx).coerceIn(0, w - 1)
                    val px = pixels[row + nx]
                    r += (px shr 16) and 0xFF
                    g += (px shr 8) and 0xFF
                    b += px and 0xFF
                    count++
                }
                temp[row + x] = (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
            }
        }
        // Vertical pass
        for (x in 0 until w) {
            for (y in 0 until h) {
                var r = 0
                var g = 0
                var b = 0
                var count = 0
                for (dy in -2..2) {
                    val ny = (y + dy).coerceIn(0, h - 1)
                    val px = temp[ny * w + x]
                    r += (px shr 16) and 0xFF
                    g += (px shr 8) and 0xFF
                    b += px and 0xFF
                    count++
                }
                pixels[y * w + x] = (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
            }
        }
    }

    // Gently boost saturation/luminance for vibrant glass glow
    for (i in pixels.indices) {
        val px = pixels[i]
        val r = (px shr 16) and 0xFF
        val g = (px shr 8) and 0xFF
        val b = px and 0xFF
        val avg = (r + g + b) / 3
        val nr = (avg + ((r - avg) * 1.35f).toInt()).coerceIn(0, 255)
        val ng = (avg + ((g - avg) * 1.35f).toInt()).coerceIn(0, 255)
        val nb = (avg + ((b - avg) * 1.35f).toInt()).coerceIn(0, 255)
        pixels[i] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
    }

    argb.setPixels(pixels, 0, w, 0, 0, w, h)
    return argb
}

/**
 * Minimalist ambient digital music equalizer positioned behind the bottom dock,
 * rising gently from the bottom edge up to ~48% (middle) of the screen.
 */
@Composable
fun DigitalEqualizerBackdrop(
    isPlaying: Boolean,
    seedKey: String = "",
    modifier: Modifier = Modifier,
) {
    if (AppColors.IsComicInk || AppColors.IsGlacialCadence) return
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
            if (isPlaying) {
                phase += 0.095f
            } else {
                phase += 0.012f
            }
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

    val isBrightBg = AppColors.IsLight
    val barTint = if (isBrightBg) Color(0xFF181C24) else Color(0xFFEDE2CF)
    val baseAlpha = when {
        isPlaying && isBrightBg -> 0.28f
        isPlaying -> 0.26f
        isBrightBg -> 0.14f
        else -> 0.11f
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.48f),
        ) {
            // Read phase inside Canvas draw scope so Compose redraws smoothly each tick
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
                val barTotalH = ratio * h * 0.94f
                val segments = (barTotalH / segPitch).toInt().coerceAtLeast(2)
                val x = padX + i * stepW + (stepW - barW) * 0.5f

                for (s in 0 until segments) {
                    val y = h - (s + 1) * segPitch
                    if (y < 0f) break
                    val verticalProgress = 1f - (y / h).coerceIn(0f, 1f)
                    // Smooth fade toward middle screen so it stays minimalist & never hurts legibility
                    val fade = (1f - verticalProgress * 0.90f).coerceIn(0.04f, 1f)
                    val alpha = (baseAlpha * fade * fade * (if (s == segments - 1) 1.25f else 1f)).coerceIn(0.02f, 0.36f)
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
    themeId: String = "black",
    content: @Composable () -> Unit,
) {
    AppColors.applyTheme(themeId)
    val p = AppColors.activePalette
    val colorScheme = if (p.isLight) {
        lightColorScheme(
            primary = p.teal500,
            onPrimary = Color(0xFFFAF9F6),
            secondary = p.teal400,
            background = p.slate950,
            onBackground = p.slate100,
            surface = p.slate900,
            onSurface = p.slate100,
            surfaceVariant = p.slate800,
            onSurfaceVariant = p.slate400,
            outline = p.slate700,
        )
    } else {
        darkColorScheme(
            primary = p.teal500,
            onPrimary = Color(0xFF0A0C10),
            secondary = p.teal400,
            background = p.slate950,
            onBackground = p.slate100,
            surface = p.slate900,
            onSurface = p.slate100,
            surfaceVariant = p.slate800,
            onSurfaceVariant = p.slate400,
            outline = p.slate700,
        )
    }

    val noTextShadow = p.isLight || p.isComicInk || p.isGlacialCadence
    val activeFont = when {
        p.isComicInk -> ImpactObliqueFont
        p.isGlacialCadence -> CinzelFont
        else -> ManropeFont
    }
    val typography = remember(activeFont, noTextShadow) { appTypography(activeFont, noTextShadow) }
    val baseShadow = if (noTextShadow) null else BrightTextGlowShadow

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
    ) {
        ProvideTextStyle(value = TextStyle(fontFamily = activeFont, shadow = baseShadow)) {
            content()
        }
    }
}

/**
 * Bold condensed Impact Oblique display style for Comic Ink headers ("NOW PLAYING", track title, "LYRICS").
 */
fun comicDisplayStyle(
    fontSize: TextUnit,
    color: Color = AppColors.Slate100,
): TextStyle = TextStyle(
    fontFamily = ImpactObliqueFont,
    fontWeight = FontWeight.ExtraBold,
    fontStyle = FontStyle.Italic,
    fontSize = fontSize,
    letterSpacing = 0.6.sp,
    color = color,
    shadow = null,
)

/**
 * Classical high-contrast serif display style for Glacial Cadence headers and track titles.
 */
fun glacialSerifStyle(
    fontSize: TextUnit,
    color: Color = Color(0xFFF0F4F8),
): TextStyle = TextStyle(
    fontFamily = CinzelFont,
    fontWeight = FontWeight.SemiBold,
    fontSize = fontSize,
    letterSpacing = 0.8.sp,
    color = color,
    shadow = null,
)

/**
 * Draws a crisp zero-blur neo-brutalist hard offset shadow behind a rounded rectangle or pill.
 */
fun Modifier.comicHardShadow(
    cornerRadius: Dp,
    offsetX: Dp = 4.dp,
    offsetY: Dp = 4.dp,
    shadowColor: Color = AppColors.ComicShadow,
): Modifier = this.drawBehind {
    val r = cornerRadius.toPx()
    drawRoundRect(
        color = shadowColor,
        topLeft = Offset(offsetX.toPx(), offsetY.toPx()),
        size = size,
        cornerRadius = CornerRadius(r, r),
    )
}

/**
 * Tactile comic-press container: thick solid ink border + zero-blur hard offset shadow
 * that shifts by (2dp, 2dp) and shrinks to 1dp shadow on press.
 */
@Composable
fun ComicPressableBox(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    borderWidth: Dp = 2.dp,
    shadowOffset: Dp = 3.dp,
    containerColor: Color = AppColors.Slate900,
    borderColor: Color = AppColors.Slate100,
    shadowColor: Color = AppColors.ComicShadow,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shift = if (pressed) 2.dp else 0.dp
    val activeShadow = if (pressed) 1.dp else shadowOffset
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .offset(x = shift, y = shift)
            .comicHardShadow(
                cornerRadius = cornerRadius,
                offsetX = activeShadow,
                offsetY = activeShadow,
                shadowColor = shadowColor,
            )
            .clip(shape)
            .background(containerColor)
            .border(borderWidth, borderColor, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = contentAlignment,
        content = content,
    )
}
