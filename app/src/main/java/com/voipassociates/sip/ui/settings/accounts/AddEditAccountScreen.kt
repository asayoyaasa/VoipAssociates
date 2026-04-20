package com.voipassociates.sip.ui.settings.accounts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voipassociates.sip.R
import com.voipassociates.sip.data.model.SipServer

private enum class PortError { REQUIRED, INVALID, RANGE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditAccountScreen(
    accountId: Long?,
    onSaved: () -> Unit,
    onBack: () -> Unit,
    viewModel: AddEditAccountViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var serverMenuExpanded by remember { mutableStateOf(false) }
    var passwordVisible by remember { mutableStateOf(false) }

    var portText by remember { mutableStateOf(state.port.toString()) }

    val portErrorKind: PortError? = remember(portText) {
        val v = portText.toIntOrNull()
        when {
            portText.isBlank() -> PortError.REQUIRED
            v == null -> PortError.INVALID
            v !in 1..65535 -> PortError.RANGE
            else -> null
        }
    }
    val portError: String? = when (portErrorKind) {
        PortError.REQUIRED -> stringResource(R.string.account_port_error_required)
        PortError.INVALID  -> stringResource(R.string.account_port_error_invalid)
        PortError.RANGE    -> stringResource(R.string.account_port_error_range)
        null               -> null
    }

    LaunchedEffect(accountId) {
        if (accountId != null) viewModel.loadAccount(accountId)
    }

    LaunchedEffect(state.saved) {
        if (state.saved) onSaved()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (accountId == null) R.string.account_add_title
                            else R.string.account_edit_title
                        )
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
                .imePadding()
        ) {
            OutlinedTextField(
                value = state.username,
                onValueChange = viewModel::onUsernameChange,
                label = { Text(stringResource(R.string.account_username)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = state.password,
                onValueChange = viewModel::onPasswordChange,
                label = {
                    Text(
                        stringResource(
                            if (accountId != null) R.string.account_password_keep
                            else R.string.account_password
                        )
                    )
                },
                singleLine = true,
                visualTransformation = if (passwordVisible) VisualTransformation.None
                                       else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Filled.VisibilityOff
                                          else Icons.Filled.Visibility,
                            contentDescription = stringResource(
                                if (passwordVisible) R.string.account_password_hide
                                else R.string.account_password_show
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            )

            OutlinedTextField(
                value = state.displayName,
                onValueChange = viewModel::onDisplayNameChange,
                label = { Text(stringResource(R.string.account_display_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            )

            ExposedDropdownMenuBox(
                expanded = serverMenuExpanded,
                onExpandedChange = { serverMenuExpanded = it },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            ) {
                OutlinedTextField(
                    value = SipServer.fromName(state.serverType)?.label
                        ?: stringResource(R.string.account_server_custom),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.account_server)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(serverMenuExpanded) },
                    modifier = Modifier.menuAnchor().fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = serverMenuExpanded,
                    onDismissRequest = { serverMenuExpanded = false }
                ) {
                    SipServer.entries.forEach { server ->
                        DropdownMenuItem(
                            text = { Text(server.label) },
                            onClick = {
                                viewModel.onServerTypeChange(server.name)
                                serverMenuExpanded = false
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.account_server_custom)) },
                        onClick = {
                            viewModel.onServerTypeChange("CUSTOM")
                            serverMenuExpanded = false
                        }
                    )
                }
            }

            if (state.serverType == "CUSTOM") {
                OutlinedTextField(
                    value = state.customDomain,
                    onValueChange = viewModel::onCustomDomainChange,
                    label = { Text(stringResource(R.string.account_domain)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                )
            }

            OutlinedTextField(
                value = portText,
                onValueChange = { input ->
                    portText = input
                    input.toIntOrNull()?.let { v -> viewModel.onPortChange(v) }
                },
                label = { Text(stringResource(R.string.account_port)) },
                isError = portError != null,
                supportingText = portError?.let { { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.account_set_default),
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = state.isDefault, onCheckedChange = viewModel::onSetDefault)
            }

            state.error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            if (state.isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(top = 24.dp)
                        .align(Alignment.CenterHorizontally)
                )
            } else {
                Button(
                    onClick = viewModel::onSave,
                    enabled = portError == null,
                    modifier = Modifier.fillMaxWidth().padding(top = 24.dp)
                ) {
                    Text(stringResource(R.string.account_save))
                }
            }
        }
    }
}
