package com.voipassociates.sip.ui.call

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voipassociates.sip.R
import com.voipassociates.sip.data.model.CallState

private val DIALPAD_KEYS = listOf(
    listOf("1", "2", "3"),
    listOf("4", "5", "6"),
    listOf("7", "8", "9"),
    listOf("*", "0", "#")
)

@Composable
private fun CallActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.width(80.dp)
    ) {
        if (active) {
            FilledIconButton(
                onClick = onClick,
                enabled = enabled,
                modifier = Modifier.size(56.dp)
            ) {
                Icon(imageVector = icon, contentDescription = label)
            }
        } else {
            FilledTonalIconButton(
                onClick = onClick,
                enabled = enabled,
                modifier = Modifier.size(56.dp)
            ) {
                Icon(imageVector = icon, contentDescription = label)
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            color = if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        )
    }
}

@Composable
fun CallScreen(
    onCallEnded: () -> Unit,
    viewModel: CallViewModel = hiltViewModel()
) {
    val callState by viewModel.callState.collectAsStateWithLifecycle()
    val remoteParty by viewModel.remoteParty.collectAsStateWithLifecycle()
    val callError by viewModel.callError.collectAsStateWithLifecycle()
    val isMuted by viewModel.isMuted.collectAsStateWithLifecycle()
    val isSpeaker by viewModel.isSpeaker.collectAsStateWithLifecycle()
    val isOnHold by viewModel.isOnHold.collectAsStateWithLifecycle()
    val callDuration by viewModel.callDuration.collectAsStateWithLifecycle()
    val vibrationEnabled by viewModel.vibrationEnabled.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current

    var showTransferDialog by remember { mutableStateOf(false) }
    var transferNumber by remember { mutableStateOf("") }
    var showDialpad by remember { mutableStateOf(false) }

    val isConnected = callState == CallState.CONNECTED

    LaunchedEffect(callState) {
        if (callState == CallState.ENDED) onCallEnded()
    }

    if (callState == CallState.ERROR) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                stringResource(R.string.call_failed_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.height(12.dp))
            Text(
                callError ?: stringResource(R.string.call_failed_unknown),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(32.dp))
            Button(onClick = onCallEnded) { Text(stringResource(R.string.call_back)) }
        }
        return
    }

    if (showTransferDialog) {
        AlertDialog(
            onDismissRequest = { showTransferDialog = false },
            title = { Text(stringResource(R.string.call_transfer_title)) },
            text = {
                OutlinedTextField(
                    value = transferNumber,
                    onValueChange = { transferNumber = it },
                    label = { Text(stringResource(R.string.call_transfer_hint)) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (transferNumber.isNotBlank()) {
                            viewModel.onTransfer(transferNumber)
                            showTransferDialog = false
                        }
                    }
                ) { Text(stringResource(R.string.call_transfer_action)) }
            },
            dismissButton = {
                TextButton(onClick = { showTransferDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    val infiniteTransition = rememberInfiniteTransition(label = "calling_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "alpha"
    )
    val statusAlpha = if (callState == CallState.CALLING || callState == CallState.RINGING)
        pulseAlpha else 1f

    Box(modifier = Modifier.fillMaxSize()) {

        // Caller info — always visible at top
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 24.dp, vertical = 56.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                remoteParty ?: stringResource(R.string.call_unknown_party),
                style = MaterialTheme.typography.headlineLarge,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = when {
                    isOnHold -> stringResource(R.string.call_on_hold)
                    callState == CallState.CALLING -> stringResource(R.string.call_calling)
                    callState == CallState.RINGING -> stringResource(R.string.call_ringing)
                    callState == CallState.CONNECTED -> callDuration
                    else -> callState.name
                },
                style = MaterialTheme.typography.bodyLarge,
                color = when {
                    isOnHold -> MaterialTheme.colorScheme.tertiary
                    callState == CallState.CALLING || callState == CallState.RINGING ->
                        MaterialTheme.colorScheme.primary.copy(alpha = statusAlpha)
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }

        // Action buttons + hang-up — fade out when dialpad is open
        AnimatedVisibility(
            visible = !showDialpad,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Row 1: Mute | Speaker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    CallActionButton(
                        icon = if (isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                        label = stringResource(if (isMuted) R.string.call_unmute else R.string.call_mute),
                        onClick = { viewModel.onToggleMute() },
                        enabled = isConnected,
                        active = isMuted
                    )
                    CallActionButton(
                        icon = if (isSpeaker) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        label = stringResource(if (isSpeaker) R.string.call_speaker else R.string.call_earpiece),
                        onClick = { viewModel.onToggleSpeaker() },
                        enabled = isConnected,
                        active = isSpeaker
                    )
                }

                Spacer(Modifier.height(24.dp))

                // Row 2: Hold | Dialpad | Transfer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    CallActionButton(
                        icon = if (isOnHold) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        label = stringResource(if (isOnHold) R.string.call_resume else R.string.call_hold),
                        onClick = { if (isOnHold) viewModel.onResume() else viewModel.onHold() },
                        enabled = isConnected,
                        active = isOnHold
                    )
                    CallActionButton(
                        icon = Icons.Filled.Dialpad,
                        label = stringResource(R.string.call_dialpad_show),
                        onClick = { showDialpad = true },
                        enabled = isConnected
                    )
                    CallActionButton(
                        icon = Icons.AutoMirrored.Filled.CallMade,
                        label = stringResource(R.string.call_transfer),
                        onClick = { showTransferDialog = true },
                        enabled = isConnected
                    )
                }

                Spacer(Modifier.height(32.dp))

                FilledIconButton(
                    onClick = { viewModel.onHangup() },
                    modifier = Modifier.size(72.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.CallEnd,
                        contentDescription = stringResource(R.string.call_hang_up),
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }

        // Dialpad panel — slides up from bottom
        AnimatedVisibility(
            visible = showDialpad,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                    )
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Close handle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(onClick = { showDialpad = false }) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.call_dialpad_hide),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Dialpad keys
                DIALPAD_KEYS.forEach { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        row.forEach { digit ->
                            OutlinedButton(
                                onClick = {
                                    viewModel.onSendDtmf(digit[0])
                                    if (vibrationEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                modifier = Modifier.size(72.dp)
                            ) {
                                Text(digit, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                // Hang-up inside dialpad panel
                FilledIconButton(
                    onClick = { viewModel.onHangup() },
                    modifier = Modifier.size(72.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.CallEnd,
                        contentDescription = stringResource(R.string.call_hang_up),
                        modifier = Modifier.size(32.dp)
                    )
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
