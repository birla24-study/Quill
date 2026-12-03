package com.yugentech.quill.di.modules.config

import com.yugentech.quill.ui.config.ai.viewmodel.AiSetupViewModel
import com.yugentech.quill.ui.tabs.settingsScreen.viewmodel.SettingsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val settingsModule = module {
    viewModel {
        SettingsViewModel(
            userDataStore = get(),
            aiConfigProvider = get()
        )
    }
    viewModel {
        AiSetupViewModel(
            aiSettingsDataStore = get(),
            geminiApiClient = get()
        )
    }
}
