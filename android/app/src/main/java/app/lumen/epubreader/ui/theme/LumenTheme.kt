package app.lumen.epubreader.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumen.epubreader.bridge.ThemeTokens

@Immutable
data class GlassPalette(
    val isDark: Boolean,
    val seedPrimary: Color,
    val readerBackground: Color,
    val readerText: Color,
    val readerSecondaryText: Color,
    val glassSurface: Color,
    val glassSurfaceStrong: Color,
    val glassBorder: Color,
    val playbackHighlightBg: Color,
    val playbackHighlightBorder: Color,
    val ambientTop: Color,
    val ambientBottom: Color,
    val useWallpaperBackdrop: Boolean,
    val menuSurface: Color,
    val menuSurfaceStrong: Color,
    val menuText: Color,
    val menuSecondaryText: Color,
    val menuBorder: Color,
    val menuCornerRadius: Dp,
    val menuCompactMode: Boolean,
    val menuIsDark: Boolean,
)

val LocalGlassPalette = staticCompositionLocalOf {
    GlassPalette(
        isDark = true,
        seedPrimary = Color(0xFF0B4674),
        readerBackground = Color(0xC70D1924),
        readerText = Color(0xFFEEF3F8),
        readerSecondaryText = Color(0xFFBDD0E2),
        glassSurface = Color(0xB8142433),
        glassSurfaceStrong = Color(0xE0142433),
        glassBorder = Color(0x42FFFFFF),
        playbackHighlightBg = Color(0x4D3D99D6),
        playbackHighlightBorder = Color(0xBF8BC2EE),
        ambientTop = Color(0x8C0B4674),
        ambientBottom = Color(0xF5060D14),
        useWallpaperBackdrop = false,
        menuSurface = Color(0xDB142433),
        menuSurfaceStrong = Color(0xF5142433),
        menuText = Color(0xFFF0F5FA),
        menuSecondaryText = Color(0xFFBDD0E2),
        menuBorder = Color(0x42FFFFFF),
        menuCornerRadius = 24.dp,
        menuCompactMode = false,
        menuIsDark = true,
    )
}

fun parseHexColor(hex: String, fallback: Color = Color(0xFF0B4674)): Color {
    return try {
        val clean = hex.trim().removePrefix("#")
        val value = clean.toLong(16)
        when (clean.length) {
            8 -> Color(value)
            6 -> Color(0xFF000000L or value)
            else -> fallback
        }
    } catch (_: Exception) {
        fallback
    }
}

