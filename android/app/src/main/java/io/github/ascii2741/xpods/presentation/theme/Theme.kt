/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors
    See THIRD_PARTY_NOTICES.md for the original 2025 notice.

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package io.github.ascii2741.xpods.presentation.theme

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// Fixed Material scheme built from the tokens so stock widgets and existing colorScheme reads stay on
// brand. Screens use surfaceContainer as their background, so it maps to the background token.
private fun XpodsColors.toColorScheme(): ColorScheme =
    (if (isDark) darkColorScheme() else lightColorScheme()).copy(
        primary = accentStart,
        onPrimary = onAccent,
        primaryContainer = surfaceHigh, // icon badge: surfaceHigh fill, accentText icon
        onPrimaryContainer = accentText,
        inversePrimary = if (isDark) XpodsLightColors.accentStart else XpodsDarkColors.accentStart, // the other theme's accent
        secondary = accentText,
        onSecondary = onAccent,
        secondaryContainer = surfaceHigh, // tonal button fill
        onSecondaryContainer = accentText,
        tertiary = accentEnd,
        onTertiary = onAccent,
        tertiaryContainer = surfaceTop,
        onTertiaryContainer = text,
        background = background,
        onBackground = text,
        surface = surface,
        onSurface = text,
        surfaceVariant = surfaceHigh,
        onSurfaceVariant = textSecondary,
        surfaceTint = surface, // no tonal-elevation tint: DESIGN has no Material elevation
        inverseSurface = text,
        inverseOnSurface = background,
        error = error,
        onError = onAccent,
        // DESIGN tag tint is 14%; error on it is 5.42:1 dark, 4.93:1 light.
        errorContainer = error.copy(alpha = 0.14f).compositeOver(surface),
        onErrorContainer = error,
        outline = outline,
        outlineVariant = hairline,
        scrim = scrim,
        surfaceBright = surfaceHigh,
        surfaceDim = backgroundDeep,
        surfaceContainerLowest = backgroundDeep,
        surfaceContainerLow = background,
        surfaceContainer = background,
        surfaceContainerHigh = surface, // dialogs: DESIGN "Surface fill"
        surfaceContainerHighest = surfaceTop, // switch/slider tracks: DESIGN surfaceTop
    )

private val XpodsDarkScheme = XpodsDarkColors.toColorScheme()
private val XpodsLightScheme = XpodsLightColors.toColorScheme()

private val XpodsMaterialShapes = Shapes(
    extraSmall = XpodsShapes.chip,
    small = XpodsShapes.badge,
    medium = XpodsShapes.control,
    large = XpodsShapes.tile,
    extraLarge = XpodsShapes.card,
)

/** The Appearance setting; it changes as soon as the preference does, from any screen. */
@Composable
fun rememberThemeMode(): ThemeMode {
    if (LocalInspectionMode.current) return ThemeMode.System
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    var mode by remember(prefs) { mutableStateOf(ThemeMode.fromKey(prefs.getString(PREF_THEME_MODE, null))) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { changed, key ->
            if (key == PREF_THEME_MODE) mode = ThemeMode.fromKey(changed.getString(PREF_THEME_MODE, null))
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return mode
}

@Composable
fun XpodsTheme(
    darkTheme: Boolean = rememberThemeMode().isDark(isSystemInDarkTheme()),
    content: @Composable () -> Unit
) {
    // enableEdgeToEdge picks the bar icon colours from the system mode; they follow the app theme instead.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    CompositionLocalProvider(
        LocalXpodsColors provides if (darkTheme) XpodsDarkColors else XpodsLightColors,
        LocalXpodsType provides XpodsType,
    ) {
        MaterialExpressiveTheme(
            colorScheme = if (darkTheme) XpodsDarkScheme else XpodsLightScheme,
            motionScheme = MotionScheme.standard(),
            shapes = XpodsMaterialShapes,
            typography = XpodsTypography,
            content = content
        )
    }
}
