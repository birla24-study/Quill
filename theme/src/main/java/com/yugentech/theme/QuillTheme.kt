package com.yugentech.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.yugentech.theme.builder.getColorScheme
import com.yugentech.theme.builder.getFontFamily
import com.yugentech.theme.builder.getTypography
import com.yugentech.theme.models.ThemeConfiguration
import com.yugentech.theme.models.ThemeMode
import com.yugentech.theme.tokens.LocalDesignTokens
import com.yugentech.theme.tokens.TokensCompact
import com.yugentech.theme.tokens.dimensions.CornerTokens

val LocalBlurEnabled = staticCompositionLocalOf { true }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun QuillTheme(
    themeConfiguration: ThemeConfiguration,
    hapticsEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = getColorScheme(themeConfiguration = themeConfiguration)
    // AMOLED only applies in dark mode, so it's showing only when both hold (see SheetTheme)
    val isDark = when (themeConfiguration.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val amoledActive = isDark && themeConfiguration.isAmoledMode
    val blurEnabled = !themeConfiguration.disableBlur

    val currentTypography = remember(themeConfiguration.appFont) {
        getTypography(getFontFamily(themeConfiguration.appFont))
    }

    val tokens = remember(themeConfiguration.cornerRadiusDp) {
        val baseLarge = 24f
        val scale = themeConfiguration.cornerRadiusDp.coerceIn(0, 36) / baseLarge
        TokensCompact.copy(
            corners = CornerTokens(
                small = (8f * scale).dp,
                smallMedium = (12f * scale).dp,
                medium = (16f * scale).dp,
                large = themeConfiguration.cornerRadiusDp.coerceIn(0, 36).dp,
                extraLarge = (30f * scale).dp,
                pill = TokensCompact.corners.pill
            )
        )
    }

    val shapes = remember(tokens.corners) {
        Shapes(
            extraSmall = RoundedCornerShape(tokens.corners.small),
            small = RoundedCornerShape(tokens.corners.smallMedium),
            medium = RoundedCornerShape(tokens.corners.medium),
            large = RoundedCornerShape(tokens.corners.large),
            extraLarge = RoundedCornerShape(tokens.corners.extraLarge)
        )
    }

    // Provide the tokens, haptics and theme data to the entire UI tree
    CompositionLocalProvider(
        LocalDesignTokens provides tokens,
        LocalHapticFeedback provides rememberGatedHaptics(hapticsEnabled),
        LocalAmoledActive provides amoledActive,
        LocalBlurEnabled provides blurEnabled
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = shapes,
            typography = currentTypography,
            content = content,
            motionScheme = MotionScheme.expressive()
        )
    }
}
