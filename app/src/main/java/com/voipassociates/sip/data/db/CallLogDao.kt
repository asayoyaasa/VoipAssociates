package com.voipassociates.sip.data.db

import androidx.room.*
import com.voipassociates.sip.data.model.CallLog
import com.voipassociates.sip.data.model.CallType
import kotlinx.coroutines.flow.Flow

@Dao
interface CallLogDao {
    @Query("SELECT * FROM call_logs ORDER BY startTime DESC")
    fun getAll(): Flow<List<CallLog>>

    @Query("SELECT * FROM call_logs WHERE type = :type ORDER BY startTime DESC")
    fun getByType(type: CallType): Flow<List<CallLog>>

    @Insert
    suspend fun insert(log: CallLog): Long

    @Update
    suspend fun update(log: CallLog)

    @Delete
    suspend fun delete(log: CallLog)

    @Query("DELETE FROM call_logs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM call_logs")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM call_logs WHERE status = 'MISSED' AND type = 'INCOMING'")
    suspend fun countMissed(): Int
}
