package com.sift.gallery.ui.theme

import android.animation.ValueAnimator
import android.app.Activity
import androidx.core.graphics.drawable.toDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.sift.gallery.domain.model.ThemeMode

private val SiftLightColors = lightColorScheme(
    primary = SiftLightInk,
    onPrimary = SiftWhite,
    primaryContainer = SiftLightAccent,
    onPrimaryContainer = SiftWhite,
    secondary = SiftLightAccent,
    onSecondary = SiftWhite,
    secondaryContainer = SiftLightSurfaceSoft,
    onSecondaryContainer = SiftLightInk,
    tertiary = SiftKeepGreen,
    onTertiary = SiftWhite,
    background = SiftLightBg,
    onBackground = SiftLightInk,
    surface = SiftLightSurface,
    onSurface = SiftLightInk,
    surfaceVariant = SiftLightSurfaceSoft,
    onSurfaceVariant = SiftLightMuted,
    surfaceContainerLowest = SiftWhite,
    surfaceContainerLow = SiftLightBg,
    surfaceContainer = SiftLightSurface,
    surfaceContainerHigh = SiftLightSurfaceSoft,
    outline = SiftLightMuted,
    outlineVariant = SiftLightBorder,
    error = SiftLightAccent,
    onError = SiftWhite,
    errorContainer = SiftDeleteSoft,
    onErrorContainer = SiftLightInk
)

private val SiftDarkColors = darkColorScheme(
    primary = SiftDarkAccent,
    onPrimary = SiftLightInk,
    primaryContainer = SiftLightAccent,
    onPrimaryContainer = SiftWhite,
    secondary = SiftDarkAccent,
    onSecondary = SiftLightInk,
    secondaryContainer = SiftDarkSurfaceSoft,
    onSecondaryContainer = SiftDarkText,
    tertiary = SiftDarkKeepGreen,
    onTertiary = SiftLightInk,
    background = SiftDarkBg,
    onBackground = SiftDarkText,
    surface = SiftDarkCard,
    onSurface = SiftDarkText,
    surfaceVariant = SiftDarkSurfaceSoft,
    onSurfaceVariant = SiftDarkMuted,
    surfaceContainerLowest = SiftDarkBg,
    surfaceContainerLow = SiftDarkSurface,
    surfaceContainer = SiftDarkCard,
    surfaceContainerHigh = SiftDarkSurfaceSoft,
    outline = SiftDarkControlBorder,
    outlineVariant = SiftDarkBorder,
    error = SiftDarkAccent,
    onError = SiftLightInk,
    errorContainer = SiftDarkDeleteSoft,
    onErrorContainer = SiftDarkText
)

data class SiftExtendedColors(
    val isDark: Boolean,
    val keepColor: Color,
    val keepSoftBg: Color,
    val deleteColor: Color,
    val deleteSoftBg: Color,
    val deleteOnFill: Color,
    val accent: Color,
    val accentText: Color,
    val navBarBackground: Color,
    val navBarBorder: Color,
    val navBarContent: Color,
    val navBarActiveChip: Color,
    val navBarActiveContent: Color,
    val heroCardBackground: Color,
    val heroCardContent: Color,
    val heroCardMuted: Color,
    val surfaceSoft: Color,
    val subtleDivider: Color
)

val LocalSiftColors = staticCompositionLocalOf {
    SiftExtendedColors(
        isDark = false,
        keepColor = SiftKeepGreen,
        keepSoftBg = SiftKeepGreenSoft,
        deleteColor = SiftLightAccent,
        deleteSoftBg = SiftDeleteSoft,
        deleteOnFill = SiftWhite,
        accent = SiftLightAccent,
        accentText = SiftLightAccentText,
        navBarBackground = Color(0xFF1A1918),
        navBarBorder = Color(0xFF2F2D2B),
        navBarContent = Color(0xFFC9C4BE),
        navBarActiveChip = SiftWhite,
        navBarActiveContent = SiftLightInk,
        heroCardBackground = SiftLightSurface,
        heroCardContent = SiftLightInk,
        heroCardMuted = SiftLightMuted,
        surfaceSoft = SiftLightSurfaceSoft,
        subtleDivider = SiftLightBorder
    )
}

