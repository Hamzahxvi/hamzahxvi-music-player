package com.hamzahxvi.musicplayer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily

/**
 * Editorial Heritage serif typography used for display headings.
 */
val EditorialSerif: FontFamily = FontFamily.Serif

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

enum class OldMoneyThemeId(
    val id: String,
    val label: String,
    val swatch: Color,
    val isLight: Boolean,
) {
    BLACK("black", "Pure Black", Color(0xFF000000), false),
    WHITE("white", "White", Color(0xFFF5F5F2), true),
    LIGHT_GREY("light-grey", "Light Grey", Color(0xFFC4C4BE), true),
    BEIGE("beige", "Beige", Color(0xFFD6C7AE), true),
    KHAKI("khaki", "Khaki", Color(0xFF9E9173), false),
    DARK_GREEN("dark-green", "Dark Green", Color(0xFF2F5947), false),
    NAVY_BLUE("navy-blue", "Navy Blue", Color(0xFF263B59), false),
    MAROON("maroon", "Maroon", Color(0xFF6B2737), false);

    companion object {
        fun fromId(id: String?): OldMoneyThemeId =
            entries.find { it.id == id } ?: BLACK
    }
}

data class OldMoneyPalette(
    val isLight: Boolean,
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
    OldMoneyThemeId.BLACK -> OldMoneyPalette(
        isLight = false,
        slate950 = Color(0xFF000000), // Minimalist pure black background
        slate900 = Color(0xFF121212), // Deep Obsidian elevated card surface
        slate800 = Color(0xFF222220),
        slate700 = Color(0xFF33322D),
        slate500 = Color(0xFF7F7C73),
        slate400 = Color(0xFFA8A49B),
        slate300 = Color(0xFFC4C4BE),
        slate200 = Color(0xFFE5E2DA),
        slate100 = Color(0xFFF5F5F2),
        teal500 = Color(0xFFD6C7AE), // Champagne Beige accent
        teal400 = Color(0xFFD6C7AE),
        teal300 = Color(0xFFF5F5F2),
        rose400 = Color(0xFFC96B7D),
        analyticsSurface = Color(0xFF121212),
        analyticsBorder = Color(0xFF242422),
    )

    OldMoneyThemeId.DARK_GREEN -> OldMoneyPalette(
        isLight = false,
        slate950 = Color(0xFF0B1812),
        slate900 = Color(0xFF13251D),
        slate800 = Color(0xFF1F382C),
        slate700 = Color(0xFF2F4F40),
        slate500 = Color(0xFF7B9688),
        slate400 = Color(0xFFA4B8AD),
        slate300 = Color(0xFFC9D4CE),
        slate200 = Color(0xFFE6EBE8),
        slate100 = Color(0xFFF5F5F2),
        teal500 = Color(0xFFD6C7AE),
        teal400 = Color(0xFFD6C7AE),
        teal300 = Color(0xFFF5F5F2),
        rose400 = Color(0xFFD17485),
        analyticsSurface = Color(0xFF13251D),
        analyticsBorder = Color(0xFF243E32),
    )

    OldMoneyThemeId.NAVY_BLUE -> OldMoneyPalette(
        isLight = false,
        slate950 = Color(0xFF0A121F),
        slate900 = Color(0xFF121E31),
        slate800 = Color(0xFF1D2E49),
        slate700 = Color(0xFF2C4163),
        slate500 = Color(0xFF7B8CA6),
        slate400 = Color(0xFFA3B1C4),
        slate300 = Color(0xFFC7D0DC),
        slate200 = Color(0xFFE5E9F0),
        slate100 = Color(0xFFF5F5F2),
        teal500 = Color(0xFFD6C7AE),
        teal400 = Color(0xFFD6C7AE),
        teal300 = Color(0xFFF5F5F2),
        rose400 = Color(0xFFD17485),
        analyticsSurface = Color(0xFF121E31),
        analyticsBorder = Color(0xFF23344F),
    )

    OldMoneyThemeId.MAROON -> OldMoneyPalette(
        isLight = false,
        slate950 = Color(0xFF18090E),
        slate900 = Color(0xFF241016),
        slate800 = Color(0xFF361922),
        slate700 = Color(0xFF4F2533),
        slate500 = Color(0xFF99717C),
        slate400 = Color(0xFFBD9CA5),
        slate300 = Color(0xFFD6C3C8),
        slate200 = Color(0xFFEDE3E6),
        slate100 = Color(0xFFF5F5F2),
        teal500 = Color(0xFFD6C7AE),
        teal400 = Color(0xFFD6C7AE),
        teal300 = Color(0xFFF5F5F2),
        rose400 = Color(0xFFE08295),
        analyticsSurface = Color(0xFF241016),
        analyticsBorder = Color(0xFF3D1D27),
    )

    OldMoneyThemeId.KHAKI -> OldMoneyPalette(
        isLight = false,
        slate950 = Color(0xFF1E1A12),
        slate900 = Color(0xFF2A251A),
        slate800 = Color(0xFF3B3426),
        slate700 = Color(0xFF514835),
        slate500 = Color(0xFF968C74),
        slate400 = Color(0xFFB8AF99),
        slate300 = Color(0xFFD4CDBD),
        slate200 = Color(0xFFEAE5DA),
        slate100 = Color(0xFFF5F5F2),
        teal500 = Color(0xFFE5D8C0),
        teal400 = Color(0xFFE5D8C0),
        teal300 = Color(0xFFF5F5F2),
        rose400 = Color(0xFFD67E8D),
        analyticsSurface = Color(0xFF2A251A),
        analyticsBorder = Color(0xFF423B2B),
    )

    OldMoneyThemeId.BEIGE -> OldMoneyPalette(
        isLight = true,
        slate950 = Color(0xFFEFE8DA),
        slate900 = Color(0xFFE4DBC9),
        slate800 = Color(0xFFD4C8B2),
        slate700 = Color(0xFFBFB096),
        slate500 = Color(0xFF695E4C),
        slate400 = Color(0xFF4F4638),
        slate300 = Color(0xFF383126),
        slate200 = Color(0xFF241F18),
        slate100 = Color(0xFF14120E),
        teal500 = Color(0xFF2F5947),
        teal400 = Color(0xFF2F5947),
        teal300 = Color(0xFF1E3D30),
        rose400 = Color(0xFF7F293B),
        analyticsSurface = Color(0xFFE4DBC9),
        analyticsBorder = Color(0xFFCFC2AB),
    )

    OldMoneyThemeId.LIGHT_GREY -> OldMoneyPalette(
        isLight = true,
        slate950 = Color(0xFFE7E7E2),
        slate900 = Color(0xFFDCDCD6),
        slate800 = Color(0xFFCCCCC4),
        slate700 = Color(0xFFB5B5AC),
        slate500 = Color(0xFF5D5D56),
        slate400 = Color(0xFF45453F),
        slate300 = Color(0xFF2E2E2A),
        slate200 = Color(0xFF1D1D1A),
        slate100 = Color(0xFF11110F),
        teal500 = Color(0xFF263B59),
        teal400 = Color(0xFF263B59),
        teal300 = Color(0xFF192940),
        rose400 = Color(0xFF7A2638),
        analyticsSurface = Color(0xFFDCDCD6),
        analyticsBorder = Color(0xFFC4C4BC),
    )

    OldMoneyThemeId.WHITE -> OldMoneyPalette(
        isLight = true,
        slate950 = Color(0xFFFAF9F6),
        slate900 = Color(0xFFF0EEE8),
        slate800 = Color(0xFFE2DFD7),
        slate700 = Color(0xFFCCC8BE),
        slate500 = Color(0xFF66635B),
        slate400 = Color(0xFF4A4741),
        slate300 = Color(0xFF302E2A),
        slate200 = Color(0xFF1D1C19),
        slate100 = Color(0xFF100F0E),
        teal500 = Color(0xFF6B2737),
        teal400 = Color(0xFF6B2737),
        teal300 = Color(0xFF4D1925),
        rose400 = Color(0xFF8C2337),
        analyticsSurface = Color(0xFFF0EEE8),
        analyticsBorder = Color(0xFFDCD8CE),
    )
}

