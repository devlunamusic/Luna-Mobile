package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Tracks real-time device network connectivity with debounced offline transitions
 * so brief Wi-Fi/cellular handoffs never falsely trigger offline mode.
 */
class NetworkMonitor(context: Context) {
    private val connectivityManager: ConnectivityManager? =
        context.getSystemService(ConnectivityManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pendingOfflineJob: Job? = null

    private val _isOffline = MutableStateFlow(!checkIsOnline())
    val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val caps = connectivityManager?.getNetworkCapabilities(network)
            if (hasUsableInternet(caps) || checkIsOnline()) {
                markOnline()
            }
        }

        override fun onLost(network: Network) {
            if (checkIsOnline()) {
                markOnline()
            } else {
                scheduleOfflineCheck()
            }
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities,
        ) {
            if (hasUsableInternet(networkCapabilities) || checkIsOnline()) {
                markOnline()
            } else {
                scheduleOfflineCheck()
            }
        }

        override fun onUnavailable() {
            if (checkIsOnline()) {
                markOnline()
            } else {
                scheduleOfflineCheck()
            }
        }
    }

    init {
        runCatching {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
        }
    }

    private fun markOnline() {
        pendingOfflineJob?.cancel()
        pendingOfflineJob = null
        _isOffline.value = false
    }

    private fun scheduleOfflineCheck() {
        if (pendingOfflineJob?.isActive == true) return
        pendingOfflineJob = scope.launch {
            delay(OFFLINE_DEBOUNCE_MS)
            if (!checkIsOnline()) {
                _isOffline.value = true
            }
            pendingOfflineJob = null
        }
    }

    private fun hasUsableInternet(caps: NetworkCapabilities?): Boolean {
        if (caps == null) return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
    }

    private fun checkIsOnline(): Boolean {
        val cm = connectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return hasUsableInternet(caps)
    }

    private companion object {
        const val OFFLINE_DEBOUNCE_MS = 2_500L
    }
}
