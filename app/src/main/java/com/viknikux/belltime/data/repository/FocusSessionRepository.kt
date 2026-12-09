package com.viknikux.belltime.data.repository

import com.viknikux.belltime.data.dao.FocusSessionDao
import com.viknikux.belltime.data.entity.FocusSession
import kotlinx.coroutines.flow.Flow

class FocusSessionRepository(private val dao: FocusSessionDao) {
    val session: Flow<FocusSession?> = dao.observe()
    suspend fun get(): FocusSession? = dao.get()
    suspend fun save(value: FocusSession) = dao.save(value)
}
