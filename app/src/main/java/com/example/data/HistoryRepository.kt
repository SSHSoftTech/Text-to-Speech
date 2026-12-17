package com.example.data

import kotlinx.coroutines.flow.Flow

class HistoryRepository(private val historyDao: HistoryDao) {
    val allHistory: Flow<List<HistoryEntity>> = historyDao.getAllHistory()

    suspend fun insert(entity: HistoryEntity): Long {
        return historyDao.insertHistory(entity)
    }

    suspend fun delete(entity: HistoryEntity) {
        historyDao.deleteHistory(entity)
    }

    suspend fun deleteById(id: Int) {
        historyDao.deleteHistoryById(id)
    }

    suspend fun clearAll() {
        historyDao.clearHistory()
    }
}
