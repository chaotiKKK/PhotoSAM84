package com.photosam84.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp

/** Several accessible mint / turquoise design systems. All foreground/background pairs reach WCAG AA contrast. */
enum class TealThemeId(val labelRes: Int) {
    MINZE(com.photosam84.app.R.string.theme_minze),
    TUERKIS(com.photosam84.app.R.string.theme_turquoise),
    AQUA(com.photosam84.app.R.string.theme_aqua),
    PETROL(com.photosam84.app.R.string.theme_petrol)
}

private class Palette(
    val primary: Long, val onPrimary: Long, val primaryContainer: Long, val onPrimaryContainer: Long,
    val secondary: Long, val onSecondary: Long, val secondaryContainer: Long, val onSecondaryContainer: Long,
    val tertiary: Long, val onTertiary: Long, val tertiaryContainer: Long, val onTertiaryContainer: Long,
    val background: Long, val onBackground: Long, val surface: Long, val onSurface: Long,
    val surfaceVariant: Long, val onSurfaceVariant: Long, val outline: Long, val outlineVariant: Long,
    val surfaceContainer: Long, val surfaceContainerLow: Long, val surfaceContainerHigh: Long, val surfaceContainerHighest: Long,
    val inverseSurface: Long, val inverseOnSurface: Long, val inversePrimary: Long
)

private val MintLight = Palette(
    primary = 0xFF006B5A, onPrimary = 0xFFFFFFFF, primaryContainer = 0xFF9FF2E0, onPrimaryContainer = 0xFF00201B,
    secondary = 0xFF4A635D, onSecondary = 0xFFFFFFFF, secondaryContainer = 0xFFCCE8E1, onSecondaryContainer = 0xFF06201B,
    tertiary = 0xFF3E6374, onTertiary = 0xFFFFFFFF, tertiaryContainer = 0xFFC2E8FB, onTertiaryContainer = 0xFF001F2B,
    background = 0xFFF5FBF8, onBackground = 0xFF171D1B, surface = 0xFFF5FBF8, onSurface = 0xFF171D1B,
    surfaceVariant = 0xFFDAE5E0, onSurfaceVariant = 0xFF3F4946, outline = 0xFF5F6965, outlineVariant = 0xFFBEC9C4,
    surfaceContainer = 0xFFE9EFEC, surfaceContainerLow = 0xFFEFF5F2, surfaceContainerHigh = 0xFFE3E9E6, surfaceContainerHighest = 0xFFDDE4E0,
    inverseSurface = 0xFF2B3230, inverseOnSurface = 0xFFECF2EF, inversePrimary = 0xFF82D5C5
)
private val MintDark = Palette(
    primary = 0xFF82D5C5, onPrimary = 0xFF00382E, primaryContainer = 0xFF005144, onPrimaryContainer = 0xFF9FF2E0,
    secondary = 0xFFB1CCC5, onSecondary = 0xFF1C3530, secondaryContainer = 0xFF334B46, onSecondaryContainer = 0xFFCCE8E1,
    tertiary = 0xFFA6CCDF, onTertiary = 0xFF063543, tertiaryContainer = 0xFF244C5C, onTertiaryContainer = 0xFFC2E8FB,
    background = 0xFF0E1513, onBackground = 0xFFDDE4E0, surface = 0xFF0E1513, onSurface = 0xFFDDE4E0,
    surfaceVariant = 0xFF33403C, onSurfaceVariant = 0xFFBEC9C4, outline = 0xFF889390, outlineVariant = 0xFF3F4946,
    surfaceContainer = 0xFF1A211F, surfaceContainerLow = 0xFF161D1B, surfaceContainerHigh = 0xFF242B29, surfaceContainerHighest = 0xFF2F3634,
    inverseSurface = 0xFFDDE4E0, inverseOnSurface = 0xFF2B3230, inversePrimary = 0xFF006B5A
)

