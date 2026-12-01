package com.personalvideoai

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.View
import android.widget.*
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var input: EditText
    private lateinit var chat: TextView
    private lateinit var videoLabel: TextView
    private val executor = Executors.newSingleThreadExecutor()
    private var selectedVideo: Uri? = null
    private val prefs by lazy { getSharedPreferences("lotus", Context.MODE_PRIVATE) }
    private val bg = Color.rgb(8, 9, 16)
    private val panel = Color.rgb(18, 20, 31)
    private val text = Color.WHITE
    private val muted = Color.rgb(165, 170, 190)
    private val accent = Color.rgb(210, 175, 255)
    private lateinit var tts: android.speech.tts.TextToSpeech
    private var ttsReady = false
    override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    window.statusBarColor = bg
    window.navigationBarColor = bg
    buildUi()
    downloadWhisperModel()
    tts = android.speech.tts.TextToSpeech(this) { status ->
        if (status == android.speech.tts.TextToSpeech.SUCCESS) {

            var result = tts.setLanguage(java.util.Locale("ta", "IN"))

            if (result == android.speech.tts.TextToSpeech.LANG_MISSING_DATA ||
                result == android.speech.tts.TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                result = tts.setLanguage(java.util.Locale.US)
            }

            ttsReady =
                result != android.speech.tts.TextToSpeech.LANG_MISSING_DATA &&
                result != android.speech.tts.TextToSpeech.LANG_NOT_SUPPORTED

        } else {
            ttsReady = false
        }
    }
     
        checkVoicePermission() 
    }  
    private fun downloadWhisperModel() {
    val folder = java.io.File(filesDir, "whisper-tiny")

    val modelFiles = listOf(
        "tiny-encoder.int8.onnx",
        "tiny-decoder.int8.onnx",
        "tiny-tokens.txt"
    )

    val ready = modelFiles.all { name ->
        val file = java.io.File(folder, name)
        file.exists() && file.length() > 100_000
    }

    if (ready) {
        chat.text = "Lotus offline voice model ready."
        return
    }

    chat.visibility = View.VISIBLE
    chat.text = "Offline voice model downloading... 0%"

    WhisperModelDownloader.download(
        context = this,
        onProgress = { percent ->
            chat.text = "Offline voice model downloading... $percent%"
        },
        onComplete = { result ->
            result.onSuccess {
                chat.text = "Offline voice model downloaded successfully."
                Toast.makeText(
                    this,
                    "Offline voice model ready",
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure { error ->
                chat.text = "Model download failed: ${error.message}"
                Toast.makeText(
                    this,
                    "Download failed. Internet connection check செய்யுங்கள்.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    )
     } 
   private fun checkVoicePermission() {
       
       val permissions = mutableListOf(
        android.Manifest.permission.RECORD_AUDIO
    )

    if (android.os.Build.VERSION.SDK_INT >= 33) {
        permissions.add(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    val missing = permissions.filter {
        checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    if (missing.isNotEmpty()) {
    Toast.makeText(this, "Requesting: $missing", Toast.LENGTH_LONG).show()
    requestPermissions(missing.toTypedArray(), 101)
} else {
    Toast.makeText(this, "Permissions already granted", Toast.LENGTH_LONG).show()
    startVoiceService()
    }
}
private fun startVoiceService() {
    val intent = android.content.Intent(this, VoiceService::class.java)
    startForegroundService(intent)
}
override fun onRequestPermissionsResult(
    requestCode: Int,
    permissions: Array<out String>,
    grantResults: IntArray
) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults)

    if (requestCode == 101) {
        val audioGranted =
            checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

        if (audioGranted) {
            startVoiceService()
        } else {
            Toast.makeText(
                this,
                "Microphone permission not granted",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}

private fun rounded(
    fill: Int,
    stroke: Int = Color.TRANSPARENT,
    radius: Float = 24f
): GradientDrawable =
    GradientDrawable().apply {
        setColor(fill)
        cornerRadius = radius
        if (stroke != Color.TRANSPARENT) setStroke(1, stroke)
    }
    
    private fun pill(textValue: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = textValue
        textSize = 15f
        setTextColor(this@MainActivity.text)
        gravity = Gravity.CENTER
        setPadding(18, 14, 18, 14)
        background = rounded(panel, Color.rgb(55, 58, 78), 40f)
        setOnClickListener { onClick() }
    }
    
     private fun buildUi() {
    // Normal status bar and navigation bar
    window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN)
    window.statusBarColor = bg
    window.navigationBarColor = bg
    window.decorView.systemUiVisibility = 0

    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(bg)
        setPadding(16, 28, 16, 200)
    }

    // TOP BAR
    val topBar = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    val topSpace = Space(this)
    val menu = TextView(this).apply {
        text = "⋮"
        textSize = 32f
        gravity = Gravity.CENTER
        setTextColor(text)
        setPadding(18, 4, 8, 4)
        setOnClickListener {
            val popup = PopupMenu(this@MainActivity, this)
            popup.menu.add("Live Search")
            popup.menu.add("Live Voice Chat")
            popup.menu.add("Voice Reply")
            popup.menu.add("Video")
            popup.menu.add("Settings")

            popup.setOnMenuItemClickListener { item ->
                when (item.title.toString()) {
                    "Live Search" ->
                        Toast.makeText(this@MainActivity, "Live Search setup pending", Toast.LENGTH_SHORT).show()
                    "Live Voice Chat" -> startVoice()
                    "Voice Reply" ->
                        Toast.makeText(this@MainActivity, "Voice Reply setting pending", Toast.LENGTH_SHORT).show()
                    "Video" -> chooseVideo()
                    "Settings" -> showSettings()
                }
                true
            }
            popup.show()
        }
    }

    topBar.addView(topSpace, LinearLayout.LayoutParams(0, 1, 1f))
    topBar.addView(menu)
    root.addView(topBar)

    // CENTER AREA
    val center = FrameLayout(this)
    val backgroundImage = ImageView(this).apply {
    setImageResource(R.drawable.lotus_background)
    scaleType = ImageView.ScaleType.CENTER_CROP
    alpha = 0.95f
}

center.addView(
    backgroundImage,
    FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.MATCH_PARENT
    )
)
        root.addView(
        center,
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        )
    )

    // CHAT RESPONSE
    chat = TextView(this).apply {
        text = ""
        textSize = 17f
        setTextColor(text)
        setPadding(16, 14, 16, 14)
        background = rounded(panel, Color.rgb(55, 58, 78), 20f)
        visibility = View.GONE
    }

    val chatParams = FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.WRAP_CONTENT,
        Gravity.BOTTOM
    )
    chatParams.bottomMargin = 12
    center.addView(chat, chatParams)

    // VIDEO LABEL
    videoLabel = TextView(this).apply {
        textSize = 13f
        setTextColor(accent)
        visibility = View.GONE
    }
    root.addView(videoLabel)

    // BOTTOM INPUT ROW
    val bottomRow = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    val mic = pill("🎙") {
        startVoice()
    }
    bottomRow.addView(
        mic,
        LinearLayout.LayoutParams(76, 76).apply {
    rightMargin = 8
        }
    )

    input = EditText(this).apply {
        hint = "Lotus-விடம் கேளுங்கள்..."
        textSize = 18f
        setTextColor(text)
        setHintTextColor(muted)
        maxLines = 1
        setPadding(16, 0, 16, 0)
        gravity = android.view.Gravity.CENTER_VERTICAL
        includeFontPadding = true
        background = rounded(panel, Color.rgb(75, 65, 100), 30f)
        imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
        setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) {
                sendToAi()
                true
            } else {
                false
            }
        }
    }
    bottomRow.addView(
    input,
    LinearLayout.LayoutParams(
        0,
        (60 * resources.displayMetrics.density).toInt(),
        1f
    ).apply {
        leftMargin = (8 * resources.displayMetrics.density).toInt()
        rightMargin = (8 * resources.displayMetrics.density).toInt()
    }
)

val send = pill("➤") {
    sendToAi()
}

bottomRow.addView(
    send,
    LinearLayout.LayoutParams(
        (58 * resources.displayMetrics.density).toInt(),
        (58 * resources.displayMetrics.density).toInt()
    ).apply {
        leftMargin = (6 * resources.displayMetrics.density).toInt()
    }
)

root.addView(
    bottomRow,
    LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        (72 * resources.displayMetrics.density).toInt()
    )
)

setContentView(root)
     }
     
     
private fun showSettings() {
    val box = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(24, 8, 24, 0)
    }

    val geminiInfo = TextView(this).apply {
        text = "Gemini API Key"
        setTextColor(Color.DKGRAY)
    }

    val geminiKey = EditText(this).apply {
        hint = "Gemini API key"
        inputType = android.text.InputType.TYPE_CLASS_TEXT or
            android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        setText(prefs.getString("api_key", ""))
    }

    val youtubeInfo = TextView(this).apply {
        text = "YouTube Data API Key"
        setTextColor(Color.DKGRAY)
    }

    val youtubeKey = EditText(this).apply {
        hint = "YouTube API key"
        inputType = android.text.InputType.TYPE_CLASS_TEXT or
            android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        setText(prefs.getString("youtube_api_key", ""))
    }
val tavilyInfo = TextView(this).apply {
    text = "Tavily Search API Key"
    setTextColor(Color.DKGRAY)
}

val tavilyKey = EditText(this).apply {
    hint = "Tavily API key"
    inputType = android.text.InputType.TYPE_CLASS_TEXT or
        android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
    setText(prefs.getString("tavily_api_key", ""))
}
    box.addView(geminiInfo)
    box.addView(geminiKey)
    box.addView(youtubeInfo)
    box.addView(youtubeKey)
    box.addView(tavilyInfo)
    box.addView(tavilyKey)
    AlertDialog.Builder(this)
        .setTitle("Lotus AI Settings")
        .setView(box)
        .setPositiveButton("SAVE") { _, _ ->
            prefs.edit()
                .putString("api_key", geminiKey.text.toString().trim())
                .putString("youtube_api_key", youtubeKey.text.toString().trim())
                .putString("tavily_api_key", tavilyKey.text.toString().trim())
                .apply()

            Toast.makeText(
                this,
                "API keys saved",
                Toast.LENGTH_SHORT
            ).show()
        }
        .setNegativeButton("CANCEL", null)
        .show()
}
    private fun chooseVideo() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "video/*"; addCategory(Intent.CATEGORY_OPENABLE) }, 10)
    }

    private fun startVoice() {
        try {
            startActivityForResult(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ta-IN")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ta-IN")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Lotus-விடம் பேசுங்கள்")
            }, 20)
        } catch (_: Exception) { Toast.makeText(this, "Voice input கிடைக்கவில்லை.", Toast.LENGTH_SHORT).show() }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        if (requestCode == 10) {
            selectedVideo = data.data
            videoLabel.text = "🎥  Video: ${getFileName(selectedVideo!!)}"
            chat.text = "Video ready ✅\n\nLotus-க்கு கேள்வி கேளுங்கள்."
        } else if (requestCode == 20) {
            val spoken = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) { input.setText(spoken); input.setSelection(input.text.length); sendToAi() }
        }
    }
    
