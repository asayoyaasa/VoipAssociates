package com.voipassociates.sip.data.model

data class SipAccount(
    val id: Long = 0,
    val username: String,
    val password: String,
    val domain: String,
    val displayName: String = username,
    val port: Int = 5060
)

enum class SipServer(val host: String, val label: String) {
    SERVER_1("89.38.54.13", "Server 1"),
    SERVER_2("89.38.54.17", "Server 2");

    companion object {
        fun fromDomain(domain: String): SipServer? = entries.firstOrNull { it.host == domain }
        fun fromName(name: String): SipServer? = runCatching { valueOf(name) }.getOrNull()
    }
}

enum class CallState { IDLE, CALLING, RINGING, CONNECTED, ENDED, ERROR }
