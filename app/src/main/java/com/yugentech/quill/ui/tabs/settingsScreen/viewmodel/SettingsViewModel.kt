package com.yugentech.quill.ui.tabs.settingsScreen.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yugentech.quill.database.dao.BookDao
import com.yugentech.quill.library.importer.ImportResult
import com.yugentech.quill.library.importer.LocalBookImporter
import com.yugentech.quill.user.datastore.UserDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

data class FolderScanState(
    val isScanning: Boolean = false,
    val lastResult: FolderScanResult? = null
)

data class FolderScanResult(
    val added: Int,
    val alreadyInLibrary: Int,
    val failed: Int
)

class SettingsViewModel(
    private val userDataStore: UserDataStore,
    private val bookDao: BookDao
) : ViewModel() {

    val hapticsEnabled: Flow<Boolean> = userDataStore.settingsConfiguration.map { it.hapticsEnabled }
    val offlineMode: Flow<Boolean> = userDataStore.settingsConfiguration.map { it.offlineMode }
    val watchedFolderUri: Flow<String?> = userDataStore.settingsConfiguration.map { it.watchedFolderUri }

    private val _folderScanState = MutableStateFlow(FolderScanState())
    val folderScanState: StateFlow<FolderScanState> = _folderScanState.asStateFlow()

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userDataStore.setHapticsEnabled(enabled)
        }
    }

    fun setOfflineMode(enabled: Boolean) {
        viewModelScope.launch {
            userDataStore.setOfflineMode(enabled)
        }
    }

    fun setWatchedFolder(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }.onFailure { Timber.w(it, "Could not persist folder read permission") }
            userDataStore.setWatchedFolderUri(uri.toString())
            rescanWatchedFolder(context)
        }
    }

    fun clearWatchedFolder() {
        viewModelScope.launch {
            userDataStore.setWatchedFolderUri(null)
        }
    }

    fun rescanWatchedFolder(context: Context) {
        if (_folderScanState.value.isScanning) return
        viewModelScope.launch {
            val uriString = userDataStore.settingsConfiguration.first().watchedFolderUri ?: return@launch
            _folderScanState.update { it.copy(isScanning = true, lastResult = null) }
            val results = LocalBookImporter.scanFolder(context, bookDao, Uri.parse(uriString))
            _folderScanState.value = FolderScanState(
                isScanning = false,
                lastResult = FolderScanResult(
                    added = results.count { it is ImportResult.Success },
                    alreadyInLibrary = results.count { it is ImportResult.AlreadyExists },
                    failed = results.count { it is ImportResult.Failure }
                )
            )
        }
    }

    fun dismissScanResult() {
        _folderScanState.update { it.copy(lastResult = null) }
    }
}