private fun ThemeTokens.toColorScheme(): ColorScheme {
    return if (isDark) {
        darkColorScheme(
            primary = parseHexColor(primary),
            onPrimary = parseHexColor(onPrimary),
            primaryContainer = parseHexColor(primaryContainer, Color(0xFF0B4674)),
            onPrimaryContainer = parseHexColor(onPrimaryContainer),
            secondary = parseHexColor(secondary),
            onSecondary = parseHexColor(onSecondary),
            secondaryContainer = parseHexColor(secondaryContainer),
            onSecondaryContainer = parseHexColor(onSecondaryContainer),
            tertiary = parseHexColor(tertiary),
            onTertiary = parseHexColor(onTertiary),
            tertiaryContainer = parseHexColor(tertiaryContainer),
            onTertiaryContainer = parseHexColor(onTertiaryContainer),
            background = parseHexColor(background),
            onBackground = parseHexColor(onBackground),
            surface = parseHexColor(surface),
            onSurface = parseHexColor(onSurface),
            surfaceVariant = parseHexColor(surfaceVariant),
            onSurfaceVariant = parseHexColor(onSurfaceVariant),
            surfaceContainerLowest = parseHexColor(surfaceContainerLowest),
            surfaceContainerLow = parseHexColor(surfaceContainerLow),
            surfaceContainer = parseHexColor(surfaceContainer),
            surfaceContainerHigh = parseHexColor(surfaceContainerHigh),
            surfaceContainerHighest = parseHexColor(surfaceContainerHighest),
            outline = parseHexColor(outline),
            outlineVariant = parseHexColor(outlineVariant),
            error = parseHexColor(error),
            onError = parseHexColor(onError),
        )
    } else {
        lightColorScheme(
            primary = parseHexColor(primary, Color(0xFF0B4674)),
            onPrimary = parseHexColor(onPrimary, Color.White),
            primaryContainer = parseHexColor(primaryContainer),
            onPrimaryContainer = parseHexColor(onPrimaryContainer),
            secondary = parseHexColor(secondary),
            onSecondary = parseHexColor(onSecondary),
            secondaryContainer = parseHexColor(secondaryContainer),
            onSecondaryContainer = parseHexColor(onSecondaryContainer),
            tertiary = parseHexColor(tertiary),
            onTertiary = parseHexColor(onTertiary),
            tertiaryContainer = parseHexColor(tertiaryContainer),
            onTertiaryContainer = parseHexColor(onTertiaryContainer),
            background = parseHexColor(background),
            onBackground = parseHexColor(onBackground),
            surface = parseHexColor(surface),
            onSurface = parseHexColor(onSurface),
            surfaceVariant = parseHexColor(surfaceVariant),
            onSurfaceVariant = parseHexColor(onSurfaceVariant),
            surfaceContainerLowest = parseHexColor(surfaceContainerLowest),
            surfaceContainerLow = parseHexColor(surfaceContainerLow),
            surfaceContainer = parseHexColor(surfaceContainer),
            surfaceContainerHigh = parseHexColor(surfaceContainerHigh),
            surfaceContainerHighest = parseHexColor(surfaceContainerHighest),
            outline = parseHexColor(outline),
            outlineVariant = parseHexColor(outlineVariant),
            error = parseHexColor(error),
            onError = parseHexColor(onError),
        )
    }
}

private val LumenTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.25).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp,
    ),
)

@Composable
fun LumenTheme(
    tokens: ThemeTokens,
    content: @Composable () -> Unit,
) {
    val menuTextColor = parseHexColor(tokens.menuText)
    val palette = GlassPalette(
        isDark = tokens.isDark,
        seedPrimary = parseHexColor(tokens.seedHex, Color(0xFF0B4674)),
        readerBackground = parseHexColor(tokens.readerBackground),
        readerText = parseHexColor(tokens.readerText),
        readerSecondaryText = parseHexColor(tokens.readerSecondaryText),
        glassSurface = parseHexColor(tokens.glassSurface),
        glassSurfaceStrong = parseHexColor(tokens.glassSurfaceStrong),
        glassBorder = parseHexColor(tokens.glassBorder),
        playbackHighlightBg = parseHexColor(tokens.playbackHighlightBg),
        playbackHighlightBorder = parseHexColor(tokens.playbackHighlightBorder),
        ambientTop = parseHexColor(tokens.ambientTop),
        ambientBottom = parseHexColor(tokens.ambientBottom),
        useWallpaperBackdrop = tokens.useWallpaperBackdrop,
        menuSurface = parseHexColor(tokens.menuSurface),
        menuSurfaceStrong = parseHexColor(tokens.menuSurfaceStrong),
        menuText = menuTextColor,
        menuSecondaryText = parseHexColor(tokens.menuSecondaryText),
        menuBorder = parseHexColor(tokens.menuBorder),
        menuCornerRadius = tokens.menuCornerRadiusDp.dp,
        menuCompactMode = tokens.menuCompactMode,
        menuIsDark = tokens.menuIsDark,
    )
    val colorScheme = tokens.toColorScheme()

    CompositionLocalProvider(LocalGlassPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LumenTypography,
        ) {
            CompositionLocalProvider(
                LocalContentColor provides menuTextColor,
                content = content,
            )
        }
    }
}
