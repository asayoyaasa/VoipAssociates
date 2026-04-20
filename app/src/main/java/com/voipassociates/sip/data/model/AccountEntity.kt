package com.voipassociates.sip.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val username: String,
    val serverType: String,       // "SERVER_1", "SERVER_2", or "CUSTOM"
    val customDomain: String = "",
    val port: Int = 5060,
    val displayName: String = "",
    val isEnabled: Boolean = true,
    val isDefault: Boolean = false
) {
    val domain: String get() = when (serverType) {
        "SERVER_1" -> SipServer.SERVER_1.host
        "SERVER_2" -> SipServer.SERVER_2.host
        else       -> customDomain
    }

    val serverLabel: String get() = when (serverType) {
        "SERVER_1" -> SipServer.SERVER_1.label
        "SERVER_2" -> SipServer.SERVER_2.label
        else       -> customDomain
    }

    fun toSipAccount(password: String) = SipAccount(
        id = id,
        username = username,
        password = password,
        domain = domain,
        displayName = displayName.ifBlank { username },
        port = port
    )
}
