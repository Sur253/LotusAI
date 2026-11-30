
package com.personalvideoai

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

object WhisperModelDownloader {

    private const val BASE_URL =
        "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny/resolve/main/"

    private val modelFiles = listOf(
        "tiny-encoder.int8.onnx",
        "tiny-decoder.int8.onnx",
        "tiny-tokens.txt"
    )

    fun download(
        context: Context,
        onProgress: (Int) -> Unit,
        onComplete: (Result<File>) -> Unit
    ) {
        val appContext = context.applicationContext
        val mainHandler = Handler(Looper.getMainLooper())

        thread {
            try {
                val folder = File(appContext.filesDir, "whisper-tiny")

                if (!folder.exists()) {
                    folder.mkdirs()
                }

                if (modelFiles.all {
                        val file = File(folder, it)
                        file.exists() && file.length() > 100_000
                    }) {
                    mainHandler.post {
                        onProgress(100)
                        onComplete(Result.success(folder))
                    }
                    return@thread
                }

                val expectedSizes = listOf(
                    13_000_000L,
                    90_000_000L,
                    820_000L
                )

                val totalExpected = expectedSizes.sum()
                var completedBytes = 0L

                for ((index, fileName) in modelFiles.withIndex()) {
                    val outputFile = File(folder, fileName)

                    if (outputFile.exists() &&
                        outputFile.length() > 100_000
                    ) {
                        completedBytes += expectedSizes[index]
                        continue
                    }

                    val tempFile = File(folder, "$fileName.part")

                    val connection =
                        URL(BASE_URL + fileName + "?download=true")
                            .openConnection() as HttpURLConnection

                    try {
                        connection.connectTimeout = 30000
                        connection.readTimeout = 120000
                        connection.requestMethod = "GET"
                        connection.instanceFollowRedirects = true

                        connection.connect()

                        if (connection.responseCode != 200) {
                            throw Exception(
                                "Download failed: HTTP ${connection.responseCode}"
                            )
                        }

                        connection.inputStream.use { input ->
                            FileOutputStream(tempFile).use { output ->
                                val buffer = ByteArray(64 * 1024)
                                var count: Int

                                while (input.read(buffer).also {
                                        count = it
                                    } != -1
                                ) {
                                    output.write(buffer, 0, count)

                                    val progressBytes =
                                        completedBytes + tempFile.length()

                                    val progress =
                                        ((progressBytes * 100) /
                                            totalExpected)
                                            .toInt()
                                            .coerceIn(0, 99)

                                    mainHandler.post {
                                        onProgress(progress)
                                    }
                                }
                            }
                        }
                    } finally {
                        connection.disconnect()
                    }

                    if (!tempFile.exists() ||
                        tempFile.length() < 100_000
                    ) {
                        throw Exception("Invalid model file: $fileName")
                    }

                    if (!tempFile.renameTo(outputFile)) {
                        throw Exception("Cannot save model: $fileName")
                    }

                    completedBytes += expectedSizes[index]
                }

                mainHandler.post {
                    onProgress(100)
                    onComplete(Result.success(folder))
                }

            } catch (e: Exception) {
                mainHandler.post {
                    onComplete(Result.failure(e))
                }
            }
        }
    }
}

