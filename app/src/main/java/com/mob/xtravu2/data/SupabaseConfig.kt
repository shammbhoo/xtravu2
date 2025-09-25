package com.mob.xtravu2.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.mob.xtravu2.XtravuApplication.Companion.context
import com.russhwolf.settings.Settings
import com.russhwolf.settings.get
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.annotations.SupabaseInternal


import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.gotrue.Auth
import io.github.jan.supabase.gotrue.auth

import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.realtime.channel

import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.storage.storage
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.defaultRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseConfig @Inject constructor() {

    companion object {
        private const val TAG = "SupabaseConfig"
        // TODO: Replace with your actual Supabase project URL and anon key
        private const val SUPABASE_URL = "https://qnychtapequjwndsblki.supabase.co"
        const val SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InFueWNodGFwZXF1anduZHNibGtpIiwicm9sZSI6ImFub24iLCJpYXQiOjE3NTQ2MzU0NTcsImV4cCI6MjA3MDIxMTQ1N30.i79ADYEa0NeWr8yd4a2QPibRiRk9-9BWaBJ6eTZQRmE"

    }

    @OptIn(SupabaseInternal::class)
    private val client: SupabaseClient by lazy {
        try {
            val myDeviceId= android.provider.Settings.Secure.getString(context.contentResolver,
                android.provider.Settings.Secure.ANDROID_ID)
            Log.d(TAG, "Device id:: $myDeviceId")
            Log.d(TAG, "Initializing Supabase client...")
            createSupabaseClient(
                supabaseUrl = SUPABASE_URL,
                supabaseKey = SUPABASE_ANON_KEY
            ) {
                install(Auth)
                install(Postgrest)
                install(Realtime)
                install(Storage)

                // Use OkHttp engine with WebSocket support and better Android compatibility
                httpEngine = OkHttp.create {
                    // Add logging interceptor for debugging
                    addInterceptor { chain ->
                        val request = chain.request()
                        Log.d("HTTP-REQ", "Headers: ${request.headers}")
                        chain.proceed(request)
                    }
                    
                    // Add retry interceptor for network issues
                    addInterceptor { chain ->
                        val request = chain.request()
                        try {
                            chain.proceed(request)
                        } catch (e: Exception) {
                            Log.w("HTTP-REQ", "Request failed, retrying: ${e.message}")
                            // Add a small delay before retry
                            kotlinx.coroutines.runBlocking { 
                                kotlinx.coroutines.delay(1000) 
                            }
                            chain.proceed(request)
                        }
                    }
                }

                // ✅ Correct way: use DefaultRequest plugin
               /* httpConfig {
                    install(io.ktor.client.plugins.DefaultRequest) {
                        headers.append(
                            "X-Postgrest-Claims",
                            """{"device_id":"$myDeviceId"}"""
                        )
                    }
                }*/
                // Add global headers
                // ✅ Add global headers
               /* httpConfig {
                    defaultRequest {
                        Log.d(TAG, "Device id 2:: $myDeviceId")
                        headers.append(
                            "X_Postgrest_Claims",
                            """{"device_id":"$myDeviceId"}"""
                        )
                    }
                }*/
            }.also {
                Log.d(TAG, "Supabase client initialized successfully")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize Supabase client", e)
            throw e
        }
    }

    val auth get() = client.auth
    val database get() = client.postgrest
    val realtime get() = client.realtime
    val storage get() = client.storage
    
    // Track connection state
    private var isRealtimeConnected = false
    private var connectionAttempts = 0
    private val maxConnectionAttempts = 3
    private var connectionJob: kotlinx.coroutines.Job? = null
    private val connectionLock = Any()
    
    // Helper method to check realtime connection status
    fun isRealtimeConnected(): Boolean {
        return isRealtimeConnected
    }
    
    // Helper method to ensure realtime connection with retry logic
    suspend fun ensureRealtimeConnection() {
        val shouldConnect = synchronized(connectionLock) {
            if (isRealtimeConnected) {
                Log.d(TAG, "Realtime connection already established")
                return
            }
            
            // Cancel any existing connection job
            connectionJob?.cancel()
            true
        }
        
        if (!shouldConnect) return
        
        connectionJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            connectionAttempts = 0
            while (connectionAttempts < maxConnectionAttempts && !isRealtimeConnected) {
                try {
                    Log.d(TAG, "Connection attempt ${connectionAttempts + 1} for realtime")
                    
                    // Disconnect first to ensure clean state
                    try {
                        realtime.disconnect()
                        kotlinx.coroutines.delay(500)
                    } catch (e: Exception) {
                        Log.w(TAG, "Error disconnecting before reconnect: ${e.message}")
                    }
                    
                    // Connect with timeout
                    realtime.connect()
                    
                    // Wait for connection to stabilize
                    kotlinx.coroutines.delay(2000)
                    
                    // Test connection by creating a simple channel
                    val testChannel = realtime.channel("test_connection_${System.currentTimeMillis()}")
                    testChannel.subscribe(blockUntilSubscribed = true)
                    testChannel.unsubscribe()
                    realtime.removeChannel(testChannel)
                    
                    synchronized(connectionLock) {
                        isRealtimeConnected = true
                    }
                    Log.d(TAG, "Realtime connection established successfully on attempt ${connectionAttempts + 1}")
                    return@launch
                    
                } catch (e: kotlinx.coroutines.CancellationException) {
                    Log.d(TAG, "Connection attempt cancelled (expected)")
                    throw e // Re-throw cancellation to properly handle it
                } catch (e: Exception) {
                    connectionAttempts++
                    Log.w(TAG, "Connection attempt ${connectionAttempts} failed: ${e.message}")
                    
                    // Mark as disconnected
                    synchronized(connectionLock) {
                        isRealtimeConnected = false
                    }
                    
                    if (connectionAttempts >= maxConnectionAttempts) {
                        Log.e(TAG, "Failed to establish realtime connection after $maxConnectionAttempts attempts")
                        throw e
                    }
                    
                    // Wait before retry with exponential backoff (2s, 4s, 8s)
                    val delayMs = 2000L * (1 shl (connectionAttempts - 1))
                    Log.d(TAG, "Retrying connection in ${delayMs}ms...")
                    kotlinx.coroutines.delay(delayMs)
                }
            }
        }
        
        // Wait for connection job to complete
        connectionJob?.join()
    }
    
    // Wait for connection to be established
    suspend fun waitForConnection(timeoutMs: Long = 10000): Boolean {
        return try {
            Log.d(TAG, "Waiting for realtime connection...")
            
            if (isRealtimeConnected) {
                Log.d(TAG, "Already connected")
                return true
            }
            
            // Try to establish connection
            ensureRealtimeConnection()
            true
            
        } catch (e: Exception) {
            Log.e(TAG, "Error waiting for connection: ${e.message}", e)
            false
        }
    }
    
    // Force reconnect (useful for recovery)
    suspend fun forceReconnect() {
        try {
            Log.d(TAG, "Forcing realtime reconnection...")
            synchronized(connectionLock) {
                isRealtimeConnected = false
                connectionAttempts = 0
                connectionJob?.cancel()
            }
            ensureRealtimeConnection()
        } catch (e: kotlinx.coroutines.CancellationException) {
            Log.d(TAG, "Force reconnect cancelled (expected)")
            throw e // Re-throw cancellation to properly handle it
        } catch (e: Exception) {
            Log.e(TAG, "Failed to force reconnect: ${e.message}", e)
            throw e
        }
    }
    
    // Check network connectivity
    fun isNetworkAvailable(): Boolean {
        return try {
            val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = connectivityManager.activeNetwork ?: return false
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
            
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking network connectivity: ${e.message}")
            false
        }
    }
    
    // Wait for network connectivity
    suspend fun waitForNetwork(timeoutMs: Long = 30000): Boolean {
        val startTime = System.currentTimeMillis()
        
        while (System.currentTimeMillis() - startTime < timeoutMs) {
            if (isNetworkAvailable()) {
                Log.d(TAG, "Network connectivity available")
                return true
            }
            Log.d(TAG, "Waiting for network connectivity...")
            kotlinx.coroutines.delay(2000)
        }
        
        Log.w(TAG, "Network connectivity timeout after ${timeoutMs}ms")
        return false
    }
    
    // Monitor WebSocket connection health
    suspend fun monitorConnectionHealth(): Boolean {
        return try {
            if (!isRealtimeConnected) {
                Log.d(TAG, "Connection not established, attempting to connect...")
                ensureRealtimeConnection()
                return true
            }
            
            // Test connection with a simple ping
            val testChannel = realtime.channel("health_check_${System.currentTimeMillis()}")
            testChannel.subscribe(blockUntilSubscribed = true)
            testChannel.unsubscribe()
            realtime.removeChannel(testChannel)
            
            Log.d(TAG, "Connection health check passed")
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            Log.d(TAG, "Connection health check cancelled (expected)")
            throw e // Re-throw cancellation to properly handle it
        } catch (e: Exception) {
            Log.w(TAG, "Connection health check failed: ${e.message}")
            synchronized(connectionLock) {
                isRealtimeConnected = false
            }
            false
        }
    }
    
    // Update connection state (for external synchronization)
    fun updateConnectionState(connected: Boolean) {
        synchronized(connectionLock) {
            if (isRealtimeConnected != connected) {
                Log.d(TAG, "Updating connection state: $isRealtimeConnected -> $connected")
                isRealtimeConnected = connected
            }
        }
    }
} 