package com.voipassociates.sip.ui.settings.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voipassociates.sip.data.model.AccountEntity
import com.voipassociates.sip.data.repository.AccountRepository
import com.voipassociates.sip.sip.SipManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val repository: AccountRepository,
    private val sipManager: SipManager
) : ViewModel() {

    private val _isLoaded = MutableStateFlow(false)
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    val accounts: StateFlow<List<AccountEntity>> = repository.allAccounts
        .onEach { _isLoaded.value = true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val registrationStates = sipManager.registrationStates

    fun onSetDefault(account: AccountEntity) {
        viewModelScope.launch {
            repository.setDefault(account.id)
            sipManager.setDefaultAccount(account.id)
        }
    }

    fun onToggleEnabled(account: AccountEntity, enabled: Boolean) {
        viewModelScope.launch {
            repository.setEnabled(account.id, enabled)
            if (!enabled) {
                sipManager.unregisterAccount(account.id)
            }
        }
    }

    fun onDelete(account: AccountEntity) {
        viewModelScope.launch {
            sipManager.unregisterAccount(account.id)
            repository.delete(account)
        }
    }
}