private val TurkisLight = Palette(
    primary = 0xFF00677A, onPrimary = 0xFFFFFFFF, primaryContainer = 0xFFA8EDFA, onPrimaryContainer = 0xFF001F26,
    secondary = 0xFF4B6269, onSecondary = 0xFFFFFFFF, secondaryContainer = 0xFFCDE7EE, onSecondaryContainer = 0xFF061F25,
    tertiary = 0xFF5A5D7E, onTertiary = 0xFFFFFFFF, tertiaryContainer = 0xFFDFE0FF, onTertiaryContainer = 0xFF171A37,
    background = 0xFFF4FAFC, onBackground = 0xFF161D1F, surface = 0xFFF4FAFC, onSurface = 0xFF161D1F,
    surfaceVariant = 0xFFD7E4E8, onSurfaceVariant = 0xFF3B484C, outline = 0xFF5B686C, outlineVariant = 0xFFBCC9CD,
    surfaceContainer = 0xFFE8EFF1, surfaceContainerLow = 0xFFEEF5F7, surfaceContainerHigh = 0xFFE2E9EB, surfaceContainerHighest = 0xFFDCE3E6,
    inverseSurface = 0xFF2A3234, inverseOnSurface = 0xFFEBF2F4, inversePrimary = 0xFF5AD5EC
)
private val TurkisDark = Palette(
    primary = 0xFF58D6EE, onPrimary = 0xFF003640, primaryContainer = 0xFF004E5C, onPrimaryContainer = 0xFFA8EDFA,
    secondary = 0xFFB2CBD2, onSecondary = 0xFF1C343A, secondaryContainer = 0xFF334A51, onSecondaryContainer = 0xFFCDE7EE,
    tertiary = 0xFFC1C3EB, onTertiary = 0xFF2C2F4C, tertiaryContainer = 0xFF434665, onTertiaryContainer = 0xFFDFE0FF,
    background = 0xFF0E1416, onBackground = 0xFFDCE3E5, surface = 0xFF0E1416, onSurface = 0xFFDCE3E5,
    surfaceVariant = 0xFF2F3A3E, onSurfaceVariant = 0xFFBCC9CD, outline = 0xFF869397, outlineVariant = 0xFF3B484C,
    surfaceContainer = 0xFF1A2022, surfaceContainerLow = 0xFF151C1E, surfaceContainerHigh = 0xFF232B2D, surfaceContainerHighest = 0xFF2D3639,
    inverseSurface = 0xFFDCE3E5, inverseOnSurface = 0xFF2A3234, inversePrimary = 0xFF00677A
)

private val AquaLight = Palette(
    primary = 0xFF005C8F, onPrimary = 0xFFFFFFFF, primaryContainer = 0xFFC4E7FF, onPrimaryContainer = 0xFF001D32,
    secondary = 0xFF4E616E, onSecondary = 0xFFFFFFFF, secondaryContainer = 0xFFCFE6F5, onSecondaryContainer = 0xFF071E2B,
    tertiary = 0xFF4B5F7E, onTertiary = 0xFFFFFFFF, tertiaryContainer = 0xFFD5E6FF, onTertiaryContainer = 0xFF061C36,
    background = 0xFFF6FAFE, onBackground = 0xFF171C20, surface = 0xFFF6FAFE, onSurface = 0xFF171C20,
    surfaceVariant = 0xFFD9E4EC, onSurfaceVariant = 0xFF3E4850, outline = 0xFF5D6871, outlineVariant = 0xFFBEC8D0,
    surfaceContainer = 0xFFEAF1F7, surfaceContainerLow = 0xFFF0F6FB, surfaceContainerHigh = 0xFFE4ECF2, surfaceContainerHighest = 0xFFDEE7ED,
    inverseSurface = 0xFF2B3135, inverseOnSurface = 0xFFEDF1F5, inversePrimary = 0xFF92CDFA
)
private val AquaDark = Palette(
    primary = 0xFF8BCDFA, onPrimary = 0xFF00344F, primaryContainer = 0xFF004B70, onPrimaryContainer = 0xFFC4E7FF,
    secondary = 0xFFB6C9D7, onSecondary = 0xFF22323E, secondaryContainer = 0xFF384955, onSecondaryContainer = 0xFFCFE6F5,
    tertiary = 0xFFB4C7EA, onTertiary = 0xFF1B314C, tertiaryContainer = 0xFF344863, onTertiaryContainer = 0xFFD5E6FF,
    background = 0xFF0E1317, onBackground = 0xFFDEE3E8, surface = 0xFF0E1317, onSurface = 0xFFDEE3E8,
    surfaceVariant = 0xFF323C44, onSurfaceVariant = 0xFFBEC8D0, outline = 0xFF88929B, outlineVariant = 0xFF3E4850,
    surfaceContainer = 0xFF1A1F24, surfaceContainerLow = 0xFF151B1F, surfaceContainerHigh = 0xFF242A2F, surfaceContainerHighest = 0xFF2E353B,
    inverseSurface = 0xFFDEE3E8, inverseOnSurface = 0xFF2B3135, inversePrimary = 0xFF005C8F
)

