package com.voipassociates.sip.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.voipassociates.sip.data.model.AccountEntity
import com.voipassociates.sip.data.model.CallLog

@Database(
    entities = [AccountEntity::class, CallLog::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun callLogDao(): CallLogDao
}
