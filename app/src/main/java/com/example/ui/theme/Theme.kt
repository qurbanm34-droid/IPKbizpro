package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val LocalIsDarkTheme = staticCompositionLocalOf { false }

data class AppDisplayMetrics(
    val densityMode: String = "COMPACT",
    val fontScale: Float = 1.0f,
    val searchBarHeightDp: Float = 40f,
    val searchBarIconDp: Float = 18f,
    val searchBarTextSp: Float = 12.5f,
    val searchBarHorizontalPaddingDp: Float = 12f,
    val searchBarVerticalPaddingDp: Float = 5f,
    val screenPaddingDp: Float = 12f,
    val cardPaddingDp: Float = 12f,
    val itemSpacingDp: Float = 10f
)

fun computeAppDisplayMetrics(
    fontScale: Float,
    displayDensity: String
): AppDisplayMetrics {
    val clampedScale = fontScale.coerceIn(0.85f, 1.35f)
    val densityMode = displayDensity.uppercase().let {
        if (it == "MEDIUM" || it == "LARGE") it else "COMPACT"
    }
    val densityFactor = when (densityMode) {
        "LARGE" -> 1.14f
        "MEDIUM" -> 1.06f
        else -> 1.0f
    }
    val searchBarHeight = (40f * densityFactor * clampedScale).coerceIn(36f, 60f)
    val searchBarIcon = (18f * densityFactor * clampedScale).coerceIn(16f, 26f)
    val searchBarText = (12.5f * densityFactor * clampedScale).coerceIn(11f, 17.5f)
    val searchVertPad = when (densityMode) {
        "LARGE" -> 7f
        "MEDIUM" -> 5.5f
        else -> 4f
    }
    val screenPad = when (densityMode) {
        "LARGE" -> 16f
        "MEDIUM" -> 14f
        else -> 12f
    }
    val cardPad = when (densityMode) {
        "LARGE" -> 15f
        "MEDIUM" -> 13f
        else -> 11f
    }
    val itemGap = when (densityMode) {
        "LARGE" -> 13f
        "MEDIUM" -> 11f
        else -> 8f
    }
    return AppDisplayMetrics(
        densityMode = densityMode,
        fontScale = clampedScale,
        searchBarHeightDp = searchBarHeight,
        searchBarIconDp = searchBarIcon,
        searchBarTextSp = searchBarText,
        searchBarHorizontalPaddingDp = 12f,
        searchBarVerticalPaddingDp = searchVertPad,
        screenPaddingDp = screenPad,
        cardPaddingDp = cardPad,
        itemSpacingDp = itemGap
    )
}

val LocalAppDisplayMetrics = staticCompositionLocalOf { computeAppDisplayMetrics(1.0f, "COMPACT") }

@Composable
fun adaptiveBrandAccent(): Color {
    return if (LocalIsDarkTheme.current) BrandGoldDark else NavyPrimary
}

@Composable
fun adaptiveBrandBorder(): Color {
    return if (LocalIsDarkTheme.current) BrandGoldDark else NavyPrimary.copy(alpha = 0.25f)
}

@Composable
fun adaptiveBrandContainer(): Color {
    return if (LocalIsDarkTheme.current) BrandGoldContainerDark else NavyPrimaryContainer
}

@Composable
fun adaptiveSuccessText(): Color {
    return if (LocalIsDarkTheme.current) EmeraldDarkText else EmeraldOnContainer
}

@Composable
fun adaptiveSuccessContainer(): Color {
    return if (LocalIsDarkTheme.current) EmeraldDarkContainer else EmeraldContainer
}

@Composable
fun adaptiveWarningText(): Color {
    return if (LocalIsDarkTheme.current) AmberDarkText else AmberWarning
}

@Composable
fun adaptiveWarningContainer(): Color {
    return if (LocalIsDarkTheme.current) AmberDarkContainer else AmberContainer
}

@Composable
fun adaptiveDangerText(): Color {
    return if (LocalIsDarkTheme.current) CrimsonDarkText else CrimsonLoss
}

@Composable
fun adaptiveDangerContainer(): Color {
    return if (LocalIsDarkTheme.current) CrimsonDarkContainer else CrimsonContainer
}

@Composable
fun adaptiveSecondaryText(): Color {
    return if (LocalIsDarkTheme.current) DarkTextSecondary else SlateTextSecondary
}

@Composable
fun MyApplicationTheme(
    themeConfig: AppThemeConfig = AppThemeConfig(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeConfig.darkThemeMode) {
        "LIGHT" -> false
        "DARK" -> true
        else -> isSystemInDarkTheme()
    }

    val primary = Color(themeConfig.activePrimaryColor)
    val secondary = Color(themeConfig.activeSecondaryColor)

    val lightScheme = lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = primary.copy(alpha = 0.15f),
        onPrimaryContainer = primary,
        secondary = secondary,
        onSecondary = Color.White,
        secondaryContainer = secondary.copy(alpha = 0.15f),
        onSecondaryContainer = secondary,
        error = CrimsonLoss,
        onError = Color.White,
        errorContainer = CrimsonContainer,
        onErrorContainer = CrimsonOnContainer,
        background = SlateBackground,
        surface = SlateSurface,
        onBackground = SlateTextPrimary,
        onSurface = SlateTextPrimary,
        surfaceVariant = Color(0xFFF1F5F9),
        onSurfaceVariant = SlateTextSecondary,
        outline = SlateBorder
    )

    // In dark mode, replace dark Navy primary with high-contrast BrandGoldDark (#FACC15) so text/icons/borders shine cleanly
    val darkEffectivePrimary = if (primary == NavyPrimary) BrandGoldDark else primary
    val darkOnPrimary = if (darkEffectivePrimary == BrandGoldDark) Color(0xFF0F172A) else Color.White

    val darkScheme = darkColorScheme(
        primary = darkEffectivePrimary,
        onPrimary = darkOnPrimary,
        primaryContainer = if (primary == NavyPrimary) BrandGoldContainerDark else primary.copy(alpha = 0.28f),
        onPrimaryContainer = if (primary == NavyPrimary) BrandGoldSoft else Color(0xFFDBEAFE),
        secondary = if (secondary == EmeraldProfit) EmeraldDarkText else secondary,
        onSecondary = Color(0xFF0F172A),
        secondaryContainer = EmeraldDarkContainer,
        onSecondaryContainer = Color(0xFFD1FAE5),
        error = CrimsonDarkText,
        onError = Color(0xFF0F172A),
        errorContainer = CrimsonDarkContainer,
        onErrorContainer = Color(0xFFFECACA),
        background = DarkBackground,
        surface = DarkSurface,
        onBackground = DarkTextPrimary,
        onSurface = DarkTextPrimary,
        surfaceVariant = DarkSurfaceElevated,
        onSurfaceVariant = DarkTextSecondary,
        outline = BrandGoldDark.copy(alpha = 0.45f)
    )

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkScheme
        else -> lightScheme
    }

    val typography = createAppTypography(
        fontStyle = themeConfig.fontStyle,
        fontScale = themeConfig.fontScale
    )
    val displayMetrics = computeAppDisplayMetrics(
        fontScale = themeConfig.fontScale,
        displayDensity = themeConfig.displayDensity
    )

    CompositionLocalProvider(
        LocalIsDarkTheme provides darkTheme,
        LocalAppDisplayMetrics provides displayMetrics
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}
