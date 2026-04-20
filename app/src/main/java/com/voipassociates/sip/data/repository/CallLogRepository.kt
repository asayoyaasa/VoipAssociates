package com.voipassociates.sip.data.repository

import com.voipassociates.sip.data.db.CallLogDao
import com.voipassociates.sip.data.model.CallLog
import com.voipassociates.sip.data.model.CallType
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CallLogRepository @Inject constructor(private val dao: CallLogDao) {
    val allLogs: Flow<List<CallLog>> = dao.getAll()

    fun getByType(type: CallType): Flow<List<CallLog>> = dao.getByType(type)

    suspend fun insert(log: CallLog): Long = dao.insert(log)

    suspend fun update(log: CallLog) = dao.update(log)

    suspend fun delete(log: CallLog) = dao.delete(log)

    suspend fun deleteAll() = dao.deleteAll()

    suspend fun countMissed(): Int = dao.countMissed()
}
