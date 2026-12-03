package com.pleurbebe.app.data

import com.pleurbebe.app.model.DetectionEvent
import com.pleurbebe.app.model.ListeningError
import com.pleurbebe.app.model.ListeningSnapshot
import com.pleurbebe.app.model.SessionResult
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * État partagé entre le service d'écoute et le ViewModel.
 * Aucune donnée audio n'est conservée : seuls les scores et les
 * horodatages des détections restent en mémoire.
 */
object ListeningRepository {
    private const val MAX_HISTORY = 6
    private const val EVENT_COOLDOWN_MS = 5_000L

    private val _snapshot = MutableStateFlow(ListeningSnapshot.idle())
    val snapshot: StateFlow<ListeningSnapshot> = _snapshot.asStateFlow()

    private val _history = MutableStateFlow<List<DetectionEvent>>(emptyList())
    val history: StateFlow<List<DetectionEvent>> = _history.asStateFlow()

    private val nextEventId = AtomicLong(1L)
    private var lastEventAt = 0L

    fun startSession(durationSeconds: Int) {
        lastEventAt = 0L
        _snapshot.value = ListeningSnapshot.capturing(durationSeconds)
    }

    fun updateProgress(progress: Float, remainingSeconds: Int) {
        val current = _snapshot.value
        _snapshot.value = current.copy(
            isListening = true,
            progress = progress.coerceIn(0f, 1f),
            remainingSeconds = remainingSeconds.coerceAtLeast(0),
            resultReady = false,
            error = null
        )
    }

    fun finishSession(result: SessionResult) {
        _snapshot.value = ListeningSnapshot(
            isListening = false,
            stable = true,
            isCry = result.isCry,
            cause = result.cause,
            causeConfidence = result.causeConfidence,
            cryConfidence = result.cryConfidence,
            topK = result.topK,
            error = null,
            progress = 1f,
            remainingSeconds = 0,
            resultReady = true
        )
        if (result.isCry) {
            addEvent(result)
        }
    }

    fun setError(error: ListeningError) {
        _snapshot.value = _snapshot.value.copy(
            isListening = false,
            stable = false,
            isCry = false,
            cause = null,
            causeConfidence = 0f,
            cryConfidence = 0f,
            topK = emptyList(),
            error = error,
            progress = 0f,
            remainingSeconds = 0,
            resultReady = false
        )
    }

    fun setIdle() {
        _snapshot.value = ListeningSnapshot.idle()
    }

    private fun addEvent(result: SessionResult) {
        val now = System.currentTimeMillis()
        if (now - lastEventAt < EVENT_COOLDOWN_MS) return
        lastEventAt = now
        val event = DetectionEvent(
            id = nextEventId.getAndIncrement(),
            timestamp = now,
            cause = result.cause,
            confidence = result.causeConfidence
        )
        _history.value = (listOf(event) + _history.value).take(MAX_HISTORY)
    }
}
