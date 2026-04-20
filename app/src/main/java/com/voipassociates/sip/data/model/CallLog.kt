package com.voipassociates.sip.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "call_logs")
data class CallLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val number: String,
    val contactName: String? = null,
    val type: CallType,
    val status: CallStatus,
    val startTime: Long,
    val endTime: Long? = null,
    val duration: Long = 0,
    val accountId: Long = 0
)

enum class CallType { INCOMING, OUTGOING }
enum class CallStatus { ANSWERED, MISSED, FAILED, REJECTED }
