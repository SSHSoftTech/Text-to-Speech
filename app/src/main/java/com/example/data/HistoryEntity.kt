package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tts_history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val text: String,
    val languageCode: String,
    val languageName: String,
    val pitch: Float,
    val speed: Float,
    val audioPath: String,
    val timestamp: Long = System.currentTimeMillis()
)
