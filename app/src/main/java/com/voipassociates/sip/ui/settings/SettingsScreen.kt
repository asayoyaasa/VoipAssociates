package com.voipassociates.sip.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.DialerSip
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.padding
import com.voipassociates.sip.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateAccounts: () -> Unit,
    onNavigateAudio: () -> Unit,
    onNavigateDialer: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.settings_title)) })
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                // paddingValues keeps content below the TopAppBar
                .let { m -> m.padding(paddingValues = paddingValues) }
        ) {
            HorizontalDivider()
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_accounts_title)) },
                supportingContent = { Text(stringResource(R.string.settings_accounts_subtitle)) },
                leadingContent = { Icon(Icons.Filled.AccountCircle, contentDescription = null) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onNavigateAccounts).fillMaxWidth()
            )
            HorizontalDivider(modifier = Modifier.let { it })
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_audio_title)) },
                supportingContent = { Text(stringResource(R.string.settings_audio_subtitle)) },
                leadingContent = { Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onNavigateAudio).fillMaxWidth()
            )
            HorizontalDivider()
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_dialer_title)) },
                supportingContent = { Text(stringResource(R.string.settings_dialer_subtitle)) },
                leadingContent = { Icon(Icons.Filled.DialerSip, contentDescription = null) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onNavigateDialer).fillMaxWidth()
            )
            HorizontalDivider()
        }
    }
}
