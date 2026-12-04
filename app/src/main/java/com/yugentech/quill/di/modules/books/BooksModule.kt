package com.yugentech.quill.di.modules.books

import com.yugentech.quill.library.repository.LibraryRepository
import com.yugentech.quill.library.repository.LibraryRepositoryImpl
import com.yugentech.quill.library.viewmodel.LibraryViewModel
import com.yugentech.quill.ui.tabs.libraryScreen.allBooks.viewmodel.SeeAllViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val booksModule = module {

    single<LibraryRepository> {
        LibraryRepositoryImpl(
            context = androidContext(),
            bookDao = get()
        )
    }

    viewModel {
        LibraryViewModel(
            libraryRepository = get(),
            categoryRepository = get()
        )
    }

    viewModel { (categoryName: String) ->
        SeeAllViewModel(
            categoryName = categoryName,
            libraryRepository = get()
        )
    }
}