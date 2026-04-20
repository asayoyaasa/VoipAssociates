package com.voipassociates.sip.ui.settings.audio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voipassociates.sip.data.prefs.AppSettings
import com.voipassociates.sip.sip.SipManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AudioSettingsViewModel @Inject constructor(
    private val appSettings: AppSettings,
    private val sipManager: SipManager
) : ViewModel() {

    private val _codecs = MutableStateFlow<List<Pair<String, Boolean>>>(emptyList())
    val codecs: StateFlow<List<Pair<String, Boolean>>> = _codecs.asStateFlow()

    init {
        loadCodecs()
    }

    private fun loadCodecs() {
        viewModelScope.launch {
            val rawCodecs = sipManager.getAudioCodecs().distinctBy { it.first }
            appSettings.codecOrder.collect { savedOrder ->
                _codecs.value = if (savedOrder.isEmpty()) {
                    rawCodecs
                } else {
                    val codecMap = rawCodecs.toMap()
                    val ordered = savedOrder.mapNotNull { name ->
                        codecMap[name]?.let { name to it }
                    }
                    val remaining = rawCodecs.filter { (name, _) -> name !in savedOrder }
                    ordered + remaining
                }
            }
        }
    }

    fun onToggleCodec(mimeType: String, enabled: Boolean) {
        val updated = _codecs.value.map { (name, on) ->
            if (name == mimeType) name to enabled else name to on
        }
        _codecs.value = updated
        applyToSipManager(updated)
    }

    fun moveCodecUp(index: Int) {
        if (index <= 0) return
        val list = _codecs.value.toMutableList()
        val temp = list[index - 1]
        list[index - 1] = list[index]
        list[index] = temp
        _codecs.value = list
        applyToSipManager(list)
        saveOrder(list)
    }

    fun moveCodecDown(index: Int) {
        val list = _codecs.value
        if (index >= list.size - 1) return
        val mutable = list.toMutableList()
        val temp = mutable[index + 1]
        mutable[index + 1] = mutable[index]
        mutable[index] = temp
        _codecs.value = mutable
        applyToSipManager(mutable)
        saveOrder(mutable)
    }

    private fun applyToSipManager(codecs: List<Pair<String, Boolean>>) {
        val enabledSet = codecs.filter { it.second }.map { it.first }.toSet()
        sipManager.setEnabledCodecs(enabledSet)
        sipManager.setCodecOrder(codecs.map { it.first })
        viewModelScope.launch { appSettings.setEnabledCodecs(enabledSet) }
    }

    private fun saveOrder(codecs: List<Pair<String, Boolean>>) {
        viewModelScope.launch { appSettings.setCodecOrder(codecs.map { it.first }) }
    }
}
