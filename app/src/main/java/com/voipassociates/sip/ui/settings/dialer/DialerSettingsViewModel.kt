package com.voipassociates.sip.ui.settings.dialer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voipassociates.sip.data.prefs.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DialerSettingsViewModel @Inject constructor(
    private val appSettings: AppSettings
) : ViewModel() {

    val dtmfEnabled: StateFlow<Boolean> = appSettings.dtmfEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val vibrationEnabled: StateFlow<Boolean> = appSettings.vibrationEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setDtmfEnabled(enabled: Boolean) {
        viewModelScope.launch { appSettings.setDtmfEnabled(enabled) }
    }

    fun setVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch { appSettings.setVibrationEnabled(enabled) }
    }
}
