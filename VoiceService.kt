
package com.personalvideoai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import android.speech.SpeechRecognizer
import android.speech.RecognizerIntent
import android.speech.RecognitionListener
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import java.util.Locale
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig

import kotlin.concurrent.thread

class VoiceService : Service() {

    companion object {
        const val CHANNEL_ID = "lotus_voice_channel"
        const val NOTIFICATION_ID = 1001
        const val TAG = "LotusVoice"
    }

    private val sampleRate = 16000

    @Volatile
    private var isRecording = false

    private var audioRecord: AudioRecord? = null
    private var recordingThread: Thread? = null
    private var spotter: KeywordSpotter? = null
    private var whisperRecognizer: WhisperOfflineRecognizer? = null
    private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false
    override fun onCreate() {
    super.onCreate()
    createNotificationChannel()

    tts = TextToSpeech(this) { status ->
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale.US)
            ttsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                       result != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }
    }
    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        val notification = buildNotification(
            "Lotus Voice Assistant is running"
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (!isRecording) {
            startWakeWordDetection()
        }

        return START_STICKY
    }

    private fun startWakeWordDetection() {
        try {
            val modelDir =
                "sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01"

            val modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = "$modelDir/encoder-epoch-12-avg-2-chunk-16-left-64.onnx",
                    decoder = "$modelDir/decoder-epoch-12-avg-2-chunk-16-left-64.onnx",
                    joiner = "$modelDir/joiner-epoch-12-avg-2-chunk-16-left-64.onnx"
                ),
                tokens = "$modelDir/tokens.txt",
                numThreads = 2,
                provider = "cpu",
                modelType = "zipformer2"
            )

            val config = KeywordSpotterConfig(
                featConfig = FeatureConfig(
                    sampleRate = sampleRate,
                    featureDim = 80
                ),
                modelConfig = modelConfig,
                keywordsFile = "$modelDir/keywords.txt",
                keywordsScore = 2.0f,
                keywordsThreshold = 0.25f
            )

            val kws = KeywordSpotter(
                assetManager = assets,
                config = config
            )

            spotter = kws

            val minBuffer = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )

            if (minBuffer <= 0) {
                throw IllegalStateException("Invalid microphone buffer size")
            }

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuffer * 2
            )

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                throw IllegalStateException("Microphone initialization failed")
            }

            audioRecord = recorder
            recorder.startRecording()

            isRecording = true

            recordingThread = thread(
                start = true,
                name = "LotusWakeWord"
            ) {
                listenForWakeWord(kws, recorder)
            }

        } catch (e: Exception) {
            Log.e(TAG, "Wake word initialization failed", e)
            isRecording = false
            stopSelf()
        }
    }

 private fun listenForWakeWord(
    kws: KeywordSpotter,
    recorder: AudioRecord
) {
    val stream = kws.createStream()
    val buffer = ShortArray(1600)
    var wakeDetected = false

    try {
        while (isRecording) {
            val count = recorder.read(buffer, 0, buffer.size)

            if (count > 0) {
                val samples = FloatArray(count) {
                    buffer[it] / 32768.0f
                }

                stream.acceptWaveform(
                    samples,
                    sampleRate = sampleRate
                )

                while (kws.isReady(stream)) {
                    kws.decode(stream)

                    val result = kws.getResult(stream)
                    val keyword = result.keyword

                    if (keyword.isNotBlank()) {
                        Log.i(TAG, "Detected: $keyword")

                        wakeDetected = true
                        isRecording = false

                        showDetectedNotification()
                        break
                    }
                }
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Wake word listening error", e)
    } finally {
        try {
            stream.release()
        } catch (_: Exception) {}

        try {
            recorder.stop()
        } catch (_: Exception) {}

        recorder.release()

        if (audioRecord === recorder) {
            audioRecord = null
        }

        kws.release()
        spotter = null
    }

    if (wakeDetected) {
        Handler(Looper.getMainLooper()).postDelayed({
            startVoiceCommandListening()
        }, 1800)
    }
}

    
  private fun wakeUpScreen() {
      val powerManager =
        getSystemService(POWER_SERVICE) as PowerManager

    val wakeLock = powerManager.newWakeLock(
        PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                PowerManager.ACQUIRE_CAUSES_WAKEUP,
        "LotusAI:WakeLock"
    )

    wakeLock.acquire(5000)
}
    private fun showDetectedNotification() {
    wakeUpScreen()

    if (ttsReady) {
        tts?.speak(
            "I am here",
            TextToSpeech.QUEUE_FLUSH,
            null,
            "lotus_wake_reply"
        )
    }

    val manager =
        getSystemService(NOTIFICATION_SERVICE) as NotificationManager

    manager.notify(
        NOTIFICATION_ID,
        buildNotification("Lotus detected! I am here.")
    )
    }
      private fun isSpeechRecognitionAvailable(): Boolean {
         return SpeechRecognizer.isRecognitionAvailable(this)
}
      private var speechRecognizer: SpeechRecognizer? = null

      private fun startVoiceCommandListening() {
         if (!SpeechRecognizer.isRecognitionAvailable(this)) {
         Log.e(TAG, "Speech recognition unavailable")
         return
    }

    val recognizer = if (
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
    SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
) {
    SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
} else {
    Log.e(TAG, "On-device speech recognition is not available")

    Handler(Looper.getMainLooper()).postDelayed({
        if (!isRecording) {
            startWakeWordDetection()
        }
    }, 1000)

    return
    }
    speechRecognizer = recognizer

    recognizer.setRecognitionListener(object : RecognitionListener {

        override fun onReadyForSpeech(params: Bundle?) {
            Log.i(TAG, "Lotus is listening for command")
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {}

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
             Log.e(TAG, "Voice command error: $error")

             recognizer.destroy()
             speechRecognizer = null

             Handler(Looper.getMainLooper()).postDelayed({
          if (!isRecording) {
             startWakeWordDetection()
        }
    }, 1000)
        }

        override fun onResults(results: Bundle?) {
    val commands = results?.getStringArrayList(
        SpeechRecognizer.RESULTS_RECOGNITION
    )

    val command = commands?.firstOrNull()
        ?.lowercase(Locale.ROOT).orEmpty()

    Log.i(TAG, "Voice command: $command")

    val launchIntent =
        if (command.contains("whatsapp")) {
            packageManager.getLaunchIntentForPackage("com.whatsapp")
        } else {
            null
        }

    recognizer.destroy()
    speechRecognizer = null

    if (launchIntent != null) {
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(launchIntent)
    } else {
        Handler(Looper.getMainLooper()).postDelayed({
            if (!isRecording) {
                startWakeWordDetection()
            }
        }, 1000)
    }
        }

        override fun onPartialResults(partialResults: Bundle?) {}

        override fun onEvent(eventType: Int, params: Bundle?) {}
    })

    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(
            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
        )
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
    }

    recognizer.startListening(intent)
}
    private fun buildNotification(message: String): Notification {
        val openApp = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Lotus AI")
            .setContentText(message)
            .setSmallIcon(R.drawable.lotus_icon)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Lotus Voice Assistant",
                NotificationManager.IMPORTANCE_LOW
            )

            val manager =
                getSystemService(NotificationManager::class.java)

            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
    isRecording = false

    try {
        audioRecord?.stop()
    } catch (_: Exception) {}

    audioRecord?.release()
    audioRecord = null

    speechRecognizer?.destroy()
    speechRecognizer = null

    tts?.stop()
    tts?.shutdown()
    tts = null
    ttsReady = false

    super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? {
        return null
    }
}
