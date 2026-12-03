package com.yugentech.quill.ui.config.appearance.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BlurOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yugentech.quill.R
import com.yugentech.quill.theme.viewmodel.ThemeViewModel
import com.yugentech.quill.ui.tabs.settingsScreen.components.SettingsSwitchItem

@Composable
fun BlurEffectSelector(
    viewModel: ThemeViewModel
) {
    val themeConfig by viewModel.themeConfiguration.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current

    fun toggle(disable: Boolean) {
        haptic.performHapticFeedback(
            if (disable) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
        )
        viewModel.setDisableBlur(disable)
    }

    SettingsSwitchItem(
        title = stringResource(R.string.disable_blur_title),
        subtitle = stringResource(R.string.disable_blur_subtitle),
        checked = themeConfig.disableBlur,
        checkedIcon = Icons.Default.BlurOff,
        index = 0,
        totalCount = 1,
        onCheckedChange = ::toggle,
        onClick = { toggle(!themeConfig.disableBlur) }
    )
}
