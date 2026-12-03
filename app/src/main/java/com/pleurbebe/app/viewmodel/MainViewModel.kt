package com.pleurbebe.app.viewmodel

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pleurbebe.app.audio.AudioConfig
import com.pleurbebe.app.data.ListeningRepository
import com.pleurbebe.app.model.BabyCryUiState
import com.pleurbebe.app.model.ListeningError
import com.pleurbebe.app.model.ListeningStatus
import com.pleurbebe.app.model.PermissionState
import com.pleurbebe.app.service.ListeningService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val permissionState = MutableStateFlow(PermissionState.UNKNOWN)
    private val notificationWarning = MutableStateFlow(false)

    val uiState: StateFlow<BabyCryUiState> = combine(
        ListeningRepository.snapshot,
        ListeningRepository.history,
        permissionState,
        notificationWarning
    ) { snapshot, history, permission, notificationWarning ->
        val status = when {
            snapshot.error != null -> ListeningStatus.ERROR
            snapshot.resultReady && snapshot.isCry -> ListeningStatus.CRY
            snapshot.resultReady -> ListeningStatus.CALM
            snapshot.isListening -> ListeningStatus.LISTENING
            else -> ListeningStatus.IDLE
        }

        BabyCryUiState(
            status = status,
            isListening = snapshot.isListening,
            isStable = snapshot.stable,
            isCry = snapshot.isCry,
            cause = snapshot.cause,
            causeConfidence = snapshot.causeConfidence,
            cryConfidence = snapshot.cryConfidence,
            topK = snapshot.topK,
            history = history,
            permissionState = permission,
            notificationPermissionWarning = notificationWarning,
            error = snapshot.error,
            progress = snapshot.progress,
            remainingSeconds = snapshot.remainingSeconds,
            resultReady = snapshot.resultReady
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BabyCryUiState()
    )

    fun updateMicrophonePermission(granted: Boolean, permanentlyDenied: Boolean) {
        permissionState.value = when {
            granted -> PermissionState.GRANTED
            permanentlyDenied -> PermissionState.PERMANENTLY_DENIED
            else -> PermissionState.DENIED
        }
    }

    fun setNotificationPermissionWarning(show: Boolean) {
        notificationWarning.value = show
    }

    fun startListening() {
        val app = getApplication<Application>()
        if (!modelAssetExists(app)) {
            ListeningRepository.setError(ListeningError.MODEL_MISSING)
            return
        }
        ListeningRepository.setIdle()
        val intent = Intent(app, ListeningService::class.java)
            .setAction(ListeningService.ACTION_START)
        try {
            ContextCompat.startForegroundService(app, intent)
        } catch (_: Exception) {
            ListeningRepository.setError(ListeningError.UNKNOWN)
        }
    }

    fun stopListening() {
        val app = getApplication<Application>()
        app.stopService(Intent(app, ListeningService::class.java))
    }

    fun clearError() {
        ListeningRepository.setIdle()
    }

    private fun modelAssetExists(app: Application): Boolean {
        return try {
            app.assets.open(AudioConfig.MODEL_ASSET).close()
            true
        } catch (_: Exception) {
            false
        }
    }
}
