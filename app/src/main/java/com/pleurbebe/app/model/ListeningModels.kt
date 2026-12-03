package com.pleurbebe.app.model

/** Catégorie brute retournée par MediaPipe, avant interprétation métier. */
data class RawCategory(
    val label: String,
    val score: Float,
    val index: Int
)

/** Score d'une catégorie affichable dans l'interface. */
data class CategoryScore(
    val label: String,
    val cause: Cause?,
    val score: Float
)

/** Résultat d'une seule fenêtre audio de 0,975 s. */
data class WindowPrediction(
    val isCry: Boolean,
    val cause: Cause?,
    val causeConfidence: Float,
    val cryConfidence: Float,
    val topK: List<CategoryScore>,
    val causeConfident: Boolean
)

/** Résultat agrégé sur une session complète de quelques secondes. */
data class SessionResult(
    val isCry: Boolean,
    val cause: Cause?,
    val causeConfidence: Float,
    val cryConfidence: Float,
    val topK: List<CategoryScore>,
    val windowCount: Int
)

/** Résultat lissé sur les dernières fenêtres (conservé pour compatibilité/tests). */
data class SmoothedPrediction(
    val stable: Boolean,
    val isCry: Boolean,
    val cause: Cause?,
    val causeConfidence: Float,
    val cryConfidence: Float,
    val topK: List<CategoryScore>
) {
    companion object {
        fun initial(): SmoothedPrediction = SmoothedPrediction(
            stable = false,
            isCry = false,
            cause = null,
            causeConfidence = 0f,
            cryConfidence = 0f,
            topK = emptyList()
        )
    }
}

enum class ListeningStatus {
    IDLE,
    LISTENING,
    CALM,
    CRY,
    ERROR
}

enum class ListeningError {
    MODEL_MISSING,
    MODEL_LOAD_FAILED,
    MICROPHONE_PERMISSION_DENIED,
    MICROPHONE_BUSY,
    AUDIO_READ_FAILED,
    INFERENCE_FAILED,
    UNKNOWN
}

enum class PermissionState {
    UNKNOWN,
    GRANTED,
    DENIED,
    PERMANENTLY_DENIED
}

/** Photo immuable de l'état produit par le service d'écoute. */
data class ListeningSnapshot(
    val isListening: Boolean,
    val stable: Boolean,
    val isCry: Boolean,
    val cause: Cause?,
    val causeConfidence: Float,
    val cryConfidence: Float,
    val topK: List<CategoryScore>,
    val error: ListeningError?,
    val progress: Float = 0f,
    val remainingSeconds: Int = 0,
    val resultReady: Boolean = false
) {
    companion object {
        fun idle(): ListeningSnapshot = ListeningSnapshot(
            isListening = false,
            stable = false,
            isCry = false,
            cause = null,
            causeConfidence = 0f,
            cryConfidence = 0f,
            topK = emptyList(),
            error = null,
            progress = 0f,
            remainingSeconds = 0,
            resultReady = false
        )

        fun capturing(seconds: Int): ListeningSnapshot = ListeningSnapshot(
            isListening = true,
            stable = false,
            isCry = false,
            cause = null,
            causeConfidence = 0f,
            cryConfidence = 0f,
            topK = emptyList(),
            error = null,
            progress = 0f,
            remainingSeconds = seconds,
            resultReady = false
        )
    }
}

/** Événement court conservé en mémoire uniquement. Aucun audio n'est stocké. */
data class DetectionEvent(
    val id: Long,
    val timestamp: Long,
    val cause: Cause?,
    val confidence: Float
)

/** État immuable exposé au ViewModel et à Compose. */
data class BabyCryUiState(
    val status: ListeningStatus = ListeningStatus.IDLE,
    val isListening: Boolean = false,
    val isStable: Boolean = false,
    val isCry: Boolean = false,
    val cause: Cause? = null,
    val causeConfidence: Float = 0f,
    val cryConfidence: Float = 0f,
    val topK: List<CategoryScore> = emptyList(),
    val history: List<DetectionEvent> = emptyList(),
    val permissionState: PermissionState = PermissionState.UNKNOWN,
    val notificationPermissionWarning: Boolean = false,
    val error: ListeningError? = null,
    val progress: Float = 0f,
    val remainingSeconds: Int = 0,
    val resultReady: Boolean = false
)
