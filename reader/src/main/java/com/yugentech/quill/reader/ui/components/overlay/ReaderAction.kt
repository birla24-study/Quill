package com.yugentech.quill.reader.ui.components.overlay

sealed interface ReaderAction {
    data object OnBackClick : ReaderAction
    data object OnSettingsClick : ReaderAction
    data object OnTocClick : ReaderAction
    data object OnSoundClick : ReaderAction
    data object OnScrubStart : ReaderAction
    data object OnScrubEnd : ReaderAction
    data object OnSoundQuickToggle : ReaderAction
    data class OnSeek(val progress: Float) : ReaderAction
    data class OnBrightnessInteraction(val isInteracting: Boolean) : ReaderAction
}