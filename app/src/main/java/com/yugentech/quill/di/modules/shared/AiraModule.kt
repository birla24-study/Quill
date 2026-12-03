package com.yugentech.quill.di.modules.shared

import com.yugentech.quill.ai.AiSettingsDataStore
import com.yugentech.quill.aira.api.GeminiApiClient
import com.yugentech.quill.aira.service.AiraChatService
import com.yugentech.quill.aira.chat.bookChat.repository.BookChatRepository
import com.yugentech.quill.aira.chat.bookChat.repository.BookChatRepositoryImpl
import com.yugentech.quill.aira.chat.bookChat.service.BookChatService
import com.yugentech.quill.aira.chat.generalChat.repository.GeneralChatRepository
import com.yugentech.quill.aira.chat.generalChat.repository.GeneralChatRepositoryImpl
import com.yugentech.quill.aira.chat.generalChat.service.GeneralChatService
import com.yugentech.quill.aira.chat.quickChat.repository.QuickChatRepository
import com.yugentech.quill.aira.chat.quickChat.repository.QuickChatRepositoryImpl
import com.yugentech.quill.aira.chat.quickChat.service.QuickChatService
import com.yugentech.quill.aira.chat.quickChat.service.VisualizeService
import com.yugentech.quill.aira.intent.repository.IntentDetectionRepository
import com.yugentech.quill.aira.intent.service.IntentDetectionService
import com.yugentech.quill.aira.rag.EmbeddingEngine
import com.yugentech.quill.aira.rag.EpubTextExtractor
import com.yugentech.quill.aira.rag.RagRetriever
import com.yugentech.quill.aira.repository.AiraChatRepository
import com.yugentech.quill.aira.repository.AiraChatRepositoryImpl
import com.yugentech.quill.domain.ai.AiConfigProvider
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.module

val airaModule = module {

    single {
        AiSettingsDataStore(
            dataStore = get(named("ai_settings"))
        )
    }

    single<AiConfigProvider> { get<AiSettingsDataStore>() }

    single {
        GeminiApiClient(
            httpClient = get(),
            aiConfigProvider = get()
        )
    }

    single {
        EmbeddingEngine(
            context = androidContext()
        )
    }

    single {
        RagRetriever(
            chunkDao = get(),
            bookDao = get(),
            embeddingEngine = get()
        )
    }

    single {
        EpubTextExtractor(
            context = androidContext()
        )
    }


    // Intent detection
    single {
        IntentDetectionService(
            geminiApiClient = get(),
            aiConfigProvider = get()
        )
    }
    single { IntentDetectionRepository(detectionService = get()) }

    // Services
    single {
        GeneralChatService(
            geminiApiClient = get(),
            aiConfigProvider = get()
        )
    }
    single {
        BookChatService(
            geminiApiClient = get(),
            aiConfigProvider = get()
        )
    }
    single {
        QuickChatService(
            geminiApiClient = get(),
            aiConfigProvider = get()
        )
    }
    single {
        VisualizeService(
            geminiApiClient = get()
        )
    }

    // Repositories
    single<BookChatRepository> { 
        BookChatRepositoryImpl(
            chatService = get(),
            ragRetriever = get(),
            epubTextExtractor = get()
        )
    }
    
    single<GeneralChatRepository> { 
        GeneralChatRepositoryImpl(
            chatService = get()
        ) 
    }
    
    single<QuickChatRepository> {
        QuickChatRepositoryImpl(
            context = androidContext(),
            bookDao = get(),
            visualDao = get(),
            airaMessageDao = get(),
            epubTextExtractor = get(),
            actionService = get(),
            visualizeService = get(),
            airaChatService = get(),
            ragRetriever = get()
        )
    }

    single {
        AiraChatService(
            intentDetectionRepository = get(),
            generalChatRepository = get(),
            bookChatRepository = get(),
            bookDao = get(),
            airaMessageDao = get(),
            userDao = get()
        )
    }

    single<AiraChatRepository> {
        AiraChatRepositoryImpl(
            airaService = get(),
            airaMessageDao = get()
        )
    }
}
