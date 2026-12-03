package com.yugentech.quill.ui.tabs.settingsScreen.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yugentech.quill.domain.ai.AiConfigProvider
import com.yugentech.quill.user.datastore.UserDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val userDataStore: UserDataStore,
    aiConfigProvider: AiConfigProvider
) : ViewModel() {

    val hapticsEnabled: Flow<Boolean> = userDataStore.settingsConfiguration.map { it.hapticsEnabled }
    val hasApiKey: Flow<Boolean> = aiConfigProvider.hasApiKey
    val chatModel: Flow<String> = aiConfigProvider.chatModel

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userDataStore.setHapticsEnabled(enabled)
        }
    }
}
