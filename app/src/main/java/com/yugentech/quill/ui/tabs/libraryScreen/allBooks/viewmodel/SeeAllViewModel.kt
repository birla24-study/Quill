package com.yugentech.quill.ui.tabs.libraryScreen.allBooks.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yugentech.quill.database.view.LibraryBookView
import com.yugentech.quill.library.repository.LibraryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SeeAllViewModel(
    categoryName: String,
    private val libraryRepository: LibraryRepository
) : ViewModel() {

    private val _title = MutableStateFlow(categoryName)
    val title: StateFlow<String> = _title.asStateFlow()

    val books: StateFlow<List<LibraryBookView>> = when (categoryName) {
        "Favorites" -> libraryRepository.getFavoriteBooks()
        "My Shelf" -> libraryRepository.getBookShelf()
        else -> libraryRepository.getBooksByCategory(categoryName)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Companion.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun updateBookDisplay(
        bookId: String,
        title: String,
        coverUri: Uri?,
        removeCover: Boolean,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val success = libraryRepository.updateBookDisplay(
                bookId = bookId,
                title = title,
                coverUri = coverUri,
                removeCover = removeCover
            )
            onResult(success)
        }
    }
}