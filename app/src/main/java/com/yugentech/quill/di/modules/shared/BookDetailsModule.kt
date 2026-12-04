package com.yugentech.quill.di.modules.shared

import com.yugentech.quill.bookDetails.repository.BookDetailsRepository
import com.yugentech.quill.bookDetails.repository.BookDetailsRepositoryImpl
import com.yugentech.quill.bookDetails.viewmodel.BookDetailsViewModel
import com.yugentech.quill.ui.book.highlights.viewmodel.HighlightsViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val bookDetailsModule = module {

    single<BookDetailsRepository> {
        BookDetailsRepositoryImpl(
            context = androidContext(),
            categoryDao = get(),
            bookDao = get(),
            workManager = get(),
            userDataStore = get()
        )
    }

    viewModel {
        BookDetailsViewModel(
            repository = get(),
            savedStateHandle = get(),
            maintenanceMonitor = get()
        )
    }

    viewModel {
        HighlightsViewModel(
            repository = get()
        )
    }
}