package com.pleurbebe.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.Process
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.pleurbebe.app.MainActivity
import com.pleurbebe.app.R
import com.pleurbebe.app.audio.AudioConfig
import com.pleurbebe.app.audio.BabyCryClassifierHelper
import com.pleurbebe.app.audio.ModelConfigLoader
import com.pleurbebe.app.audio.ModelLoadException
import com.pleurbebe.app.audio.ModelMissingException
import com.pleurbebe.app.audio.OverlapWindowAssembler
import com.pleurbebe.app.audio.PeakNormalizer
import com.pleurbebe.app.audio.SessionAnalyzer
import com.pleurbebe.app.data.ListeningRepository
import com.pleurbebe.app.model.ListeningError
import com.pleurbebe.app.model.SessionResult
import com.pleurbebe.app.model.WindowPrediction
import kotlin.math.ceil
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

class MicrophoneBusyException : IllegalStateException("Micro indisponible.")

class AudioReadException(
    message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)

/**
 * Service d'écoute en avant-plan de type microphone.
 *
 * Chaque analyse est une session de [SESSION_DURATION_SECONDS] secondes :
 * l'audio est capturé en continu, découpé en fenêtres de 0,975 s, classifié
 * par MediaPipe, puis agrégé en un résultat unique. Le service s'arrête
 * ensuite et le résultat reste affiché dans l'application.
 */
class ListeningService : Service() {

