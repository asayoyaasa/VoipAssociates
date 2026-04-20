package com.voipassociates.sip.ui.settings.dialer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voipassociates.sip.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialerSettingsScreen(
    onBack: () -> Unit,
    viewModel: DialerSettingsViewModel = hiltViewModel()
) {
    val dtmfEnabled by viewModel.dtmfEnabled.collectAsStateWithLifecycle()
    val vibrationEnabled by viewModel.vibrationEnabled.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_dialer_title)) },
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
        ) {
            HorizontalDivider()
            ListItem(
                headlineContent = { Text(stringResource(R.string.dialer_dtmf_label)) },
                supportingContent = { Text(stringResource(R.string.dialer_dtmf_desc)) },
                trailingContent = {
                    Switch(
                        checked = dtmfEnabled,
                        onCheckedChange = viewModel::setDtmfEnabled
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
            HorizontalDivider()
            ListItem(
                headlineContent = { Text(stringResource(R.string.dialer_haptic_label)) },
                supportingContent = { Text(stringResource(R.string.dialer_haptic_desc)) },
                trailingContent = {
                    Switch(
                        checked = vibrationEnabled,
                        onCheckedChange = viewModel::setVibrationEnabled
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
            HorizontalDivider()
        }
    }
}
