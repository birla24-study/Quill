package com.yugentech.quill.reader.settings.model

import com.yugentech.quill.reader.sound.model.BackgroundSound
import org.readium.r2.navigator.epub.EpubPreferences

enum class ImageTone {
    NONE,
    GRAYSCALE,
    INVERT_DARK,
    BOTH
}

data class ReaderSettings(
    val epub: EpubPreferences,
    val volumeNavigation: Boolean = false,
    val nightLight: Boolean = false,
    val autoPlaySound: Boolean = false,
    val lastSelectedSound: BackgroundSound = BackgroundSound.RAIN,
    val soundEnabled: Boolean = true,
    val imageTone: ImageTone = ImageTone.NONE,
    val imageSizePercent: Int = 100,
    val imageBorderRadiusDp: Int = 0
)