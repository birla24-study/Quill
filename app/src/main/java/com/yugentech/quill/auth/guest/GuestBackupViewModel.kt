package com.yugentech.quill.auth.guest

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yugentech.quill.user.repository.UserRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The Backup rows in Settings for exporting and importing the local library.
 */
class GuestBackupViewModel(
    private val backupManager: GuestBackupManager,
    private val userRepository: UserRepository
) : ViewModel() {

    sealed interface Result {
        data object Exported : Result
        data object ExportFailed : Result
        data class Imported(val books: Int, val highlights: Int) : Result
        data object ImportFailed : Result
    }

    data class State(val busy: Boolean = false, val result: Result? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    fun export(uri: Uri) = launchBackup { userId ->
        if (backupManager.export(userId, uri)) Result.Exported else Result.ExportFailed
    }

    fun import(uri: Uri) = launchBackup { userId ->
        val summary = backupManager.import(userId, uri)
        if (summary == null) {
            Result.ImportFailed
        } else {
            Result.Imported(summary.booksAdded, summary.highlightsAdded)
        }
    }

    fun dismissResult() = _state.update { it.copy(result = null) }

    private fun launchBackup(block: suspend (userId: String) -> Result) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val userId = userRepository.getLocalUserId()
            val result = block(userId)
            _state.update { State(busy = false, result = result) }
        }
    }
}
