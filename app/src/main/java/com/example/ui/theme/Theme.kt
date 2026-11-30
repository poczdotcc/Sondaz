package com.example.ui.theme

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class SondazThemeMode(val label: String) {
    SYSTEM("Phone Default"),
    LIGHT("Light"),
    DARK("Dark")
}

object ThemePreferenceStore {
    private const val PREFS_NAME = "sondaz_ui_prefs"
    private const val KEY_THEME_MODE = "theme_mode"

    fun load(context: Context): SondazThemeMode {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_THEME_MODE, SondazThemeMode.SYSTEM.name)
        return SondazThemeMode.entries.firstOrNull { it.name == raw } ?: SondazThemeMode.SYSTEM
    }

    fun save(context: Context, mode: SondazThemeMode) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.name)
            .apply()
    }
}

data class SondazExtendedColors(
    val isDark: Boolean,
    val cardBorder: Color,
    val subtleBorder: Color,
    val polledCardSurface: Color,
    val optionUnselectedSurface: Color,
    val accentChipBg: Color,
    val accentChipContent: Color,
    val secondaryActionBg: Color,
    val secondaryActionContent: Color
)

val LocalSondazColors = staticCompositionLocalOf {
    SondazExtendedColors(
        isDark = false,
        cardBorder = DsaBlack,
        subtleBorder = DsaBlackTint4,
        polledCardSurface = DsaBlushSurface,
        optionUnselectedSurface = DsaSurfaceSubtle,
        accentChipBg = DsaRedTint4,
        accentChipContent = DsaBlack,
        secondaryActionBg = DsaBlack,
        secondaryActionContent = DsaWhite
    )
}

private val SondazLightColorScheme = lightColorScheme(
    primary = DsaRed,
    onPrimary = DsaWhite,
    primaryContainer = DsaRedTint4,
    onPrimaryContainer = DsaBlack,
    secondary = DsaBlack,
    onSecondary = DsaWhite,
    secondaryContainer = DsaSurfaceSubtle,
    onSecondaryContainer = DsaBlack,
    tertiary = DsaRedTint1,
    onTertiary = DsaWhite,
    tertiaryContainer = DsaBlushSurface,
    onTertiaryContainer = DsaBlack,
    background = DsaPaper,
    onBackground = DsaBlack,
    surface = DsaWhite,
    onSurface = DsaBlack,
    surfaceVariant = DsaSurfaceSubtle,
    onSurfaceVariant = DsaBlackTint2,
    outline = DsaBlackTint4,
    outlineVariant = DsaRedTint4,
    error = DsaRedDark,
    onError = DsaWhite,
    errorContainer = DsaRedTint4,
    onErrorContainer = DsaBlack
)

private val SondazDarkColorScheme = darkColorScheme(
    primary = DsaRed,
    onPrimary = DsaWhite,
    primaryContainer = DsaRedDark,
    onPrimaryContainer = DsaWhite,
    secondary = DsaWhite,
    onSecondary = DsaBlack,
    secondaryContainer = DsaBlackTint1,
    onSecondaryContainer = DsaWhite,
    tertiary = DsaRedTint2,
    onTertiary = DsaBlack,
    tertiaryContainer = DsaDarkBlushSurface,
    onTertiaryContainer = DsaRedTint4,
    background = DsaDarkCanvas,
    onBackground = DsaWhite,
    surface = DsaDarkSurface,
    onSurface = DsaWhite,
    surfaceVariant = DsaDarkElevated,
    onSurfaceVariant = DsaBlackTint4,
    outline = DsaBlackTint2,
    outlineVariant = DsaBlackTint1,
    error = DsaRedTint1,
    onError = DsaBlack,
    errorContainer = DsaDarkBlushSurface,
    onErrorContainer = DsaRedTint4
)

private val LightExtendedColors = SondazExtendedColors(
    isDark = false,
    cardBorder = DsaBlack,
    subtleBorder = DsaBlackTint4,
    polledCardSurface = DsaBlushSurface,
    optionUnselectedSurface = DsaSurfaceSubtle,
    accentChipBg = DsaRedTint4,
    accentChipContent = DsaBlack,
    secondaryActionBg = DsaBlack,
    secondaryActionContent = DsaWhite
)

private val DarkExtendedColors = SondazExtendedColors(
    isDark = true,
    cardBorder = DsaBlackTint2,
    subtleBorder = DsaBlackTint1,
    polledCardSurface = DsaDarkBlushSurface,
    optionUnselectedSurface = DsaDarkElevated,
    accentChipBg = DsaDarkBlushSurface,
    accentChipContent = DsaRedTint4,
    secondaryActionBg = DsaBlackTint1,
    secondaryActionContent = DsaWhite
)

private val SondazShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun SondazTheme(
    themeMode: SondazThemeMode = SondazThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDarkTheme = when (themeMode) {
        SondazThemeMode.SYSTEM -> systemDark
        SondazThemeMode.LIGHT -> false
        SondazThemeMode.DARK -> true
    }

    val colorScheme = if (useDarkTheme) SondazDarkColorScheme else SondazLightColorScheme
    val extendedColors = if (useDarkTheme) DarkExtendedColors else LightExtendedColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDarkTheme
                controller.isAppearanceLightNavigationBars = !useDarkTheme
            }
        }
    }

    CompositionLocalProvider(LocalSondazColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = SondazShapes,
            content = content
        )
    }
}