object AppColors {
    var activeTheme by mutableStateOf(OldMoneyThemeId.BLACK)
        private set

    var activePalette by mutableStateOf(paletteFor(OldMoneyThemeId.BLACK))
        private set

    fun applyTheme(id: String?) {
        val next = OldMoneyThemeId.fromId(id)
        if (next != activeTheme) {
            activeTheme = next
            activePalette = paletteFor(next)
        }
    }

    val IsLight: Boolean get() = activePalette.isLight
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
private val EditorialTypography = Typography(
    displayLarge = DefaultTypography.displayLarge.copy(fontFamily = EditorialSerif),
    displayMedium = DefaultTypography.displayMedium.copy(fontFamily = EditorialSerif),
    displaySmall = DefaultTypography.displaySmall.copy(fontFamily = EditorialSerif),
    headlineLarge = DefaultTypography.headlineLarge.copy(fontFamily = EditorialSerif),
    headlineMedium = DefaultTypography.headlineMedium.copy(fontFamily = EditorialSerif),
    headlineSmall = DefaultTypography.headlineSmall.copy(fontFamily = EditorialSerif),
    titleLarge = DefaultTypography.titleLarge.copy(fontFamily = EditorialSerif),
    titleMedium = DefaultTypography.titleMedium.copy(fontFamily = EditorialSerif),
    titleSmall = DefaultTypography.titleSmall.copy(fontFamily = EditorialSerif),
    bodyLarge = DefaultTypography.bodyLarge.copy(fontFamily = EditorialSerif),
    bodyMedium = DefaultTypography.bodyMedium.copy(fontFamily = EditorialSerif),
    bodySmall = DefaultTypography.bodySmall.copy(fontFamily = EditorialSerif),
    labelLarge = DefaultTypography.labelLarge.copy(fontFamily = EditorialSerif),
    labelMedium = DefaultTypography.labelMedium.copy(fontFamily = EditorialSerif),
    labelSmall = DefaultTypography.labelSmall.copy(fontFamily = EditorialSerif),
)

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
            onPrimary = p.slate950,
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

    MaterialTheme(
        colorScheme = colorScheme,
        typography = EditorialTypography,
    ) {
        ProvideTextStyle(value = TextStyle(fontFamily = EditorialSerif)) {
            content()
        }
    }
}
