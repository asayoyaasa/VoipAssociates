package com.voipassociates.sip.ui.settings.accounts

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

data class AddEditUiState(
    val username: String = "",
    val password: String = "",
    val displayName: String = "",
    val serverType: String = SipServer.SERVER_1.name,
    val customDomain: String = "",
    val port: Int = 5060,
    val isDefault: Boolean = false,
    val isSaving: Boolean = false,
    val saved: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class AddEditAccountViewModel @Inject constructor(
    private val repository: AccountRepository,
    private val sipManager: SipManager
) : ViewModel() {

    private val _state = MutableStateFlow(AddEditUiState())
    val state: StateFlow<AddEditUiState> = _state.asStateFlow()

    private var editingId: Long? = null

    fun loadAccount(id: Long) {
        editingId = id
        viewModelScope.launch {
            val entity = repository.getById(id) ?: return@launch
            _state.update {
                it.copy(
                    username = entity.username,
                    displayName = entity.displayName,
                    serverType = entity.serverType,
                    customDomain = entity.customDomain,
                    port = entity.port,
                    isDefault = entity.isDefault
                )
            }
        }
    }

    fun onUsernameChange(v: String) = _state.update { it.copy(username = v) }
    fun onPasswordChange(v: String) = _state.update { it.copy(password = v) }
    fun onDisplayNameChange(v: String) = _state.update { it.copy(displayName = v) }
    fun onServerTypeChange(v: String) = _state.update { it.copy(serverType = v) }
    fun onCustomDomainChange(v: String) = _state.update { it.copy(customDomain = v) }
    fun onPortChange(v: Int) = _state.update { it.copy(port = v) }
    fun onSetDefault(v: Boolean) = _state.update { it.copy(isDefault = v) }

    fun onSave() {
        val s = _state.value
        if (s.username.isBlank() || (editingId == null && s.password.isBlank())) {
            _state.update { it.copy(error = "Username and password are required") }
            return
        }
        _state.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                val id = editingId
                if (id == null) {
                    val entity = AccountEntity(
                        username = s.username.trim(),
                        serverType = s.serverType,
                        customDomain = s.customDomain,
                        port = s.port,
                        displayName = s.displayName.ifBlank { s.username.trim() },
                        isDefault = s.isDefault || repository.count() == 0
                    )
                    val newId = repository.save(entity, s.password)
                    val sipAccount = entity.copy(id = newId).toSipAccount(s.password)
                    sipManager.addAndRegister(sipAccount)
                } else {
                    val existing = repository.getById(id) ?: return@launch
                    val updated = existing.copy(
                        username = s.username.trim(),
                        serverType = s.serverType,
                        customDomain = s.customDomain,
                        port = s.port,
                        displayName = s.displayName.ifBlank { s.username.trim() },
                        isDefault = s.isDefault
                    )
                    val pwdToSave = s.password.takeIf { it.isNotBlank() }
                    repository.update(updated, pwdToSave)
                    val finalPwd = pwdToSave ?: repository.loadPassword(id)
                    if (finalPwd != null) {
                        sipManager.unregisterAccount(id)
                        sipManager.addAndRegister(updated.toSipAccount(finalPwd))
                    }
                    if (s.isDefault) {
                        sipManager.setDefaultAccount(id)
                    }
                }
                _state.update { it.copy(isSaving = false, saved = true) }
            } catch (e: Exception) {
                _state.update { it.copy(isSaving = false, error = e.message) }
            }
        }
    }
}