    companion object {
        const val ACTION_START = "com.pleurbebe.app.action.START"
        const val ACTION_STOP = "com.pleurbebe.app.action.STOP"
        const val SESSION_DURATION_SECONDS = 6

        private const val CHANNEL_ID = "listening_channel"
        private const val NOTIFICATION_ID = 42
        private const val TAG = "ListeningService"
        private const val SESSION_DURATION_MS = SESSION_DURATION_SECONDS * 1000L
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var listenJob: Job? = null

    @Volatile
    private var running = false

    @Volatile
    private var audioRecord: AudioRecord? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                if (!startForegroundSafely()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (listenJob == null) {
                    startListening()
                }
                return START_NOT_STICKY
            }

            ACTION_STOP -> {
                stopListening()
                return START_NOT_STICKY
            }

            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundSafely(): Boolean {
        return try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(),
                type
            )
            true
        } catch (exception: SecurityException) {
            ListeningRepository.setError(ListeningError.MICROPHONE_PERMISSION_DENIED)
            false
        } catch (exception: Exception) {
            Log.e(TAG, "Impossible de démarrer le service en avant-plan", exception)
            ListeningRepository.setError(ListeningError.UNKNOWN)
            false
        }
    }

    private fun startListening() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ListeningRepository.setError(ListeningError.MICROPHONE_PERMISSION_DENIED)
            stopSelf()
            return
        }

        ListeningRepository.startSession(SESSION_DURATION_SECONDS)
        running = true
        listenJob = serviceScope.launch {
            try {
                val result = listenSession()
                ListeningRepository.finishSession(result)
                stopSelf()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: ModelMissingException) {
                ListeningRepository.setError(ListeningError.MODEL_MISSING)
                stopSelf()
            } catch (exception: ModelLoadException) {
                ListeningRepository.setError(ListeningError.MODEL_LOAD_FAILED)
                stopSelf()
            } catch (exception: SecurityException) {
                ListeningRepository.setError(ListeningError.MICROPHONE_PERMISSION_DENIED)
                stopSelf()
            } catch (exception: MicrophoneBusyException) {
                ListeningRepository.setError(ListeningError.MICROPHONE_BUSY)
                stopSelf()
            } catch (exception: AudioReadException) {
                ListeningRepository.setError(ListeningError.AUDIO_READ_FAILED)
                stopSelf()
            } catch (exception: RuntimeException) {
                Log.e(TAG, "Erreur d'inférence", exception)
                ListeningRepository.setError(ListeningError.INFERENCE_FAILED)
                stopSelf()
            } catch (exception: Exception) {
                Log.e(TAG, "Erreur d'écoute inattendue", exception)
                ListeningRepository.setError(ListeningError.UNKNOWN)
                stopSelf()
            }
        }
    }

    private suspend fun listenSession(): SessionResult {
        val config = ModelConfigLoader.load(this)
        val helper = BabyCryClassifierHelper(this, config)
        val channel = Channel<FloatArray>(
            capacity = 2,
            onBufferOverflow = BufferOverflow.DROP_OLDEST
        )
        val predictions = mutableListOf<WindowPrediction>()

        try {
            val record = createAudioRecord()
            audioRecord = record
            try {
                record.startRecording()
            } catch (exception: SecurityException) {
                throw exception
            } catch (exception: Exception) {
                throw MicrophoneBusyException()
            }
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                throw MicrophoneBusyException()
            }

            val assembler = OverlapWindowAssembler(
                config.windowSamples,
                AudioConfig.HOP_SAMPLES
            )
            val sessionStart = System.nanoTime()

            coroutineScope {
                val captureJob = launch(Dispatchers.IO) {
                    try {
                        captureLoop(record, assembler, channel)
                    } finally {
                        channel.close()
                    }
                }

                try {
                    for (window in channel) {
                        val normalized = window.copyOf()
                        PeakNormalizer.normalizeInPlace(normalized)
                        val prediction = helper.classify(normalized)
                        predictions.add(prediction)

                        val elapsedMs = (System.nanoTime() - sessionStart) / 1_000_000.0
                        val progress = (elapsedMs / SESSION_DURATION_MS).coerceIn(0.0, 1.0)
                        val remaining = ceil(
                            (SESSION_DURATION_MS - elapsedMs) / 1000.0
                        ).toInt().coerceAtLeast(0)
                        ListeningRepository.updateProgress(progress.toFloat(), remaining)

                        if (Log.isLoggable(TAG, Log.DEBUG)) {
                            Log.d(
                                TAG,
                                "Fenêtre ${predictions.size}, cry=%.3f, cause=%s".format(
                                    prediction.cryConfidence,
                                    prediction.cause
                                )
                            )
                        }
                        if (elapsedMs >= SESSION_DURATION_MS) {
                            break
                        }
                    }
                } finally {
                    channel.close()
                    // Fin normale de la session : on stoppe la capture volontairement.
                    // Le read bloquant peut alors renvoyer une erreur ; running=false
                    // permet de l'ignorer au lieu de signaler une fausse erreur micro.
                    running = false
                    try {
                        audioRecord?.stop()
                    } catch (_: Exception) {
                    }
                    captureJob.cancel()
                }
            }
            return SessionAnalyzer.analyze(predictions, config)
        } finally {
            channel.close()
            try {
                helper.close()
            } catch (_: Exception) {
            }
            audioRecord?.let { record ->
                try {
                    record.stop()
                } catch (_: Exception) {
                }
                try {
                    record.release()
                } catch (_: Exception) {
                }
            }
            audioRecord = null
        }
    }

    private suspend fun captureLoop(
        record: AudioRecord,
        assembler: OverlapWindowAssembler,
        channel: Channel<FloatArray>
    ) {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        } catch (_: Exception) {
        }
        val shortBuffer = ShortArray(AudioConfig.CHUNK_SAMPLES)
        val floatBuffer = FloatArray(AudioConfig.CHUNK_SAMPLES)
        var zeroReads = 0

        while (running) {
            val read = try {
                record.read(
                    shortBuffer,
                    0,
                    shortBuffer.size,
                    AudioRecord.READ_BLOCKING
                )
            } catch (exception: SecurityException) {
                throw exception
            } catch (exception: RuntimeException) {
                if (!running) return
                throw AudioReadException("AudioRecord.read a échoué.", exception)
            }
            if (!running) break
            if (read < 0) {
                throw AudioReadException("AudioRecord.read=$read")
            }
            if (read == 0) {
                zeroReads += 1
                if (zeroReads > 50) {
                    throw AudioReadException("AudioRecord.read a retourné 0 trop de fois.")
                }
                continue
            }
            zeroReads = 0

            for (index in 0 until read) {
                floatBuffer[index] = shortBuffer[index] / 32768f
            }
            assembler.append(floatBuffer.copyOf(read)) { window ->
                channel.trySend(window)
            }
        }
    }

    private fun createAudioRecord(): AudioRecord {
        val minBuffer = try {
            AudioRecord.getMinBufferSize(
                AudioConfig.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
        } catch (exception: SecurityException) {
            throw exception
        } catch (exception: Exception) {
            throw MicrophoneBusyException()
        }
        if (minBuffer <= 0) {
            throw MicrophoneBusyException()
        }

        val bufferSize = max(minBuffer, AudioConfig.CHUNK_SAMPLES * 2 * 4)
        val record = try {
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(AudioConfig.SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .build()
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.MIC)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferSize)
                .build()
        } catch (exception: SecurityException) {
            throw exception
        } catch (exception: Exception) {
            throw MicrophoneBusyException()
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw MicrophoneBusyException()
        }
        return record
    }

    private fun stopListening() {
        running = false
        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        listenJob?.cancel()
        listenJob = null
        ListeningRepository.setIdle()
        stopForeground(Service.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        try {
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null
        listenJob?.cancel()
        listenJob = null

        val snapshot = ListeningRepository.snapshot.value
        if (snapshot.error == null && !snapshot.resultReady) {
            ListeningRepository.setIdle()
        }
        stopForeground(Service.STOP_FOREGROUND_REMOVE)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ListeningService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_listening)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(
                R.drawable.ic_stat_listening,
                getString(R.string.notification_stop),
                stopIntent
            )
            .build()
    }
}
