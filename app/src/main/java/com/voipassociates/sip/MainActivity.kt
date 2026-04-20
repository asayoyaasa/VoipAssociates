package com.voipassociates.sip

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.voipassociates.sip.data.model.CallState
import com.voipassociates.sip.sip.SipManager
import com.voipassociates.sip.sip.SipService
import com.voipassociates.sip.ui.call.CallScreen
import com.voipassociates.sip.ui.dialer.DialerScreen
import com.voipassociates.sip.ui.history.CallHistoryScreen
import com.voipassociates.sip.ui.incoming.IncomingCallScreen
import com.voipassociates.sip.ui.login.LoginScreen
import com.voipassociates.sip.ui.settings.SettingsScreen
import com.voipassociates.sip.ui.settings.accounts.AccountsScreen
import com.voipassociates.sip.ui.settings.accounts.AddEditAccountScreen
import com.voipassociates.sip.ui.settings.audio.AudioSettingsScreen
import com.voipassociates.sip.ui.settings.dialer.DialerSettingsScreen
import com.voipassociates.sip.ui.theme.VoipAssociatesTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var sipManager: SipManager

    private fun startSipService() {
        try {
            startForegroundService(Intent(this, SipService::class.java))
        } catch (_: SecurityException) { }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Initialize SIP core immediately so login/registration works
        // before the SipService starts (service starts after permissions are granted).
        sipManager.initialize()

        setContent {
            VoipAssociatesTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    val callState by sipManager.callState.collectAsStateWithLifecycle(CallState.IDLE)
                    val incomingCaller by sipManager.incomingCaller.collectAsStateWithLifecycle(null)
                    val incomingAccountId by sipManager.incomingAccountId.collectAsStateWithLifecycle(null)
                    val incomingAccountLabel = incomingAccountId?.let { sipManager.getAccountLabel(it) } ?: ""
                    val navBackStack by navController.currentBackStackEntryAsState()
                    val currentRoute = navBackStack?.destination?.route

                    val bottomNavRoutes = setOf("dialer", "history", "settings")
                    val showBottomNav = currentRoute in bottomNavRoutes

                    val permissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestMultiplePermissions()
                    ) { startSipService() }

                    val requiredPermissions = buildList {
                        add(Manifest.permission.RECORD_AUDIO)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }.toTypedArray()

                    // Navigate to the route requested by a notification tap (e.g. missed call → history).
                    LaunchedEffect(navController) {
                        val dest = intent?.getStringExtra(com.voipassociates.sip.sip.SipService.EXTRA_NAVIGATE_TO)
                        if (dest != null) navController.navigate(dest) {
                            launchSingleTop = true
                        }
                    }

                    LaunchedEffect(incomingCaller) {
                        if (incomingCaller != null && currentRoute != "incoming") {
                            navController.navigate("incoming")
                        }
                    }
                    LaunchedEffect(callState) {
                        if ((callState == CallState.CALLING || callState == CallState.CONNECTED)
                            && currentRoute != "call" && currentRoute != "incoming") {
                            navController.navigate("call")
                        }
                    }

                    Scaffold(
                        bottomBar = {
                            if (showBottomNav) {
                                NavigationBar {
                                    NavigationBarItem(
                                        selected = currentRoute == "dialer",
                                        onClick = {
                                            navController.navigate("dialer") {
                                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = { Icon(Icons.Filled.Call, contentDescription = null) },
                                        label = { Text(androidx.compose.ui.res.stringResource(com.voipassociates.sip.R.string.nav_dialer)) }
                                    )
                                    NavigationBarItem(
                                        selected = currentRoute == "history",
                                        onClick = {
                                            navController.navigate("history") {
                                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = { Icon(Icons.Filled.History, contentDescription = null) },
                                        label = { Text(androidx.compose.ui.res.stringResource(com.voipassociates.sip.R.string.nav_history)) }
                                    )
                                    NavigationBarItem(
                                        selected = currentRoute?.startsWith("settings") == true,
                                        onClick = {
                                            navController.navigate("settings") {
                                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                                        label = { Text(androidx.compose.ui.res.stringResource(com.voipassociates.sip.R.string.nav_settings)) }
                                    )
                                }
                            }
                        }
                    ) { paddingValues ->
                        NavHost(
                            navController = navController,
                            startDestination = "login",
                            modifier = Modifier.padding(paddingValues)
                        ) {
                            composable("login") {
                                LoginScreen(
                                    onLoginSuccess = {
                                        navController.navigate("dialer") {
                                            popUpTo("login") { inclusive = true }
                                        }
                                        permissionLauncher.launch(requiredPermissions)
                                    }
                                )
                            }
                            composable("dialer") { DialerScreen() }
                            composable("history") { CallHistoryScreen() }
                            composable("settings") {
                                SettingsScreen(
                                    onNavigateAccounts = { navController.navigate("accounts") },
                                    onNavigateAudio = { navController.navigate("audio_settings") },
                                    onNavigateDialer = { navController.navigate("dialer_settings") }
                                )
                            }
                            composable("accounts") {
                                AccountsScreen(
                                    onAddAccount = { navController.navigate("add_account") },
                                    onEditAccount = { id -> navController.navigate("edit_account/$id") },
                                    onBack = { navController.popBackStack() },
                                    onNoAccounts = {
                                        navController.navigate("login") {
                                            popUpTo("dialer") { inclusive = true }
                                        }
                                    }
                                )
                            }
                            composable("add_account") {
                                AddEditAccountScreen(
                                    accountId = null,
                                    onSaved = {
                                        navController.navigate("dialer") {
                                            popUpTo(0) { inclusive = true }
                                        }
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable("edit_account/{id}") { backStack ->
                                val id = backStack.arguments?.getString("id")?.toLongOrNull()
                                AddEditAccountScreen(
                                    accountId = id,
                                    onSaved = { navController.popBackStack() },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable("audio_settings") {
                                AudioSettingsScreen(onBack = { navController.popBackStack() })
                            }
                            composable("dialer_settings") {
                                DialerSettingsScreen(onBack = { navController.popBackStack() })
                            }
                            composable("incoming") {
                                IncomingCallScreen(
                                    callerNumber = incomingCaller ?: "",
                                    accountLabel = incomingAccountLabel,
                                    onAnswer = {
                                        sipManager.answer()
                                        navController.navigate("call") {
                                            popUpTo("incoming") { inclusive = true }
                                        }
                                    },
                                    onDecline = {
                                        sipManager.hangup()
                                        navController.popBackStack()
                                    }
                                )
                            }
                            composable("call") {
                                CallScreen(
                                    onCallEnded = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
