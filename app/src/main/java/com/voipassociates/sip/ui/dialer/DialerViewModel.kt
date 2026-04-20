package com.voipassociates.sip.ui.dialer

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voipassociates.sip.data.prefs.AppSettings
import com.voipassociates.sip.sip.SipManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

@HiltViewModel
class DialerViewModel @Inject constructor(
    private val sipManager: SipManager,
    private val appSettings: AppSettings
) : ViewModel() {

    val activeAccountLabel = sipManager.activeAccountLabel

    val isRegistered: StateFlow<Boolean> = sipManager.registrationState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val dtmfEnabled: StateFlow<Boolean> = appSettings.dtmfEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val vibrationEnabled: StateFlow<Boolean> = appSettings.vibrationEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    private val _dialedNumber = MutableStateFlow("")
    val dialedNumber: StateFlow<String> = _dialedNumber.asStateFlow()

    private val toneGenerator = runCatching {
        ToneGenerator(AudioManager.STREAM_DTMF, 80)
    }.getOrNull()

    fun onDigit(digit: String) {
        _dialedNumber.update { it + digit }
        if (dtmfEnabled.value) {
            val toneType = dtmfToneFor(digit)
            if (toneType >= 0) toneGenerator?.startTone(toneType, 150)
        }
    }

    fun onDelete() {
        _dialedNumber.update { if (it.isNotEmpty()) it.dropLast(1) else it }
    }

    fun onCall() {
        val number = _dialedNumber.value.trim()
        if (number.isNotEmpty()) sipManager.call(number)
    }

    override fun onCleared() {
        super.onCleared()
        toneGenerator?.release()
    }

    private fun dtmfToneFor(digit: String): Int = when (digit) {
        "0" -> ToneGenerator.TONE_DTMF_0
        "1" -> ToneGenerator.TONE_DTMF_1
        "2" -> ToneGenerator.TONE_DTMF_2
        "3" -> ToneGenerator.TONE_DTMF_3
        "4" -> ToneGenerator.TONE_DTMF_4
        "5" -> ToneGenerator.TONE_DTMF_5
        "6" -> ToneGenerator.TONE_DTMF_6
        "7" -> ToneGenerator.TONE_DTMF_7
        "8" -> ToneGenerator.TONE_DTMF_8
        "9" -> ToneGenerator.TONE_DTMF_9
        "*" -> ToneGenerator.TONE_DTMF_S
        "#" -> ToneGenerator.TONE_DTMF_P
        else -> -1
    }
}
