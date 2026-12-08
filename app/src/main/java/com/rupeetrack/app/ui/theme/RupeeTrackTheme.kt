package com.rupeetrack.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rupeetrack.app.data.prefs.ThemeMode

@Immutable
data class RupeeTrackColors(
    val isDark: Boolean,
    val surface: Color,
    val onSurface: Color,
    val onSurfaceMuted: Color,
    val surfaceCard: Color,
    val onSurfaceCard: Color,
    val surfaceElevated: Color,
    val onSurfaceElevated: Color,
    val border: Color,
    val borderStrong: Color,
    val headerBackground: Color,
    val onHeaderBackground: Color,
    val dockBackground: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val positive: Color,
    val onPositive: Color,
    val positiveContainer: Color,
    val onPositiveContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val negative: Color,
    val onNegative: Color,
    val negativeContainer: Color,
    val onNegativeContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color
)

@Immutable
data class RupeeTrackShapes(
    val sm: Dp,
    val input: Dp,
    val md: Dp,
    val card: Dp,
    val cardLarge: Dp,
    val borderWidth: Dp,
    val cardBorderWidth: Dp
)

@Immutable
data class RupeeTrackTypography(
    val displayLarge: TextStyle,
    val displayLargeMobile: TextStyle,
    val headlineLarge: TextStyle,
    val headlineMedium: TextStyle,
    val titleLarge: TextStyle,
    val titleMedium: TextStyle,
    val bodyMedium: TextStyle,
    val bodySmall: TextStyle,
    val labelMedium: TextStyle,
    val labelSmall: TextStyle,
    val monoSmall: TextStyle
)

fun TextStyle.tabularNums(): TextStyle = copy(fontFeatureSettings = "tnum")

private val KawaiiDarkColors = RupeeTrackColors(
    isDark = true,
    surface = Color(0xFF12101B),
    onSurface = Color(0xFFF4EEFF),
    onSurfaceMuted = Color(0xFFAEA9B8),
    surfaceCard = Color(0xFF1C1A25),
    onSurfaceCard = Color(0xFFF4EEFF),
    surfaceElevated = Color(0xFF262335),
    onSurfaceElevated = Color(0xFFF4EEFF),
    border = Color(0xFF4A3D7C),
    borderStrong = Color(0xFF4A3D7C),
    headerBackground = Color(0xFF332664),
    onHeaderBackground = Color(0xFFE7DEFF),
    dockBackground = Color(0xFF262335),
    primary = Color(0xFFC4B5FD),
    onPrimary = Color(0xFF1E0E4E),
    primaryContainer = Color(0xFF332664),
    onPrimaryContainer = Color(0xFFE7DEFF),
    positive = Color(0xFF86EFAC),
    onPositive = Color(0xFF00210F),
    positiveContainer = Color(0xFF00391D),
    onPositiveContainer = Color(0xFFC2FFD2),
    warning = Color(0xFFFDBA74),
    onWarning = Color(0xFF2C1600),
    warningContainer = Color(0xFF492900),
    onWarningContainer = Color(0xFFFFDCBD),
    negative = Color(0xFFFDA4AF),
    onNegative = Color(0xFF3B0613),
    negativeContainer = Color(0xFF571C27),
    onNegativeContainer = Color(0xFFFFD9DC),
    info = Color(0xFF7DD3FC),
    onInfo = Color(0xFF001E2B),
    infoContainer = Color(0xFF003547),
    onInfoContainer = Color(0xFFC0E8FF)
)

private val CreamStudioColors = RupeeTrackColors(
    isDark = false,
    surface = Color(0xFFF0E8D5),
    onSurface = Color(0xFF191917),
    onSurfaceMuted = Color(0xFF5E5B52),
    surfaceCard = Color(0xFFFAF6ED),
    onSurfaceCard = Color(0xFF191917),
    surfaceElevated = Color(0xFFE6DCC7),
    onSurfaceElevated = Color(0xFF191917),
    border = Color(0xFFD8CEB8),
    borderStrong = Color(0xFFC2B69E),
    headerBackground = Color(0xFFF0E8D5),
    onHeaderBackground = Color(0xFF191917),
    dockBackground = Color(0xFFFAF6ED),
    primary = Color(0xFF191917),
    onPrimary = Color(0xFFFAF8F3),
    primaryContainer = Color(0xFFE6DCC7),
    onPrimaryContainer = Color(0xFF191917),
    positive = Color(0xFF335C2B),
    onPositive = Color(0xFFFFFFFF),
    positiveContainer = Color(0xFFE7EFE4),
    onPositiveContainer = Color(0xFF24421E),
    warning = Color(0xFFE5A928),
    onWarning = Color(0xFF191917),
    warningContainer = Color(0xFFFDF3D7),
    onWarningContainer = Color(0xFF5C4004),
    negative = Color(0xFFB83B22),
    onNegative = Color(0xFFFFFFFF),
    negativeContainer = Color(0xFFFCEAE6),
    onNegativeContainer = Color(0xFF7A2312),
    info = Color(0xFF98C6DE),
    onInfo = Color(0xFF191917),
    infoContainer = Color(0xFFE6F2F8),
    onInfoContainer = Color(0xFF16425B)
)

private val KawaiiDarkShapes = RupeeTrackShapes(
    sm = 6.dp,
    input = 10.dp,
    md = 14.dp,
    card = 20.dp,
    cardLarge = 24.dp,
    borderWidth = 1.dp,
    cardBorderWidth = 2.dp
)

