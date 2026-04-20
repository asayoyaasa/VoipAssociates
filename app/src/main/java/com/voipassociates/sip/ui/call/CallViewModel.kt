package com.voipassociates.sip.ui.call

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voipassociates.sip.data.model.CallState
import com.voipassociates.sip.data.prefs.AppSettings
import com.voipassociates.sip.sip.SipManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CallViewModel @Inject constructor(
    private val sipManager: SipManager,
    private val appSettings: AppSettings
) : ViewModel() {

    val callState: StateFlow<CallState> = sipManager.callState
        .stateIn(viewModelScope, SharingStarted.Eagerly, CallState.IDLE)

    val remoteParty: StateFlow<String?> = sipManager.remoteParty
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val callError: StateFlow<String?> = sipManager.callError
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val vibrationEnabled: StateFlow<Boolean> = appSettings.vibrationEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isSpeaker = MutableStateFlow(false)
    val isSpeaker: StateFlow<Boolean> = _isSpeaker.asStateFlow()

    private val _isOnHold = MutableStateFlow(false)
    val isOnHold: StateFlow<Boolean> = _isOnHold.asStateFlow()

    private val _callDuration = MutableStateFlow("00:00")
    val callDuration: StateFlow<String> = _callDuration.asStateFlow()

    // [H7] Named job so the timer can be cancelled explicitly when the call ends
    // rather than running as a detached while(true) loop.
    private var timerJob: Job? = null

    init {
        // [H7] Observe call state and start/stop the timer reactively instead of
        // looping unconditionally from init. Avoids idle CPU spin between calls.
        viewModelScope.launch {
            callState.collect { state ->
                when (state) {
                    CallState.CONNECTED -> startCallTimer()
                    CallState.ENDED, CallState.ERROR, CallState.IDLE -> timerJob?.cancel()
                    else -> Unit
                }
            }
        }
    }

    // [H7] Timer only runs while the coroutine is active; `while (isActive)` allows
    // structured cancellation to stop it cleanly without relying on a break condition.
    private fun startCallTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            var seconds = 0
            while (isActive) {
                delay(1_000)
                if (!_isOnHold.value) {
                    seconds++
                    _callDuration.value = "%02d:%02d".format(seconds / 60, seconds % 60)
                }
            }
        }
    }

    fun onHangup() = sipManager.hangup()

    fun onToggleMute() {
        val muted = !_isMuted.value
        _isMuted.update { muted }
        sipManager.toggleMute(muted)
    }

    fun onToggleSpeaker() {
        val on = !_isSpeaker.value
        _isSpeaker.update { on }
        sipManager.toggleSpeaker(on)
    }

    fun onHold() {
        sipManager.hold()
        _isOnHold.value = true
    }

    fun onResume() {
        sipManager.resume()
        _isOnHold.value = false
    }

    fun onTransfer(destination: String) {
        sipManager.transfer(destination)
    }

    fun onAnswer() = sipManager.answer()

    fun onSendDtmf(digit: Char) = sipManager.sendDtmf(digit)
}
