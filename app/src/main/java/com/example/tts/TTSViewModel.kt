package com.example.tts

import android.app.Application
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.HistoryEntity
import com.example.data.HistoryRepository
import com.example.data.Language
import com.example.utils.AudioExporter
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.io.File

class TTSViewModel(application: Application) : AndroidViewModel(application) {
    private val TAG = "TTSViewModel"
    
    private val database = AppDatabase.getDatabase(application)
    private val repository = HistoryRepository(database.historyDao())

    // UI Input States
    val inputText = MutableStateFlow("")
    val selectedLanguage = MutableStateFlow(Language.SUPPORTED_LANGUAGES[0]) // Default is English (US)
    val pitch = MutableStateFlow(1.0f)
    val speed = MutableStateFlow(1.0f)

    // Active Generation State
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage

    private val _successMessage = MutableStateFlow<String?>(null)
    val successMessage: StateFlow<String?> = _successMessage

    // Playback States
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying

    private val _playbackProgress = MutableStateFlow(0.0f)
    val playbackProgress: StateFlow<Float> = _playbackProgress

    private val _playbackPosition = MutableStateFlow(0)
    val playbackPosition: StateFlow<Int> = _playbackPosition

    private val _playbackDuration = MutableStateFlow(0)
    val playbackDuration: StateFlow<Int> = _playbackDuration

    private val _playingHistoryId = MutableStateFlow<Int?>(null)
    val playingHistoryId: StateFlow<Int?> = _playingHistoryId

    // References
    private var mediaPlayer: MediaPlayer? = null
    private var currentActiveFile: File? = null
    private var progressJob: Job? = null

    // Room Database flow
    val historyList: StateFlow<List<HistoryEntity>> = repository.allHistory
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    init {
        // Initialize sample text for selected language
        setSampleTextForLanguage(Language.SUPPORTED_LANGUAGES[0])
    }

    fun setInputText(text: String) {
        inputText.value = text
    }

    fun setSelectedLanguage(language: Language) {
        selectedLanguage.value = language
        setSampleTextForLanguage(language)
    }

    fun setPitch(value: Float) {
        pitch.value = value
        // Dynamically adjust pitch if playing active audio
        if (_isPlaying.value && _playingHistoryId.value == null) {
            updatePlaybackParams()
        }
    }

    fun setSpeed(value: Float) {
        speed.value = value
        // Dynamically adjust speed if playing active audio
        if (_isPlaying.value && _playingHistoryId.value == null) {
            updatePlaybackParams()
        }
    }

    private fun setSampleTextForLanguage(language: Language) {
        // Only set sample if input text is currently blank
        if (inputText.value.isNotBlank()) return

        val sample = when (language.code) {
            "en", "en-gb" -> "Hello! Welcome to SpeakEasy Text to Speech. You can customize the voice pitch and speed settings using the sliders below."
            "ha" -> "Sannu! Barka da zuwa SpeakEasy. Wannan tsari ne mai sauki na juya rubutu zuwa murya cikin harshen Hausa."
            "ar" -> "مرحباً بكم في تطبيق تحويل النص إلى كلام. يمكنك تخصيص درجة الصوت والسرعة بسهولة تامة."
            "fr" -> "Bonjour! Bienvenue dans SpeakEasy. Ce système convertit facilement votre texte en parole de haute qualité."
            "es" -> "¡Hola! Bienvenido a SpeakEasy. Convierte cualquier texto en voz de forma rápida y sencilla."
            "de" -> "Hallo! Willkommen bei SpeakEasy. Konvertieren Sie jeden Text ganz einfach in hochwertige Sprache."
            "hi" -> "नमस्ते! स्पीकइजी में आपका स्वागत है। आप नीचे दिए गए स्लाइडर्स का उपयोग करके आवाज की गति और पिच को बदल सकते हैं।"
            "ur" -> "ہیلو! سپیک ایزی میں خوش آمدید۔ آپ آواز کی پچ اور رفتار کو اپنی مرضی کے مطابق ترتیب دے سکتے ہیں۔"
            "sw" -> "Jambo! Karibu kwenye SpeakEasy. Unaweza kuboresha na kubadilisha maandishi kuwa sauti ya Kiswahili."
            "yo" -> "Pẹlẹ o! Kaabọ si SpeakEasy. O le sọ ọrọ rẹ di ohun afetigbọ ni ede Yoruba."
            "ig" -> "Nnọọ! Nabata na SpeakEasy. I nwere ike ịgbanwe ederede gị ka ọ bụrụ olu n'asụsụ Igbo."
            else -> "Welcome! Enter your text here and press Speak to convert it to high-quality audio."
        }
        inputText.value = sample
    }

    fun clearMessages() {
        _errorMessage.value = null
        _successMessage.value = null
    }

