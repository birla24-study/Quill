package com.yugentech.quill.di.modules.access

import com.yugentech.quill.auth.guest.GuestBackupManager
import com.yugentech.quill.auth.guest.GuestBackupViewModel
import com.yugentech.quill.user.datastore.UserDataStore
import com.yugentech.quill.user.repository.UserRepository
import com.yugentech.quill.user.repository.UserRepositoryImpl
import com.yugentech.quill.user.viewmodel.UserViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module

val userModule = module {

    single {
        UserDataStore(
            dataStore = get(named("user"))
        )
    }

    single<UserRepository> {
        UserRepositoryImpl(
            userDao = get()
        )
    }

    single {
        GuestBackupManager(
            context = androidContext(),
            contentResolver = androidContext().contentResolver,
            bookDao = get(),
            categoryDao = get(),
            highlightDao = get(),
            readingSessionDao = get(),
            userDao = get()
        )
    }

    viewModel {
        GuestBackupViewModel(
            backupManager = get(),
            userRepository = get()
        )
    }

    viewModel {
        UserViewModel(
            userRepository = get(),
            insightsRepository = get()
        )
    }
}