
package com.personalvideoai

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import java.io.File

class WhisperOfflineRecognizer(modelDirectory: File) {

    private val recognizer: OfflineRecognizer

    init {
        val encoder = File(modelDirectory, "tiny-encoder.int8.onnx")
        val decoder = File(modelDirectory, "tiny-decoder.int8.onnx")
        val tokens = File(modelDirectory, "tiny-tokens.txt")

        require(encoder.exists() && decoder.exists() && tokens.exists()) {
            "Whisper model files are missing"
        }

        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(
                sampleRate = 16000,
                featureDim = 80
            ),
            modelConfig = OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = encoder.absolutePath,
                    decoder = decoder.absolutePath,
                    language = "",
                    task = "transcribe"
                ),
                tokens = tokens.absolutePath,
                numThreads = 2,
                provider = "cpu",
                modelType = "whisper"
            ),
            decodingMethod = "greedy_search"
        )

        recognizer = OfflineRecognizer(config = config)
    }

    fun transcribe(samples: FloatArray): String {
        require(samples.isNotEmpty()) {
            "No audio samples received"
        }

        val stream = recognizer.createStream()

        return try {
            stream.acceptWaveform(16000, samples)
            recognizer.decode(stream)
            recognizer.getResult(stream).text.trim()
        } finally {
            stream.release()
        }
    }

    fun release() {
        recognizer.release()
    }
}