private fun sendToAi() {
    val question = input.text.toString().trim()

    if (question.isBlank() && selectedVideo == null) {
        Toast.makeText(this, "ஒரு கேள்வி கேளுங்கள்.", Toast.LENGTH_SHORT).show()
        return
    }

    val key = prefs.getString("api_key", "").orEmpty()

    if (key.isBlank()) {
        Toast.makeText(this, "Settings-ல் Gemini API key save செய்யுங்கள்.", Toast.LENGTH_LONG).show()
        showSettings()
        return
    }

    chat.text = "Lotus யோசிக்கிறது…"
    chat.visibility = View.VISIBLE
    input.isEnabled = false

    val video = selectedVideo

    executor.execute {
        try {
            val answer = if (video != null) {
                GeminiClient(this).askAboutVideo(
                    key,
                    video,
                    question.ifBlank {
                        "இந்த video-வில் என்ன நடக்கிறது? Tamil/Tanglish-ல் விளக்குங்கள்."
                    }
                )
            } else {
                if (
    question.contains("news", true) ||
    question.contains("நியூஸ்") ||
    question.contains("செய்தி") ||
    question.contains("latest", true) ||
    question.contains("today", true) ||
    question.contains("இன்று")
) {
    GeminiClient(this).chatWithSearch(key, question)
} else {
    GeminiClient(this).chat(key, question)
                }
            }

            runOnUiThread {
                chat.text = "Lotus:\n\n$answer"

                if (::tts.isInitialized && ttsReady) {
                    tts.setSpeechRate(1.0f)

                    val speechAnswer = answer
    .replace(Regex("[\\p{So}\\p{Sk}\\p{Cn}]"), "")
    .replace(Regex("[*#_`~]"), "")
    .replace(Regex("\\s+"), " ")
    .trim()

val speakStatus = tts.speak(
    speechAnswer,
    android.speech.tts.TextToSpeech.QUEUE_FLUSH,
    null,
    "lotus_reply"
)

                  if (speakStatus == android.speech.tts.TextToSpeech.ERROR) {
                        Toast.makeText(
                            this,
                            "Voice play ஆகவில்லை. TTS settings சரிபார்க்கவும்.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } else {
                    Toast.makeText(
                        this,
                        "Voice இன்னும் தயாராகவில்லை. மீண்டும் முயற்சி செய்யுங்கள்.",
                        Toast.LENGTH_LONG
                    ).show()
                }

                input.text.clear()
                input.isEnabled = true
            }

        } catch (e: Exception) {
            runOnUiThread {
                chat.text = "Lotus:\n\n❌ ${e.message ?: "AI request failed"}"
                input.isEnabled = true
            }
        }
    }
}
    private fun getFileName(uri: Uri): String {
        var name = "video"
        contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null, null, null
        )?.use {
            if (it.moveToFirst()) name = it.getString(0)
        }
        return name
    }

    override fun onDestroy() {
        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
        executor.shutdownNow()
        super.onDestroy()
    }
}
