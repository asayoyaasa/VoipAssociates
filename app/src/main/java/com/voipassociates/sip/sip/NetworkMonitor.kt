package com.voipassociates.sip.sip

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper

class NetworkMonitor(
    context: Context,
    private val onNetworkAvailable: () -> Unit
) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var registered = false

    // [H1] Debounce re-registration by 1.5s — a WiFi→4G handoff fires onAvailable twice
    // in rapid succession; without debounce we unregister+re-register twice and may drop
    // an in-flight call during the transition window.
    private val debounceRunnable = Runnable { onNetworkAvailable() }

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            mainHandler.removeCallbacks(debounceRunnable)
            mainHandler.postDelayed(debounceRunnable, 1_500)
        }
    }

    fun start() {
        if (registered) return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        // Pass mainHandler so all callbacks are delivered on the main thread,
        // eliminating any race between removeCallbacks/postDelayed and onAvailable.
        cm.registerNetworkCallback(request, callback, mainHandler)
        registered = true
    }

    fun stop() {
        if (!registered) return
        mainHandler.removeCallbacks(debounceRunnable)
        runCatching { cm.unregisterNetworkCallback(callback) }
        registered = false
    }
}
