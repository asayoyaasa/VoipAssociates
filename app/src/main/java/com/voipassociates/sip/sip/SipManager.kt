package com.voipassociates.sip.sip

import android.content.Context
import com.voipassociates.sip.data.model.CallState
import com.voipassociates.sip.data.model.SipAccount
import com.voipassociates.sip.data.model.SipServer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SipManager @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val wrapper = PjSipWrapper(context).also { w ->
        w.onRegistrationChanged = { id, registered ->
            val current = _registrationStates.value.toMutableMap()
            current[id] = registered
            _registrationStates.value = current
            if (registered) {
                val errors = _registrationErrors.value.toMutableMap()
                errors.remove(id)
                _registrationErrors.value = errors
            }
            // Legacy single-account state: any account registered = true
            _registrationState.value = current.values.any { it }
        }
        w.onRegistrationError = { id, message ->
            val errors = _registrationErrors.value.toMutableMap()
            errors[id] = message
            _registrationErrors.value = errors
            _registrationError.value = message
        }
        w.onCallState = { state ->
            _callState.value = state
            if (state == CallState.ENDED || state == CallState.ERROR) {
                _incomingCaller.value = null
                _incomingAccountId.value = null
                _remoteParty.value = null
                w.restoreAudio()  // [C4] Restore AudioManager state after every call.
            }
        }
        w.onCallError = { reason -> _callError.value = reason }
        w.onIncomingCall = { caller, accountId ->
            _incomingCaller.value = caller
            _incomingAccountId.value = accountId
            _remoteParty.value = caller
        }
    }

    // Multi-account state
    private val _registrationStates = MutableStateFlow<Map<Long, Boolean>>(emptyMap())
    val registrationStates: StateFlow<Map<Long, Boolean>> = _registrationStates.asStateFlow()

    private val _registrationErrors = MutableStateFlow<Map<Long, String>>(emptyMap())
    val registrationErrors: StateFlow<Map<Long, String>> = _registrationErrors.asStateFlow()

    private val _defaultAccountId = MutableStateFlow<Long?>(null)
    val defaultAccountId: StateFlow<Long?> = _defaultAccountId.asStateFlow()

    // Legacy single-account compat (used by older UI components)
    private val _registrationState = MutableStateFlow(false)
    val registrationState: StateFlow<Boolean> = _registrationState.asStateFlow()

    private val _registrationError = MutableStateFlow<String?>(null)
    val registrationError: StateFlow<String?> = _registrationError.asStateFlow()

    private val _callState = MutableStateFlow(CallState.IDLE)
    val callState: StateFlow<CallState> = _callState.asStateFlow()

    private val _incomingCaller = MutableStateFlow<String?>(null)
    val incomingCaller: StateFlow<String?> = _incomingCaller.asStateFlow()

    private val _incomingAccountId = MutableStateFlow<Long?>(null)
    val incomingAccountId: StateFlow<Long?> = _incomingAccountId.asStateFlow()

    private val _activeServer = MutableStateFlow<SipServer?>(null)
    val activeServer: StateFlow<SipServer?> = _activeServer.asStateFlow()

    private val _activeAccountLabel = MutableStateFlow<String?>(null)
    val activeAccountLabel: StateFlow<String?> = _activeAccountLabel.asStateFlow()

    private val _remoteParty = MutableStateFlow<String?>(null)
    val remoteParty: StateFlow<String?> = _remoteParty.asStateFlow()

    private val _callError = MutableStateFlow<String?>(null)
    val callError: StateFlow<String?> = _callError.asStateFlow()

    private val registeredAccounts = mutableMapOf<Long, SipAccount>()

    fun getAccountLabel(id: Long): String? =
        registeredAccounts[id]?.let { it.displayName.ifBlank { it.username } }

    fun initialize() = wrapper.initialize()

    fun registerAll(accounts: List<SipAccount>) {
        accounts.forEach { addAndRegister(it) }
        accounts.find { it.id == _defaultAccountId.value }
            ?.let { wrapper.setDefaultAccount(it.id) }
    }

    fun addAndRegister(account: SipAccount) {
        if (account.id in registeredAccounts) return
        registeredAccounts[account.id] = account
        wrapper.createAccount(account.id, account)
        if (_defaultAccountId.value == null) {
            _defaultAccountId.value = account.id
            wrapper.setDefaultAccount(account.id)
            _activeServer.value = SipServer.fromDomain(account.domain)
            _activeAccountLabel.value = account.displayName.ifBlank { account.username }
        }
    }

    fun setDefaultAccount(id: Long) {
        _defaultAccountId.value = id
        wrapper.setDefaultAccount(id)
        registeredAccounts[id]?.let {
            _activeServer.value = SipServer.fromDomain(it.domain)
            _activeAccountLabel.value = it.displayName.ifBlank { it.username }
        }
    }

    fun unregisterAccount(id: Long) {
        wrapper.unregisterAccount(id)
        registeredAccounts.remove(id)
        if (_defaultAccountId.value == id) {
            val next = registeredAccounts.keys.firstOrNull()
            _defaultAccountId.value = next
            if (next != null) wrapper.setDefaultAccount(next)
            else {
                _registrationState.value = false
                _activeServer.value = null
                _activeAccountLabel.value = null
            }
        }
    }

    fun reRegisterAll() {
        val accounts = registeredAccounts.values.toList()
        wrapper.unregisterAll()
        registeredAccounts.clear()
        accounts.forEach { addAndRegister(it) }
    }

    fun call(number: String) {
        val id = _defaultAccountId.value ?: return
        val account = registeredAccounts[id] ?: return
        _callError.value = null
        val destination = "sip:$number@${account.domain}"
        if (wrapper.makeCall(destination)) {
            _remoteParty.value = number
            _callState.value = CallState.CALLING
        }
    }

    fun answer() {
        wrapper.answerCall()
        _incomingCaller.value = null
    }

    fun hangup() {
        wrapper.hangupCall()
        wrapper.restoreAudio()  // [C4] Restore here too — the explicit state assignment below
        _callState.value = CallState.ENDED  // bypasses the onCallState callback path.
        _incomingCaller.value = null
        _remoteParty.value = null
    }

    fun hold() = wrapper.holdCall()

    fun resume() = wrapper.resumeCall()

    fun transfer(dest: String) {
        val id = _defaultAccountId.value ?: return
        val account = registeredAccounts[id] ?: return
        wrapper.transferCall(dest, account.domain)
    }

    fun sendDtmf(digit: Char) = wrapper.sendDtmf(digit)

    fun toggleMute(muted: Boolean) = wrapper.setMute(muted)

    fun toggleSpeaker(on: Boolean) = wrapper.setSpeaker(on)

    fun setEnabledCodecs(codecs: Set<String>) = wrapper.setEnabledCodecs(codecs)

    fun setCodecOrder(orderedMimeTypes: List<String>) = wrapper.setCodecOrder(orderedMimeTypes)

    fun getAudioCodecs(): List<Pair<String, Boolean>> = wrapper.getAudioCodecs()

    fun destroy() = wrapper.destroy()
}
