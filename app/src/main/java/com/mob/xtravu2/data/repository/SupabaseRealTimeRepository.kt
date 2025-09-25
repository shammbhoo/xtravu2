package com.mob.xtravu2.data.repository

import android.util.Log
import com.google.gson.Gson
import com.mob.xtravu2.data.SupabaseConfig
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseRealTimeRepository @Inject constructor(
     val supabaseConfig: SupabaseConfig
) {
     var isConnected = false
     val activeChannels = mutableMapOf<String, RealtimeChannel>()
     val channelConfigs = mutableMapOf<String, ChannelConfig<*>>() // store subscriptions for auto-resubscribe

     val _isOnline = MutableStateFlow(false)
    val isOnline: StateFlow<Boolean> = _isOnline

    private var retryJob: Job? = null

    /**
     * Channel configuration holder
     */
    data class ChannelConfig<T>(
        val table: String,
        val filter: String,
        val onlyEvents: List<Class<out PostgresAction>>,
        val clazz: Class<T>,
        val collector: suspend (T) -> Unit
    )

    /**
     * Ensure the Realtime connection is established with validation
     */
    suspend fun ensureConnected() {
        // Sync connection state first
        syncConnectionState()
        
        if (isConnected) {
            // Validate connection is still alive
            if (validateConnection()) {
                Log.d("SupabaseRepo", "Realtime connection validated and active")
                return
            } else {
                Log.w("SupabaseRepo", "Connection state was false, reconnecting...")
                isConnected = false
                _isOnline.value = false
            }
        }

        try {
            Log.d("SupabaseRepo", "🔄 Establishing realtime connection...")
            
            // Use SupabaseConfig's connection management
            supabaseConfig.ensureRealtimeConnection()
            
            // Wait for connection to stabilize
            delay(1000)
            
            // Validate connection after establishment
            if (validateConnection()) {
                isConnected = true
                _isOnline.value = true
                Log.d("SupabaseRepo", "✅ Realtime connected and validated")
                resubscribeAllChannels()
            } else {
                throw Exception("Connection validation failed after establishment")
            }
        } catch (e: Exception) {
            isConnected = false
            _isOnline.value = false
            Log.w("SupabaseRepo", "❌ Realtime connect failed: ${e.message}")
            scheduleReconnect()
            throw e
        }
    }
    
    /**
     * Validate that the connection is actually working
     */
    private suspend fun validateConnection(): Boolean {
        return try {
            // Test with a simple ping
            val testChannel = supabaseConfig.realtime.channel("validation_${System.currentTimeMillis()}")
            testChannel.subscribe(blockUntilSubscribed = true)
            testChannel.unsubscribe()
            supabaseConfig.realtime.removeChannel(testChannel)
            Log.d("SupabaseRepo", "✅ Connection validation successful")
            true
        } catch (e: Exception) {
            Log.w("SupabaseRepo", "❌ Connection validation failed: ${e.message}")
            false
        }
    }

    private fun scheduleReconnect() {
        retryJob?.cancel()
        retryJob = CoroutineScope(Dispatchers.IO).launch {
            var retryCount = 0
            val maxRetries = 5
            val baseDelay = 2000L // Start with 2 seconds
            
            while (!isConnected && retryCount < maxRetries) {
                try {
                    delay(baseDelay * (1 shl retryCount)) // Exponential backoff: 2s, 4s, 8s, 16s, 32s
                    retryCount++
                    
                    Log.d("SupabaseRepo", "Reconnection attempt $retryCount/$maxRetries")
                    
                    // Use SupabaseConfig's connection management
                    supabaseConfig.ensureRealtimeConnection()
                    isConnected = true
                    _isOnline.value = true
                    Log.d("SupabaseRepo", "Realtime reconnected on attempt $retryCount")
                    resubscribeAllChannels()
                    break
                } catch (e: Exception) {
                    _isOnline.value = false
                    Log.w("SupabaseRepo", "Retry $retryCount failed: ${e.message}")
                    
                    if (retryCount >= maxRetries) {
                        Log.e("SupabaseRepo", "Max reconnection attempts reached, giving up")
                        break
                    }
                }
            }
        }
    }

    /**
     * Generic subscription
     */
    suspend inline fun <reified T> subscribeToTable(
        channelId: String,
        table: String,
        filter: String,
        onlyEvents: List<Class<out PostgresAction>> = listOf(
            PostgresAction.Insert::class.java,
            PostgresAction.Update::class.java
        )
    ): Flow<T> = channelFlow {
        var channel: RealtimeChannel? = null
        
        try {
            // Use repository's connection management instead of SupabaseConfig directly
            ensureConnected()

            // Check if channel is already active and subscribed
            val existingChannel = activeChannels[channelId]
            if (existingChannel != null) {
                Log.w("SupabaseRepo", "Channel $channelId is already active, unsubscribing first")
                try {
                    existingChannel.unsubscribe()
                    supabaseConfig.realtime.removeChannel(existingChannel)
                } catch (e: Exception) {
                    Log.w("SupabaseRepo", "Error unsubscribing existing channel: ${e.message}")
                }
                activeChannels.remove(channelId)
                channelConfigs.remove(channelId)
            }

            // Create a fresh channel
            channel = supabaseConfig.realtime.channel(channelId)
            activeChannels[channelId] = channel

            // Store configuration for auto-resubscribe
            channelConfigs[channelId] = ChannelConfig(
                table = table,
                filter = filter,
                onlyEvents = onlyEvents,
                clazz = T::class.java,
                collector = { 
                    try {
                        send(it) 
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        Log.d("SupabaseRepo", "Channel $channelId collector cancelled (expected)")
                        throw e // Re-throw cancellation to properly handle it
                    } catch (e: Exception) {
                        Log.e("SupabaseRepo", "Error sending data from channel $channelId: ${e.message}")
                    }
                }
            )

            // ✅ Create flow BEFORE subscribing
            val flow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                this.table = table
                this.filter = filter
            }
                .filter { action -> onlyEvents.any { it.isInstance(action) } }
                .map { action ->
                    val record = when (action) {
                        is PostgresAction.Insert -> action.record
                        is PostgresAction.Update -> action.record
                        is PostgresAction.Delete -> action.oldRecord ?: emptyMap()
                        else -> emptyMap()
                    }
                    Gson().fromJson("$record", T::class.java)
                }

            // ✅ Optimized for instant real-time updates from backend with retry logic
            val collectionJob = flow
                .onEach { data ->
                    // Instant processing of backend changes
                    try {
                        Log.d("SupabaseRepo", "📡 Real-time update received for $table: ${data?.let { it::class.simpleName } ?: "null"}")
                        send(data) // Immediately send to app
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        Log.d("SupabaseRepo", "Channel $channelId send cancelled (expected)")
                        throw e
                    } catch (e: Exception) {
                        Log.e("SupabaseRepo", "Error sending real-time data from channel $channelId: ${e.message}")
                        // Don't rethrow, just log the error to prevent flow termination
                    }
                }
                .catch { e ->
                    // Handle flow-level errors with retry logic
                    when (e) {
                        is kotlinx.coroutines.CancellationException -> {
                            Log.d("SupabaseRepo", "Channel $channelId flow collection cancelled (expected)")
                            throw e
                        }
                        else -> {
                            Log.e("SupabaseRepo", "Error in real-time flow collection for channel $channelId: ${e.message}")
                            
                            // Attempt to recover the subscription
                            try {
                                Log.d("SupabaseRepo", "🔄 Attempting to recover subscription for $channelId...")
                                delay(2000) // Wait before retry
                                
                                // Re-establish connection if needed
                                if (!isConnected) {
                                    ensureConnected()
                                }
                                
                                // Resubscribe this specific channel
                                resubscribeChannel(channelId)
                                
                            } catch (recoveryError: Exception) {
                                Log.e("SupabaseRepo", "Failed to recover subscription for $channelId: ${recoveryError.message}")
                            }
                            
                            throw e
                        }
                    }
                }
                .launchIn(this) // Launch in current coroutine scope for instant processing

            // ✅ Subscribe AFTER flow is created
            channel.subscribe(blockUntilSubscribed = true)
            Log.d("SupabaseRepo", "Successfully subscribed to $table with channelId=$channelId")

            // Wait for collection job to complete or be cancelled
            collectionJob.join()

        } catch (e: kotlinx.coroutines.CancellationException) {
            Log.d("SupabaseRepo", "Subscription to $table with channelId=$channelId cancelled (expected)")
            throw e // Re-throw cancellation to properly handle it
        } catch (e: Exception) {
            Log.e("SupabaseRepo", "Error subscribing to $table with channelId=$channelId: ${e.message}", e)
            throw e
        }

        awaitClose { 
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                try {
                    channel?.let { ch ->
                        ch.unsubscribe()
                        supabaseConfig.realtime.removeChannel(ch)
                    }
                    activeChannels.remove(channelId)
                    channelConfigs.remove(channelId)
                    Log.d("SupabaseRepo", "Cleaned up channel $channelId")
                } catch (e: kotlinx.coroutines.CancellationException) {
                    Log.d("SupabaseRepo", "Cleanup for channel $channelId cancelled (expected)")
                    throw e // Re-throw cancellation to properly handle it
                } catch (e: Exception) {
                    Log.e("SupabaseRepo", "Error during cleanup for channel $channelId: ${e.message}")
                }
            }
        } // cleanup when flow collector cancels
    }

    /**
     * Resubscribe all channels safely
     */
    suspend fun resubscribeAllChannels() {
        for ((channelId, config) in channelConfigs.toMap()) {
            // Unsubscribe existing channel first if it exists
            activeChannels[channelId]?.let { existingChannel ->
                try {
                    existingChannel.unsubscribe()
                    supabaseConfig.realtime.removeChannel(existingChannel)
                } catch (e: Exception) {
                    Log.w("SupabaseRepo", "Error unsubscribing channel $channelId: ${e.message}")
                }
            }

            // Create fresh channel
            val channel = supabaseConfig.realtime.channel(channelId)
            activeChannels[channelId] = channel

            // Recreate flow before subscribing
            val flow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                this.table = config.table
                this.filter = config.filter
            }
                .filter { action -> config.onlyEvents.any { it.isInstance(action) } }
                .map { action ->
                    val record = when (action) {
                        is PostgresAction.Insert -> action.record
                        is PostgresAction.Update -> action.record
                        is PostgresAction.Delete -> action.oldRecord ?: emptyMap()
                        else -> emptyMap()
                    }
                    Gson().fromJson("$record", config.clazz)
                }

            // ✅ Instant real-time updates for resubscribed channels
            flow
                .onEach { record ->
                    // Immediately process backend changes
                    try {
                        Log.d("SupabaseRepo", "🔄 Resubscribed channel $channelId received update: ${record?.let { it::class.simpleName } ?: "null"}")
                        @Suppress("UNCHECKED_CAST")
                        (config.collector as suspend (Any?) -> Unit).invoke(record)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        Log.d("SupabaseRepo", "Resubscribed channel $channelId collector cancelled (expected)")
                        throw e
                    } catch (e: Exception) {
                        Log.e("SupabaseRepo", "Error in resubscribed channel $channelId collector: ${e.message}")
                    }
                }
                .catch { e ->
                    Log.e("SupabaseRepo", "Error in resubscribed channel $channelId flow: ${e.message}")
                }
                .launchIn(CoroutineScope(Dispatchers.IO))

            // Subscribe channel
            channel.subscribe(blockUntilSubscribed = true)
            Log.d("SupabaseRepo", "Resubscribed channel: $channelId")
        }
    }

    suspend fun unsubscribe(channelId: String) {
        activeChannels[channelId]?.let {
            it.unsubscribe()
            supabaseConfig.realtime.removeChannel(it)
            activeChannels.remove(channelId)
            channelConfigs.remove(channelId)
            Log.d("SupabaseRepo", "Unsubscribed channel: $channelId")
        }
    }

    suspend fun unsubscribeAll() {
        activeChannels.values.forEach {
            try {
                it.unsubscribe()
                supabaseConfig.realtime.removeChannel(it)
            } catch (e: Exception) {
                Log.w("SupabaseRepo", "Error unsubscribing channel: ${e.message}")
            }
        }
        activeChannels.clear()
        channelConfigs.clear()
        Log.d("SupabaseRepo", "Unsubscribed all channels")
    }

    /**
     * Safely unsubscribe from a specific channel with proper error handling
     */
    suspend fun safeUnsubscribe(channelId: String) {
        try {
            activeChannels[channelId]?.let { channel ->
                channel.unsubscribe()
                supabaseConfig.realtime.removeChannel(channel)
                activeChannels.remove(channelId)
                channelConfigs.remove(channelId)
                Log.d("SupabaseRepo", "Successfully unsubscribed from channel: $channelId")
            } ?: Log.w("SupabaseRepo", "Channel $channelId not found in active channels")
        } catch (e: Exception) {
            Log.e("SupabaseRepo", "Error unsubscribing from channel $channelId: ${e.message}")
            // Still remove from our tracking even if unsubscribe failed
            activeChannels.remove(channelId)
            channelConfigs.remove(channelId)
        }
    }

    /**
     * Get subscription status for debugging
     */
    fun getSubscriptionStatus(): Map<String, Any> {
        return mapOf(
            "isConnected" to isConnected,
            "activeChannels" to activeChannels.keys.toList(),
            "channelConfigs" to channelConfigs.keys.toList(),
            "isOnline" to _isOnline.value,
            "supabaseConfigConnected" to supabaseConfig.isRealtimeConnected()
        )
    }
    
    /**
     * Sync connection state with SupabaseConfig
     */
    fun syncConnectionState() {
        val configConnected = supabaseConfig.isRealtimeConnected()
        if (configConnected != isConnected) {
            Log.d("SupabaseRepo", "Syncing connection state: config=$configConnected, repo=$isConnected")
            isConnected = configConnected
            _isOnline.value = configConnected
        }
    }
    
    /**
     * Get real-time performance metrics for debugging
     */
    fun getRealtimePerformanceMetrics(): Map<String, Any> {
        return mapOf(
            "isConnected" to isConnected,
            "activeChannelsCount" to activeChannels.size,
            "channelConfigsCount" to channelConfigs.size,
            "isOnline" to _isOnline.value,
            "supabaseConfigConnected" to supabaseConfig.isRealtimeConnected(),
            "activeChannels" to activeChannels.keys.toList(),
            "lastUpdateTime" to System.currentTimeMillis()
        )
    }
    
    /**
     * Force immediate reconnection for instant updates
     */
    suspend fun forceReconnectForInstantUpdates() {
        Log.d("SupabaseRepo", "🔄 Forcing reconnection for instant real-time updates...")
        try {
            // Disconnect all channels first
            unsubscribeAll()
            
            // Force reconnect
            supabaseConfig.forceReconnect()
            
            // Update connection state
            isConnected = true
            _isOnline.value = true
            
            // Resubscribe all channels for instant updates
            resubscribeAllChannels()
            
            Log.d("SupabaseRepo", "✅ Reconnected successfully - real-time updates active")
        } catch (e: Exception) {
            Log.e("SupabaseRepo", "❌ Failed to force reconnect: ${e.message}")
            isConnected = false
            _isOnline.value = false
        }
    }
    
    /**
     * Monitor subscription health and auto-recover
     */
    suspend fun monitorSubscriptionHealth() {
        while (true) {
            try {
                delay(30000) // Check every 30 seconds
                
                val metrics = getRealtimePerformanceMetrics()
                Log.d("SupabaseRepo", "🔍 Health check: $metrics")
                
                // Check if connection is lost
                if (metrics["isConnected"] == false || metrics["supabaseConfigConnected"] == false) {
                    Log.w("SupabaseRepo", "⚠️ Connection lost detected, attempting recovery...")
                    forceReconnectForInstantUpdates()
                }
                
                // Check if we have active channels but no connection
                val activeChannelsCount = metrics["activeChannelsCount"] as? Int ?: 0
                if (activeChannelsCount > 0 && metrics["isConnected"] == false) {
                    Log.w("SupabaseRepo", "⚠️ Active channels but no connection, resubscribing...")
                    resubscribeAllChannels()
                }
                
            } catch (e: Exception) {
                Log.e("SupabaseRepo", "Error in health monitoring: ${e.message}")
            }
        }
    }
    
    /**
     * Start health monitoring
     */
    fun startHealthMonitoring() {
        CoroutineScope(Dispatchers.IO).launch {
            monitorSubscriptionHealth()
        }
    }
    
    /**
     * Resubscribe a specific channel
     */
    suspend fun resubscribeChannel(channelId: String) {
        try {
            val config = channelConfigs[channelId]
            if (config != null) {
                Log.d("SupabaseRepo", "🔄 Resubscribing channel: $channelId")
                
                // Unsubscribe existing channel
                activeChannels[channelId]?.let { existingChannel ->
                    try {
                        existingChannel.unsubscribe()
                        supabaseConfig.realtime.removeChannel(existingChannel)
                    } catch (e: Exception) {
                        Log.w("SupabaseRepo", "Error unsubscribing existing channel: ${e.message}")
                    }
                }
                
                // Create fresh channel
                val channel = supabaseConfig.realtime.channel(channelId)
                activeChannels[channelId] = channel
                
                // Recreate flow
                val flow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    this.table = config.table
                    this.filter = config.filter
                }
                    .filter { action -> config.onlyEvents.any { it.isInstance(action) } }
                    .map { action ->
                        val record = when (action) {
                            is PostgresAction.Insert -> action.record
                            is PostgresAction.Update -> action.record
                            is PostgresAction.Delete -> action.oldRecord ?: emptyMap()
                            else -> emptyMap()
                        }
                        Gson().fromJson("$record", config.clazz)
                    }
                
                // Collect flow
                CoroutineScope(Dispatchers.IO).launch {
                    flow.collect { record ->
                        @Suppress("UNCHECKED_CAST")
                        (config.collector as suspend (Any?) -> Unit).invoke(record)
                    }
                }
                
                // Subscribe channel
                channel.subscribe(blockUntilSubscribed = true)
                Log.d("SupabaseRepo", "✅ Successfully resubscribed channel: $channelId")
            }
        } catch (e: Exception) {
            Log.e("SupabaseRepo", "❌ Failed to resubscribe channel $channelId: ${e.message}")
        }
    }
}