private val PetrolLight = Palette(
    primary = 0xFF1A5F6A, onPrimary = 0xFFFFFFFF, primaryContainer = 0xFFB2ECF5, onPrimaryContainer = 0xFF001F24,
    secondary = 0xFF4A6368, onSecondary = 0xFFFFFFFF, secondaryContainer = 0xFFCCE8ED, onSecondaryContainer = 0xFF051F23,
    tertiary = 0xFF565E7D, onTertiary = 0xFFFFFFFF, tertiaryContainer = 0xFFDCE1FF, onTertiaryContainer = 0xFF131A37,
    background = 0xFFF5FBFC, onBackground = 0xFF161D1F, surface = 0xFFF5FBFC, onSurface = 0xFF161D1F,
    surfaceVariant = 0xFFD6E5E8, onSurfaceVariant = 0xFF3B484C, outline = 0xFF5B686C, outlineVariant = 0xFFBAC9CD,
    surfaceContainer = 0xFFE9F0F2, surfaceContainerLow = 0xFFEFF6F8, surfaceContainerHigh = 0xFFE3EAEC, surfaceContainerHighest = 0xFFDDE4E6,
    inverseSurface = 0xFF2A3234, inverseOnSurface = 0xFFECF2F4, inversePrimary = 0xFF7AD4E3
)
private val PetrolDark = Palette(
    primary = 0xFF7AD4E3, onPrimary = 0xFF00363E, primaryContainer = 0xFF004E58, onPrimaryContainer = 0xFFB2ECF5,
    secondary = 0xFFB1CBD0, onSecondary = 0xFF1C3439, secondaryContainer = 0xFF334A4F, onSecondaryContainer = 0xFFCCE8ED,
    tertiary = 0xFFBCC5EA, onTertiary = 0xFF28304D, tertiaryContainer = 0xFF3F4765, onTertiaryContainer = 0xFFDCE1FF,
    background = 0xFF0E1416, onBackground = 0xFFDCE3E5, surface = 0xFF0E1416, onSurface = 0xFFDCE3E5,
    surfaceVariant = 0xFF314047, onSurfaceVariant = 0xFFBAC9CD, outline = 0xFF859297, outlineVariant = 0xFF3B484C,
    surfaceContainer = 0xFF1A2022, surfaceContainerLow = 0xFF151C1E, surfaceContainerHigh = 0xFF232B2D, surfaceContainerHighest = 0xFF2D3639,
    inverseSurface = 0xFFDCE3E5, inverseOnSurface = 0xFF2A3234, inversePrimary = 0xFF1A5F6A
)

private fun Palette.toScheme(dark: Boolean): ColorScheme {
    fun c(v: Long) = Color(v)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = c(primary), onPrimary = c(onPrimary), primaryContainer = c(primaryContainer), onPrimaryContainer = c(onPrimaryContainer),
        secondary = c(secondary), onSecondary = c(onSecondary), secondaryContainer = c(secondaryContainer), onSecondaryContainer = c(onSecondaryContainer),
        tertiary = c(tertiary), onTertiary = c(onTertiary), tertiaryContainer = c(tertiaryContainer), onTertiaryContainer = c(onTertiaryContainer),
        background = c(background), onBackground = c(onBackground), surface = c(surface), onSurface = c(onSurface),
        surfaceVariant = c(surfaceVariant), onSurfaceVariant = c(onSurfaceVariant), outline = c(outline), outlineVariant = c(outlineVariant),
        surfaceContainer = c(surfaceContainer), surfaceContainerLow = c(surfaceContainerLow), surfaceContainerHigh = c(surfaceContainerHigh),
        surfaceContainerHighest = c(surfaceContainerHighest), surfaceContainerLowest = c(if (dark) 0xFF090F11 else 0xFFFFFFFF),
        inverseSurface = c(inverseSurface), inverseOnSurface = c(inverseOnSurface), inversePrimary = c(inversePrimary),
        error = c(if (dark) 0xFFFFB4AB else 0xFFB3261E), onError = c(if (dark) 0xFF690005 else 0xFFFFFFFF),
        errorContainer = c(if (dark) 0xFF93000A else 0xFFF9DEDC), onErrorContainer = c(if (dark) 0xFFFFDAD6 else 0xFF410002),
        scrim = Color(0xFF000000), surfaceTint = c(primary)
    )
}

fun buildColorScheme(themeId: Int, dark: Boolean): ColorScheme {
    val p = when (themeId) {
        0 -> if (dark) MintDark else MintLight
        1 -> if (dark) TurkisDark else TurkisLight
        2 -> if (dark) AquaDark else AquaLight
        else -> if (dark) PetrolDark else PetrolLight
    }
    return p.toScheme(dark)
}

private val AppTypography = Typography(
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.5.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.25.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp)
)

@Composable
fun PhotoSamTheme(
    themeId: Int,
    darkMode: Int, // 0 auto, 1 light, 2 dark
    dynamicColor: Boolean,
    largeText: Boolean,
    content: @Composable () -> Unit
) {
    val dark = when (darkMode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val scheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else buildColorScheme(themeId, dark)

    val density = LocalDensity.current
    val scale = if (largeText) 1.25f else 1f
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * scale)) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}
