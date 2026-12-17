package com.example.tts

import android.content.Context
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object TTSEngine {
    private const val TAG = "TTSEngine"
    private const val BASE_URL = "https://translate.google.com/translate_tts"
    
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    /**
     * Splits long text into smaller chunks compatible with the Translate TTS API.
     */
    fun segmentText(text: String, maxChunkSize: Int = 150): List<String> {
        if (text.isBlank()) return emptyList()
        val result = mutableListOf<String>()
        
        // Split by newlines first
        val lines = text.split("\n")
        for (line in lines) {
            val trimmedLine = line.trim()
            if (trimmedLine.isEmpty()) continue
            
            // Split by typical sentence boundaries: . ! ? ; or comma as fallback
            val subParts = trimmedLine.split(Regex("(?<=[.!?\\,;])"))
            var currentChunk = StringBuilder()
            
            for (part in subParts) {
                val trimmedPart = part.trim()
                if (trimmedPart.isEmpty()) continue
                
                if (currentChunk.length + trimmedPart.length + 1 <= maxChunkSize) {
                    if (currentChunk.isNotEmpty()) {
                        currentChunk.append(" ")
                    }
                    currentChunk.append(trimmedPart)
                } else {
                    if (currentChunk.isNotEmpty()) {
                        result.add(currentChunk.toString())
                        currentChunk = StringBuilder()
                    }
                    
                    // If a single part is still too long, split by words
                    if (trimmedPart.length > maxChunkSize) {
                        val words = trimmedPart.split(Regex("\\s+"))
                        for (word in words) {
                            if (currentChunk.length + word.length + 1 <= maxChunkSize) {
                                if (currentChunk.isNotEmpty()) {
                                    currentChunk.append(" ")
                                }
                                currentChunk.append(word)
                            } else {
                                if (currentChunk.isNotEmpty()) {
                                    result.add(currentChunk.toString())
                                    currentChunk = StringBuilder()
                                }
                                currentChunk.append(word)
                            }
                        }
                    } else {
                        currentChunk.append(trimmedPart)
                    }
                }
            }
            if (currentChunk.isNotEmpty()) {
                result.add(currentChunk.toString())
            }
        }
        return result.map { it.trim() }.filter { it.isNotEmpty() }
    }

    /**
     * Synthesizes text to a single MP3 file by downloading audio chunks and concatenating them.
     * Returns the output File on success, or throws an exception on failure.
     */
    suspend fun synthesize(
        context: Context,
        text: String,
        languageCode: String,
        outputFile: File
    ): File {
        val chunks = segmentText(text)
        if (chunks.isEmpty()) {
            throw IllegalArgumentException("Input text is empty or blank")
        }

        val cacheDir = File(context.cacheDir, "tts_chunks")
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }

        val downloadedFiles = mutableListOf<File>()

        try {
            for ((index, chunk) in chunks.withIndex()) {
                val encodedText = URLEncoder.encode(chunk, "UTF-8")
                // Google TTS Translate service endpoint
                val url = "$BASE_URL?ie=UTF-8&tl=$languageCode&client=tw-ob&q=$encodedText"

                Log.d(TAG, "Fetching chunk $index: '$chunk' from $url")

                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/91.0.4472.124 Safari/537.36")
                    .build()

                val response = client.newCall(request).execute()
                if (!response.isSuccessful) {
                    throw Exception("Failed to fetch audio for chunk $index. HTTP error code: ${response.code}")
                }

                val body = response.body ?: throw Exception("Null response body for chunk $index")
                val chunkFile = File(cacheDir, "chunk_$index.mp3")
                
                FileOutputStream(chunkFile).use { fos ->
                    body.byteStream().copyTo(fos)
                }
                
                downloadedFiles.add(chunkFile)
            }

            // Concatenate all downloaded MP3 chunks into the single destination file
            FileOutputStream(outputFile).use { outStream ->
                for (file in downloadedFiles) {
                    file.inputStream().use { inStream ->
                        inStream.copyTo(outStream)
                    }
                }
            }

            return outputFile
        } catch (e: Exception) {
            Log.e(TAG, "Error in synthesizeTTS: ${e.message}", e)
            throw e
        } finally {
            // Clean up temporary chunk files
            try {
                cacheDir.listFiles()?.forEach { file ->
                    file.delete()
                }
                cacheDir.delete()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to clean up cache: ${e.message}")
            }
        }
    }
}
