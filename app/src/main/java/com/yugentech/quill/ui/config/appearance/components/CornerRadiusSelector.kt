package com.yugentech.quill.ui.config.appearance.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RoundedCorner
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yugentech.quill.R
import com.yugentech.quill.theme.viewmodel.ThemeViewModel
import com.yugentech.quill.ui.common.components.SectionHeader
import com.yugentech.theme.tokens.corners
import com.yugentech.theme.tokens.spacing
import kotlin.math.roundToInt

private const val DEFAULT_CORNER_RADIUS_DP = 24

@Composable
fun CornerRadiusSelector(
    modifier: Modifier = Modifier,
    viewModel: ThemeViewModel
) {
    val themeConfig by viewModel.themeConfiguration.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val cornerDp = themeConfig.cornerRadiusDp

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            icon = Icons.Default.RoundedCorner,
            title = stringResource(R.string.corner_radius_title)
        )

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(MaterialTheme.corners.large),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(MaterialTheme.spacing.m)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.corner_radius_label),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.s),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (cornerDp != DEFAULT_CORNER_RADIUS_DP) {
                            Text(
                                text = stringResource(R.string.corner_radius_reset),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(MaterialTheme.corners.small))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                        viewModel.setCornerRadius(DEFAULT_CORNER_RADIUS_DP)
                                    }
                                    .padding(
                                        horizontal = MaterialTheme.spacing.s,
                                        vertical = MaterialTheme.spacing.xs
                                    )
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(MaterialTheme.corners.small))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(
                                    horizontal = MaterialTheme.spacing.sm,
                                    vertical = MaterialTheme.spacing.xs
                                )
                        ) {
                            Text(
                                text = stringResource(R.string.corner_radius_value_dp, cornerDp),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(MaterialTheme.spacing.s))

                Slider(
                    value = cornerDp.toFloat(),
                    onValueChange = { rawValue ->
                        val stepped = rawValue.roundToInt().coerceIn(0, 36)
                        if (stepped != cornerDp) {
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            viewModel.setCornerRadius(stepped)
                        }
                    },
                    valueRange = 0f..36f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
