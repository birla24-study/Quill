package com.yugentech.quill.ui.common.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.yugentech.theme.rememberSmoothBottomScrimBrush as themeRememberSmoothBottomScrimBrush
import com.yugentech.theme.rememberSmoothScrimBrush as themeRememberSmoothScrimBrush
import com.yugentech.theme.smoothScrimBrush as themeSmoothScrimBrush

fun smoothScrimBrush(color: Color, topAlpha: Float = 0.9f, solidUntil: Float = 0f): Brush =
    themeSmoothScrimBrush(color, topAlpha, solidUntil)

@Composable
fun rememberSmoothScrimBrush(color: Color, topAlpha: Float = 0.9f, solidUntil: Float = 0f): Brush =
    themeRememberSmoothScrimBrush(color, topAlpha, solidUntil)

@Composable
fun rememberSmoothBottomScrimBrush(color: Color, bottomAlpha: Float = 0.95f): Brush =
    themeRememberSmoothBottomScrimBrush(color, bottomAlpha)
