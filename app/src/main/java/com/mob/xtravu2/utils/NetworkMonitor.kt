package com.mob.xtravu2.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

class NetworkMonitor(context: Context) {

    var isConnected by mutableStateOf(false)
        private set
    
    // Callback to notify when connectivity changes
    private var onConnectivityChanged: ((Boolean) -> Unit)? = null

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            Log.d("NetworkMonitor", "Network available: $network")
            isConnected = true
            onConnectivityChanged?.invoke(true)
        }

        override fun onLost(network: Network) {
            Log.d("NetworkMonitor", "Network lost: $network")
            isConnected = false
            onConnectivityChanged?.invoke(false)
        }
        
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val isValidated = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val connected = hasInternet && isValidated
            isConnected = connected
            onConnectivityChanged?.invoke(connected)
            Log.d("NetworkMonitor", "Network capabilities changed - hasInternet: $hasInternet, isValidated: $isValidated, isConnected: $connected")
        }
    }

    fun startMonitoring() {
        // Check initial connectivity state
        checkInitialConnectivity()
        connectivityManager.registerDefaultNetworkCallback(callback)
    }
    
    fun setOnConnectivityChangedListener(listener: (Boolean) -> Unit) {
        onConnectivityChanged = listener
    }

    fun stopMonitoring() {
        connectivityManager.unregisterNetworkCallback(callback)
        onConnectivityChanged = null
    }
    
    private fun checkInitialConnectivity() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            val network = connectivityManager.activeNetwork
            Log.d("NetworkMonitor", "Initial network check - activeNetwork: $network")
            if (network != null) {
                val capabilities = connectivityManager.getNetworkCapabilities(network)
                val hasInternet = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
                val isValidated = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
                isConnected = hasInternet && isValidated
                Log.d("NetworkMonitor", "Initial connectivity - hasInternet: $hasInternet, isValidated: $isValidated, isConnected: $isConnected")
            } else {
                isConnected = false
                Log.d("NetworkMonitor", "No active network found - isConnected: false")
            }
        } else {
            // For older versions, use deprecated method
            @Suppress("DEPRECATION")
            val networkInfo = connectivityManager.activeNetworkInfo
            isConnected = networkInfo?.isConnected == true
            Log.d("NetworkMonitor", "Initial connectivity (deprecated method) - isConnected: $isConnected")
        }
    }
}
