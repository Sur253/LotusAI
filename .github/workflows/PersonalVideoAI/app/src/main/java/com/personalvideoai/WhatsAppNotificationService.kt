
package com.personalvideoai

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

class WhatsAppNotificationService : NotificationListenerService() {

    companion object {
        private const val TAG = "LotusWhatsApp"
    }

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate() {
        super.onCreate()

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = tts?.setLanguage(Locale.US)
                ttsReady =
                    result != TextToSpeech.LANG_MISSING_DATA &&
                    result != TextToSpeech.LANG_NOT_SUPPORTED
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != "com.whatsapp") return

        val extras = sbn.notification.extras
        val sender = extras.getCharSequence("android.title")
            ?.toString()
            ?.trim()

        if (sender.isNullOrBlank()) return

        Log.i(TAG, "WhatsApp notification from: $sender")

        if (ttsReady) {
            tts?.speak(
                "WhatsApp message from $sender",
                TextToSpeech.QUEUE_ADD,
                null,
                "lotus_whatsapp_sender"
            )
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}

