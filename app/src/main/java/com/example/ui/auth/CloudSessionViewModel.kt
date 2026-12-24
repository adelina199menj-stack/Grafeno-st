package com.example.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.remote.firebase.CloudSyncState
import com.example.data.remote.firebase.FirestoreSyncCoordinator
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class CloudSessionViewModel(
    private val syncCoordinator: FirestoreSyncCoordinator,
    private val currentUserId: String,
) : ViewModel() {

    val syncState: StateFlow<CloudSyncState> = syncCoordinator.syncState

    init {
        val user = Firebase.auth.currentUser
        if (user != null && user.uid == currentUserId && currentUserId.isNotBlank()) {
            viewModelScope.launch {
                syncCoordinator.startSession(user)
            }
        }
    }

    override fun onCleared() {
        syncCoordinator.stopSessionListenersAsync(expectedUserId = currentUserId)
        super.onCleared()
    }

    companion object {
        fun factory(
            syncCoordinator: FirestoreSyncCoordinator,
            currentUserId: String,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                CloudSessionViewModel(
                    syncCoordinator = syncCoordinator,
                    currentUserId = currentUserId,
                )
            }
        }
    }
}
