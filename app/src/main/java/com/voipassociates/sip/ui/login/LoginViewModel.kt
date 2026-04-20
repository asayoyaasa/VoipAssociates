package com.voipassociates.sip.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voipassociates.sip.data.model.AccountEntity
import com.voipassociates.sip.data.model.SipServer
import com.voipassociates.sip.data.repository.AccountRepository
import com.voipassociates.sip.sip.SipManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LoginUiState(
    val username: String = "",
    val password: String = "",
    val selectedServer: SipServer = SipServer.SERVER_1,
    val isConnecting: Boolean = false,
    val isRegistered: Boolean = false,
    val hasExistingAccounts: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val sipManager: SipManager,
    private val accountRepository: AccountRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    init {
        checkExistingAccounts()
        observeRegistration()
        observeRegistrationError()
    }

    private fun checkExistingAccounts() {
        viewModelScope.launch {
            val count = accountRepository.count()
            if (count > 0) {
                _uiState.update { it.copy(hasExistingAccounts = true) }
            }
        }
    }

    private fun observeRegistration() {
        viewModelScope.launch {
            sipManager.registrationState.collect { registered ->
                _uiState.update { it.copy(isRegistered = registered, isConnecting = false) }
            }
        }
    }

    private fun observeRegistrationError() {
        viewModelScope.launch {
            sipManager.registrationError.collect { message ->
                if (message != null) {
                    _uiState.update { it.copy(isConnecting = false, error = message) }
                }
            }
        }
    }

    fun onConnect(username: String, password: String, server: SipServer) {
        viewModelScope.launch {
            _uiState.update { it.copy(isConnecting = true, error = null) }
            val entity = AccountEntity(
                username = username.trim(),
                serverType = server.name,
                displayName = username.trim(),
                isDefault = true
            )
            val id = accountRepository.save(entity, password)
            val sipAccount = entity.copy(id = id).toSipAccount(password)
            sipManager.addAndRegister(sipAccount)
        }
    }

    fun onServerSelected(server: SipServer) {
        _uiState.update { it.copy(selectedServer = server) }
    }
}