val LocalReduceMotion = staticCompositionLocalOf { false }

private val SiftShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun SiftTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    reduceAnimations: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val systemAnimatorsOff = !ValueAnimator.areAnimatorsEnabled()
    val effectiveReduceMotion = reduceAnimations || systemAnimatorsOff

    val targetScheme = if (useDark) SiftDarkColors else SiftLightColors
    val spec = tween<Color>(durationMillis = if (effectiveReduceMotion) 0 else 220)

    val animatedScheme: ColorScheme = targetScheme.copy(
        background = animateColorAsState(targetScheme.background, spec, label = "bg").value,
        onBackground = animateColorAsState(targetScheme.onBackground, spec, label = "onBg").value,
        surface = animateColorAsState(targetScheme.surface, spec, label = "surface").value,
        onSurface = animateColorAsState(targetScheme.onSurface, spec, label = "onSurface").value,
        surfaceVariant = animateColorAsState(targetScheme.surfaceVariant, spec, label = "surfaceVar").value,
        onSurfaceVariant = animateColorAsState(targetScheme.onSurfaceVariant, spec, label = "onSurfaceVar").value,
        primary = animateColorAsState(targetScheme.primary, spec, label = "primary").value,
        onPrimary = animateColorAsState(targetScheme.onPrimary, spec, label = "onPrimary").value,
        outlineVariant = animateColorAsState(targetScheme.outlineVariant, spec, label = "outlineVar").value
    )

    val extended = if (useDark) {
        SiftExtendedColors(
            isDark = true,
            keepColor = SiftDarkKeepGreen,
            keepSoftBg = SiftDarkKeepSoft,
            deleteColor = SiftDarkAccent,
            deleteSoftBg = SiftDarkDeleteSoft,
            deleteOnFill = SiftLightInk,
            accent = SiftDarkAccent,
            accentText = SiftDarkAccent,
            navBarBackground = Color(0xFF1A1A1D),
            navBarBorder = Color(0xFF343339),
            navBarContent = Color(0xFFA9A5A1),
            navBarActiveChip = SiftDarkAccent,
            navBarActiveContent = SiftLightInk,
            heroCardBackground = SiftDarkCard,
            heroCardContent = SiftDarkText,
            heroCardMuted = SiftDarkMuted,
            surfaceSoft = SiftDarkSurfaceSoft,
            subtleDivider = SiftDarkBorder
        )
    } else {
        SiftExtendedColors(
            isDark = false,
            keepColor = SiftKeepGreen,
            keepSoftBg = SiftKeepGreenSoft,
            deleteColor = SiftLightAccent,
            deleteSoftBg = SiftDeleteSoft,
            deleteOnFill = SiftWhite,
            accent = SiftLightAccent,
            accentText = SiftLightAccentText,
            navBarBackground = Color(0xFF1A1918),
            navBarBorder = Color(0xFF2F2D2B),
            navBarContent = Color(0xFFC9C4BE),
            navBarActiveChip = SiftWhite,
            navBarActiveContent = SiftLightInk,
            heroCardBackground = SiftLightSurface,
            heroCardContent = SiftLightInk,
            heroCardMuted = SiftLightMuted,
            surfaceSoft = SiftLightSurfaceSoft,
            subtleDivider = SiftLightBorder
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        val bgArgb = targetScheme.background.toArgb()
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !useDark
            controller.isAppearanceLightNavigationBars = !useDark
            // Keep window/decor background synced with the active SIFT theme
            // so no off-theme white frame ever shows during tab transitions.
            window.setBackgroundDrawable(bgArgb.toDrawable())
            window.decorView.setBackgroundColor(bgArgb)
        }
    }

    CompositionLocalProvider(
        LocalSiftColors provides extended,
        LocalReduceMotion provides effectiveReduceMotion
    ) {
        MaterialTheme(
            colorScheme = animatedScheme,
            typography = SiftTypography,
            shapes = SiftShapes,
            content = content
        )
    }
}