private val CreamStudioShapes = RupeeTrackShapes(
    sm = 6.dp,
    input = 8.dp,
    md = 12.dp,
    card = 16.dp,
    cardLarge = 20.dp,
    borderWidth = 1.dp,
    cardBorderWidth = 1.dp
)

private val KawaiiDarkTypography = RupeeTrackTypography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 36.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    ),
    displayLargeMobile = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 32.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 38.sp,
        letterSpacing = (-0.4).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 24.sp,
        letterSpacing = (-0.1).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 18.sp,
        letterSpacing = 0.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    monoSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 16.sp,
        letterSpacing = 0.sp
    )
)

private val CreamStudioTypography = RupeeTrackTypography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 36.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 40.sp,
        letterSpacing = (-0.72).sp,
        fontFeatureSettings = "tnum"
    ),
    displayLargeMobile = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 32.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 36.sp,
        letterSpacing = (-0.64).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 30.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 16.sp,
        letterSpacing = 0.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 16.sp,
        letterSpacing = 0.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 16.sp,
        letterSpacing = 0.01.sp
    ),
    monoSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 16.sp,
        letterSpacing = 0.sp
    )
)

private val LocalRupeeTrackColors = staticCompositionLocalOf { KawaiiDarkColors }
private val LocalRupeeTrackShapes = staticCompositionLocalOf { KawaiiDarkShapes }
private val LocalRupeeTrackTypography = staticCompositionLocalOf { KawaiiDarkTypography }

object RupeeTrackTheme {
    val colors: RupeeTrackColors
        @Composable
        @ReadOnlyComposable
        get() = LocalRupeeTrackColors.current

    val shapes: RupeeTrackShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalRupeeTrackShapes.current

    val typography: RupeeTrackTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalRupeeTrackTypography.current
}

@Composable
fun RupeeTrackTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val colors = when (themeMode) {
        ThemeMode.KAWAII_DARK -> KawaiiDarkColors
        ThemeMode.CREAM_STUDIO -> CreamStudioColors
    }
    val shapes = when (themeMode) {
        ThemeMode.KAWAII_DARK -> KawaiiDarkShapes
        ThemeMode.CREAM_STUDIO -> CreamStudioShapes
    }
    val typography = when (themeMode) {
        ThemeMode.KAWAII_DARK -> KawaiiDarkTypography
        ThemeMode.CREAM_STUDIO -> CreamStudioTypography
    }

    val materialColorScheme = if (colors.isDark) {
        darkColorScheme(
            primary = colors.primary,
            onPrimary = colors.onPrimary,
            primaryContainer = colors.primaryContainer,
            onPrimaryContainer = colors.onPrimaryContainer,
            secondary = colors.positive,
            onSecondary = colors.onPositive,
            secondaryContainer = colors.positiveContainer,
            onSecondaryContainer = colors.onPositiveContainer,
            tertiary = colors.warning,
            onTertiary = colors.onWarning,
            tertiaryContainer = colors.warningContainer,
            onTertiaryContainer = colors.onWarningContainer,
            background = colors.surface,
            onBackground = colors.onSurface,
            surface = colors.surface,
            onSurface = colors.onSurface,
            surfaceVariant = colors.surfaceElevated,
            onSurfaceVariant = colors.onSurfaceMuted,
            outline = colors.border,
            error = colors.negative,
            onError = colors.onNegative,
            errorContainer = colors.negativeContainer,
            onErrorContainer = colors.onNegativeContainer
        )
    } else {
        lightColorScheme(
            primary = colors.primary,
            onPrimary = colors.onPrimary,
            primaryContainer = colors.primaryContainer,
            onPrimaryContainer = colors.onPrimaryContainer,
            secondary = colors.positive,
            onSecondary = colors.onPositive,
            secondaryContainer = colors.positiveContainer,
            onSecondaryContainer = colors.onPositiveContainer,
            tertiary = colors.warning,
            onTertiary = colors.onWarning,
            tertiaryContainer = colors.warningContainer,
            onTertiaryContainer = colors.onWarningContainer,
            background = colors.surface,
            onBackground = colors.onSurface,
            surface = colors.surface,
            onSurface = colors.onSurface,
            surfaceVariant = colors.surfaceElevated,
            onSurfaceVariant = colors.onSurfaceMuted,
            outline = colors.border,
            error = colors.negative,
            onError = colors.onNegative,
            errorContainer = colors.negativeContainer,
            onErrorContainer = colors.onNegativeContainer
        )
    }

    val materialTypography = Typography(
        displayLarge = typography.displayLarge,
        headlineLarge = typography.headlineLarge,
        headlineMedium = typography.headlineMedium,
        titleLarge = typography.titleLarge,
        titleMedium = typography.titleMedium,
        bodyMedium = typography.bodyMedium,
        bodySmall = typography.bodySmall,
        labelMedium = typography.labelMedium,
        labelSmall = typography.labelSmall
    )

    val materialShapes = Shapes(
        small = RoundedCornerShape(shapes.sm),
        medium = RoundedCornerShape(shapes.md),
        large = RoundedCornerShape(shapes.card),
        extraLarge = RoundedCornerShape(shapes.cardLarge)
    )

    CompositionLocalProvider(
        LocalRupeeTrackColors provides colors,
        LocalRupeeTrackShapes provides shapes,
        LocalRupeeTrackTypography provides typography
    ) {
        MaterialTheme(
            colorScheme = materialColorScheme,
            typography = materialTypography,
            shapes = materialShapes,
            content = content
        )
    }
}
