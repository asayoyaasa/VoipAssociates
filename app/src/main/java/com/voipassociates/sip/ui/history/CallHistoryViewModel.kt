package com.voipassociates.sip.ui.history

import android.app.Application
import android.app.NotificationManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.voipassociates.sip.data.model.CallLog
import com.voipassociates.sip.data.model.CallStatus
import com.voipassociates.sip.data.model.CallType
import com.voipassociates.sip.data.repository.CallLogRepository
import com.voipassociates.sip.sip.SipManager
import com.voipassociates.sip.sip.SipService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class CallFilter { ALL, INCOMING, OUTGOING, MISSED }

@HiltViewModel
class CallHistoryViewModel @Inject constructor(
    application: Application,
    private val repository: CallLogRepository,
    private val sipManager: SipManager
) : AndroidViewModel(application) {

    init {
        // Dismiss the missed-call notification as soon as the history screen is opened.
        application.getSystemService(NotificationManager::class.java)
            .cancel(SipService.NOTIF_MISSED)
    }

    private val _filter = MutableStateFlow(CallFilter.ALL)
    val filter: StateFlow<CallFilter> = _filter.asStateFlow()

    val logs: StateFlow<List<CallLog>> = combine(repository.allLogs, _filter) { all, f ->
        when (f) {
            CallFilter.ALL -> all
            CallFilter.INCOMING -> all.filter { it.type == CallType.INCOMING }
            CallFilter.OUTGOING -> all.filter { it.type == CallType.OUTGOING }
            // [C9] Missed is a CallStatus, not a CallType — the old filter matched nothing.
            CallFilter.MISSED -> all.filter { it.status == CallStatus.MISSED }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setFilter(filter: CallFilter) {
        _filter.value = filter
    }

    fun onRedial(log: CallLog) {
        sipManager.call(log.number)
    }

    fun onDelete(log: CallLog) {
        viewModelScope.launch { repository.delete(log) }
    }

    fun onDeleteAll() {
        viewModelScope.launch { repository.deleteAll() }
    }
}
