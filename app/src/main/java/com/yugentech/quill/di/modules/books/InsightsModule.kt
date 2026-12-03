package com.yugentech.quill.di.modules.books

import com.yugentech.quill.insights.repository.InsightsRepository
import com.yugentech.quill.insights.repository.InsightsRepositoryImpl
import com.yugentech.quill.insights.viewmodel.InsightsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

// The reading insights: stats from the library and reading sessions
val insightsModule = module {

    single<InsightsRepository> {
        InsightsRepositoryImpl(
            bookDao = get(),
            readingSessionDao = get(),
            highlightDao = get()
        )
    }

    viewModel {
        InsightsViewModel(
            insightsRepository = get()
        )
    }
}