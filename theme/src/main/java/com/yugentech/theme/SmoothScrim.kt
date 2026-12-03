package com.yugentech.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

private const val SCRIM_STEPS = 16

/**
 * Top-bar scrim that fades [color] from [topAlpha] to fully transparent along a smoothstep curve
 * (flat at both ends).
 */
fun smoothScrimBrush(color: Color, topAlpha: Float = 0.9f, solidUntil: Float = 0f): Brush =
    Brush.verticalGradient(
        colorStops = Array(SCRIM_STEPS + 1) { i ->
            val t = i / SCRIM_STEPS.toFloat()
            val f = ((t - solidUntil) / (1f - solidUntil)).coerceIn(0f, 1f)
            val eased = f * f * (3f - 2f * f)
            t to color.copy(alpha = topAlpha * (1f - eased))
        }
    )

@Composable
fun rememberSmoothScrimBrush(color: Color, topAlpha: Float = 0.9f, solidUntil: Float = 0f): Brush =
    remember(color, topAlpha, solidUntil) { smoothScrimBrush(color, topAlpha, solidUntil) }

/**
 * [smoothScrimBrush] upside down: clear at the top, easing to [bottomAlpha] of [color] at the
 * bottom.
 */
@Composable
fun rememberSmoothBottomScrimBrush(color: Color, bottomAlpha: Float = 0.95f): Brush =
    remember(color, bottomAlpha) {
        Brush.verticalGradient(
            colorStops = Array(SCRIM_STEPS + 1) { i ->
                val t = i / SCRIM_STEPS.toFloat()
                val eased = t * t * (3f - 2f * t)
                t to color.copy(alpha = bottomAlpha * eased)
            }
        )
    }