    /**
     * Synthesizes and plays the text entered in the input field.
     */
    fun speakActiveText() {
        val text = inputText.value
        if (text.isBlank()) {
            _errorMessage.value = "Please enter some text first"
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                // If currently playing the active text, toggle play/pause
                if (_isPlaying.value && _playingHistoryId.value == null) {
                    withContext(Dispatchers.Main) {
                        pausePlayback()
                    }
                    return@launch
                }

                // If paused active text, resume
                if (mediaPlayer != null && _playingHistoryId.value == null && currentActiveFile != null) {
                    withContext(Dispatchers.Main) {
                        resumePlayback()
                    }
                    return@launch
                }

                _isLoading.value = true
                _errorMessage.value = null

                // Synthesize file to temporary location
                val tempFile = File(getApplication<Application>().cacheDir, "speak_active_temp.mp3")
                if (tempFile.exists()) {
                    tempFile.delete()
                }

                val langCode = selectedLanguage.value.code
                TTSEngine.synthesize(getApplication(), text, langCode, tempFile)

                currentActiveFile = tempFile
                _playingHistoryId.value = null

                withContext(Dispatchers.Main) {
                    _isLoading.value = false
                    playAudioFile(tempFile, pitch.value, speed.value)
                }

            } catch (e: Exception) {
                Log.e(TAG, "Speech synthesis failed", e)
                withContext(Dispatchers.Main) {
                    _isLoading.value = false
                    _errorMessage.value = "Network error. Please check your internet connection."
                }
            }
        }
    }

    /**
     * Synthesizes the active text and exports/saves it to database history.
     */
    fun exportAndSaveToHistory() {
        val text = inputText.value
        if (text.isBlank()) {
            _errorMessage.value = "Please enter some text first"
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                _isLoading.value = true
                _errorMessage.value = null

                val timestamp = System.currentTimeMillis()
                val filename = "speakeasy_$timestamp.mp3"
                val audioDir = File(getApplication<Application>().filesDir, "audio_history")
                if (!audioDir.exists()) {
                    audioDir.mkdirs()
                }

                val targetFile = File(audioDir, filename)
                val lang = selectedLanguage.value

                TTSEngine.synthesize(getApplication(), text, lang.code, targetFile)

                // Save to database
                val entity = HistoryEntity(
                    text = text,
                    languageCode = lang.code,
                    languageName = lang.name,
                    pitch = pitch.value,
                    speed = speed.value,
                    audioPath = targetFile.absolutePath,
                    timestamp = timestamp
                )

                repository.insert(entity)

                withContext(Dispatchers.Main) {
                    _isLoading.value = false
                    _successMessage.value = "Saved to History!"
                }

            } catch (e: Exception) {
                Log.e(TAG, "Export/Save failed", e)
                withContext(Dispatchers.Main) {
                    _isLoading.value = false
                    _errorMessage.value = "Failed to export. Check your internet connection."
                }
            }
        }
    }

    /**
     * Plays a previously saved history item.
     */
    fun playHistoryItem(item: HistoryEntity) {
        val file = File(item.audioPath)
        if (!file.exists()) {
            _errorMessage.value = "Saved audio file not found. It might have been deleted."
            return
        }

        // If this history item is already playing, pause/toggle it
        if (_isPlaying.value && _playingHistoryId.value == item.id) {
            pausePlayback()
            return
        }

        // If this history item is loaded but paused, resume
        if (mediaPlayer != null && _playingHistoryId.value == item.id) {
            resumePlayback()
            return
        }

        _playingHistoryId.value = item.id
        playAudioFile(file, item.pitch, item.speed)
    }

    private fun playAudioFile(file: File, filePitch: Float, fileSpeed: Float) {
        try {
            stopPlaybackAndReset()

            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                
                // Set playback parameters (pitch and speed)
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        playbackParams = PlaybackParams().apply {
                            pitch = filePitch
                            speed = fileSpeed
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error setting PlaybackParams: ${e.message}")
                }

                setOnCompletionListener {
                    _isPlaying.value = false
                    _playbackProgress.value = 0.0f
                    _playbackPosition.value = 0
                    stopProgressPoll()
                }

                start()
            }

            _isPlaying.value = true
            _playbackDuration.value = mediaPlayer?.duration ?: 0
            startProgressPoll()

        } catch (e: Exception) {
            Log.e(TAG, "Error playing audio file", e)
            _errorMessage.value = "Playback failed"
            _isPlaying.value = false
        }
    }

    fun pausePlayback() {
        try {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) {
                    mp.pause()
                    _isPlaying.value = false
                    stopProgressPoll()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Pause failed", e)
        }
    }

    fun resumePlayback() {
        try {
            mediaPlayer?.let { mp ->
                if (!mp.isPlaying) {
                    // Re-apply playback params because Android's MediaPlayer sometimes resets them on pause/resume
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        val currentPitch = if (_playingHistoryId.value != null) {
                            historyList.value.find { it.id == _playingHistoryId.value }?.pitch ?: 1.0f
                        } else {
                            pitch.value
                        }
                        val currentSpeed = if (_playingHistoryId.value != null) {
                            historyList.value.find { it.id == _playingHistoryId.value }?.speed ?: 1.0f
                        } else {
                            speed.value
                        }
                        try {
                            mp.playbackParams = PlaybackParams().apply {
                                pitch = currentPitch
                                speed = currentSpeed
                            }
                        } catch (ex: Exception) {
                            Log.e(TAG, "Resuming playback params failed: ${ex.message}")
                        }
                    }
                    mp.start()
                    _isPlaying.value = true
                    startProgressPoll()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Resume failed", e)
        }
    }

    fun seekTo(progress: Float) {
        mediaPlayer?.let { mp ->
            val duration = mp.duration
            if (duration > 0) {
                val msec = (progress * duration).toInt()
                mp.seekTo(msec)
                _playbackPosition.value = msec
                _playbackProgress.value = progress
            }
        }
    }

    private fun updatePlaybackParams() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            mediaPlayer?.let { mp ->
                try {
                    val isMpPlaying = mp.isPlaying
                    mp.playbackParams = PlaybackParams().apply {
                        pitch = this@TTSViewModel.pitch.value
                        speed = this@TTSViewModel.speed.value
                    }
                    // In some Android versions, setting PlaybackParams pauses the media player, so we need to restart it if it was playing.
                    if (isMpPlaying && !mp.isPlaying) {
                        mp.start()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Dynamic playback param update failed: ${e.message}")
                }
            }
        }
    }

    private fun startProgressPoll() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch(Dispatchers.Main) {
            while (isActive) {
                mediaPlayer?.let { mp ->
                    try {
                        if (mp.isPlaying) {
                            val pos = mp.currentPosition
                            val dur = mp.duration
                            if (dur > 0) {
                                _playbackPosition.value = pos
                                _playbackProgress.value = pos.toFloat() / dur
                            }
                        }
                    } catch (e: Exception) {
                        // ignore if media player gets released mid-loop
                    }
                }
                delay(150)
            }
        }
    }

    private fun stopProgressPoll() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun stopPlaybackAndReset() {
        stopProgressPoll()
        try {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) {
                    mp.stop()
                }
                mp.release()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Release failed", e)
        }
        mediaPlayer = null
        _isPlaying.value = false
    }

    /**
     * Share historical item or active item.
     */
    fun shareItem(item: HistoryEntity) {
        val file = File(item.audioPath)
        if (file.exists()) {
            AudioExporter.shareAudioFile(getApplication(), file, "Share: ${item.text.take(20)}")
        } else {
            _errorMessage.value = "File not found"
        }
    }

    fun shareActiveFile() {
        currentActiveFile?.let { file ->
            if (file.exists()) {
                AudioExporter.shareAudioFile(getApplication(), file, "Share: ${inputText.value.take(20)}")
            } else {
                _errorMessage.value = "No active speech audio. Please tap play first."
            }
        } ?: run {
            _errorMessage.value = "No active speech audio. Please tap play first."
        }
    }

    /**
     * Export file to the device's public Download folder.
     */
    fun exportToSystemDownloads(item: HistoryEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(item.audioPath)
            if (file.exists()) {
                val displayName = sanitizeFileName(item.text)
                val uri = AudioExporter.exportAudioToDownloads(getApplication(), file, displayName)
                withContext(Dispatchers.Main) {
                    if (uri != null) {
                        _successMessage.value = "Exported successfully to Downloads!"
                    } else {
                        _errorMessage.value = "Failed to export file to Downloads"
                    }
                }
            } else {
                withContext(Dispatchers.Main) {
                    _errorMessage.value = "Audio file not found"
                }
            }
        }
    }

    fun exportActiveToSystemDownloads() {
        val file = currentActiveFile
        if (file != null && file.exists()) {
            viewModelScope.launch(Dispatchers.IO) {
                val displayName = sanitizeFileName(inputText.value)
                val uri = AudioExporter.exportAudioToDownloads(getApplication(), file, displayName)
                withContext(Dispatchers.Main) {
                    if (uri != null) {
                        _successMessage.value = "Exported successfully to Downloads!"
                    } else {
                        _errorMessage.value = "Failed to export file to Downloads"
                    }
                }
            }
        } else {
            _errorMessage.value = "No active speech audio. Please tap play first."
        }
    }

    private fun sanitizeFileName(text: String, maxLength: Int = 20): String {
        val clean = text.trim()
            .replace(Regex("[^a-zA-Z0-9\\s]"), "") // Alphanumeric & spaces
            .replace(Regex("\\s+"), "_") // Spaces to underscores
        val name = if (clean.length > maxLength) clean.substring(0, maxLength) else clean
        return if (name.isBlank()) "speakeasy_audio" else "speakeasy_$name"
    }

    fun deleteHistoryItem(item: HistoryEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            // Stop playback if we are deleting the playing history item
            if (_playingHistoryId.value == item.id) {
                withContext(Dispatchers.Main) {
                    stopPlaybackAndReset()
                }
            }

            // Delete local file
            val file = File(item.audioPath)
            if (file.exists()) {
                file.delete()
            }

            // Delete db record
            repository.delete(item)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                stopPlaybackAndReset()
            }
            
            // Delete all files in directory
            val audioDir = File(getApplication<Application>().filesDir, "audio_history")
            if (audioDir.exists()) {
                audioDir.listFiles()?.forEach { file ->
                    file.delete()
                }
            }
            
            repository.clearAll()
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopPlaybackAndReset()
    }
}
