package com.mob.xtravu2.data.repository

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.mob.xtravu2.data.SupabaseConfig
import com.mob.xtravu2.data.model.Devices
import com.mob.xtravu2.data.model.Otp
import com.mob.xtravu2.data.model.ScheduleJsonConfig
import com.mob.xtravu2.data.model.UpdateInfo
import com.mob.xtravu2.data.model.ScreenCaptureInfo
import com.mob.xtravu2.utils.RealtimeMetricsLogger
import kotlinx.serialization.json.Json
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
    private var metricsLogger: RealtimeMetricsLogger? = null
    private var lastMetricsState: Map<String, Any>? = null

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
     * Initialize metrics logger with context
     */
    fun initializeMetricsLogger(context: Context) {
        metricsLogger = RealtimeMetricsLogger(context)
        Log.d("SupabaseRepo", "Metrics logger initialized")
    }
    
    /**
     * Log current metrics to file
     */
    private fun logMetricsToFile(additionalInfo: String = "") {
        // Metrics logging is currently disabled
    }
    
    /**
     * Check if metrics state has changed significantly
     */
    private fun hasMetricsStateChanged(
        previous: Map<String, Any>,
        current: Map<String, Any>
    ): Boolean {
        val importantKeys = listOf("isConnected", "supabaseConfigConnected", "isOnline", "activeChannelsCount")
        
        return importantKeys.any { key ->
            previous[key] != current[key]
        }
    }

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
                logMetricsToFile("Connection established and validated")
            } else {
                throw Exception("Connection validation failed after establishment")
            }
        } catch (e: Exception) {
            isConnected = false
            _isOnline.value = false
            Log.w("SupabaseRepo", "❌ Realtime connect failed: ${e.message}")
            logMetricsToFile("Connection failed: ${e.message}")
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

    // Single channel for all table subscriptions to prevent connection conflicts
    private val UNIFIED_CHANNEL_ID = "xtravu_db_realtime_channel"
    val tableSubscriptions = mutableMapOf<String, MutableMap<String, suspend (Any?) -> Unit>>()
    var unifiedChannel: RealtimeChannel? = null
    private var unifiedChannelJob: Job? = null

    /**
     * Generic subscription using unified channel approach
     */
    suspend inline fun <reified T> subscribeToTable(
        table: String,
        filter: String,
        onlyEvents: List<Class<out PostgresAction>> = listOf(
            PostgresAction.Insert::class.java,
            PostgresAction.Update::class.java
        )
    ): Flow<T> = channelFlow {
        try {
            // Use repository's connection management
            ensureConnected()

            // Initialize unified channel if not exists
            if (unifiedChannel == null) {
                initializeUnifiedChannel()
            }

            // Create unique subscription key for this table+filter combination
            val subscriptionKey = "${table}_${filter}"
            
            // Store collector for this specific subscription
            val collector: suspend (Any?) -> Unit = { data ->
                try {
                    send(data as T)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    Log.d("SupabaseRepo", "Subscription $subscriptionKey collector cancelled (expected)")
                    throw e
                } catch (e: Exception) {
                    Log.e("SupabaseRepo", "Error sending data from subscription $subscriptionKey: ${e.message}")
                }
            }

            // Add to table subscriptions
            if (!tableSubscriptions.containsKey(table)) {
                tableSubscriptions[table] = mutableMapOf()
            }
            tableSubscriptions[table]!![subscriptionKey] = collector

            // Store configuration for auto-resubscribe
            channelConfigs[subscriptionKey] = ChannelConfig(
                table = table,
                filter = filter,
                onlyEvents = onlyEvents,
                clazz = T::class.java,
                collector = collector
            )

            Log.d("SupabaseRepo", "✅ Added subscription for $table with key=$subscriptionKey to unified channel")

            // Wait for flow to be cancelled
            awaitClose {
                try {
                    // Remove from table subscriptions
                    tableSubscriptions[table]?.remove(subscriptionKey)
                    if (tableSubscriptions[table]?.isEmpty() == true) {
                        tableSubscriptions.remove(table)
                    }
                    
                    // Remove from channel configs
                    channelConfigs.remove(subscriptionKey)
                    
                    Log.d("SupabaseRepo", "✅ Removed subscription $subscriptionKey from unified channel")
                    
                    // If no more subscriptions, cleanup unified channel
                    if (tableSubscriptions.isEmpty()) {
                        CoroutineScope(Dispatchers.IO).launch {
                            cleanupUnifiedChannel()
                        }
                    }
                } catch (e: Exception) {
                    Log.e("SupabaseRepo", "Error during subscription cleanup: ${e.message}")
                }
            }

        } catch (e: kotlinx.coroutines.CancellationException) {
            Log.d("SupabaseRepo", "Subscription to $table cancelled (expected)")
            throw e
        } catch (e: Exception) {
            Log.e("SupabaseRepo", "Error subscribing to $table: ${e.message}", e)
            throw e
        }
    }

    /**
     * Initialize unified channel for all table subscriptions
     */
    suspend fun initializeUnifiedChannel() {
        try {
            Log.d("SupabaseRepo", "🔄 Initializing unified channel for all table subscriptions...")
            
            // Create unified channel
            unifiedChannel = supabaseConfig.realtime.channel(UNIFIED_CHANNEL_ID)
            activeChannels[UNIFIED_CHANNEL_ID] = unifiedChannel!!

            // Create flows for each table that has subscriptions
            val flows = mutableListOf<Flow<Unit>>()
            
            for ((table, subscriptions) in tableSubscriptions) {
                if (subscriptions.isNotEmpty()) {
                    Log.d("SupabaseRepo", "🔄 Setting up postgresChangeFlow for table: $table")
                    
                    val flow = unifiedChannel!!.postgresChangeFlow<PostgresAction>(schema = "public") {
                        this.table = table
                        // No specific filter - we'll handle filtering in the collector
                    }
                        .filter { action ->
                            action is PostgresAction.Insert || 
                            action is PostgresAction.Update || 
                            action is PostgresAction.Delete
                        }
                        .onEach { action ->
                            try {
                                val record = when (action) {
                                    is PostgresAction.Insert -> action.record
                                    is PostgresAction.Update -> action.record
                                    is PostgresAction.Delete -> action.oldRecord ?: emptyMap()
                                    else -> emptyMap()
                                }

                                Log.d("SupabaseRepo", "📡 Unified channel received update for table: $table, action: ${action::class.simpleName}")
                                Log.d("SupabaseRepo", "📡 Action details: $action")
                                Log.d("SupabaseRepo", "📡 Record data: $record")

                                // Process each subscription for this table
                                for ((subscriptionKey, collector) in subscriptions) {
                                    try {
                                        // Get the configuration for this subscription
                                        val config = channelConfigs[subscriptionKey]
                                        if (config != null) {
                                            // Check if this action type matches the subscription's filter
                                            val matchesFilter = config.onlyEvents.any { it.isInstance(action) }
                                            
                                            Log.d("SupabaseRepo", "🔍 Checking subscription $subscriptionKey: matchesFilter=$matchesFilter, filter=${config.filter}")
                                            
                                            if (matchesFilter) {
                                                // Apply device_id filtering for device-specific tables
                                                val shouldProcess = if (config.filter.contains("device_id=eq.")) {
                                                    val deviceId = config.filter.substringAfter("device_id=eq.")
                                                    val recordDeviceId = record["device_id"]?.toString()?.removeSurrounding("\"")
                                                    val matchesDeviceId = recordDeviceId == deviceId
                                                    Log.d("SupabaseRepo", "🔍 Device ID check: record=$recordDeviceId, filter=$deviceId, matches=$matchesDeviceId")
                                                    matchesDeviceId
                                                } else if (config.filter.contains("id=eq.")) {
                                                    val id = config.filter.substringAfter("id=eq.")
                                                    val recordId = record["id"]?.toString()?.removeSurrounding("\"")
                                                    val matchesId = recordId == id
                                                    Log.d("SupabaseRepo", "🔍 ID check: record=$recordId, filter=$id, matches=$matchesId")
                                                    matchesId
                                                } else {
                                                    true // No specific filter, process all
                                                }
                                                
                                                if (shouldProcess) {
                                                    try {
                                                        println("Process Record Data::$record")
                                                        val recordJson =record.toString()
                                                        val typedRecord = when (config.clazz) {
                                                            Devices::class.java -> Gson().fromJson(recordJson, Devices::class.java)
                                                            ScheduleJsonConfig::class.java -> Gson().fromJson(recordJson, ScheduleJsonConfig::class.java)
                                                            UpdateInfo::class.java -> Gson().fromJson(recordJson, UpdateInfo::class.java)
                                                            ScreenCaptureInfo::class.java -> Gson().fromJson(recordJson, ScreenCaptureInfo::class.java)
                                                            Otp::class.java -> Gson().fromJson(recordJson, Otp::class.java)
                                                            else -> {
                                                                Log.w("SupabaseRepo", "Unknown class type: ${config.clazz.simpleName}, using raw record")
                                                                record
                                                            }
                                                        }
                                                        println("Process record::$typedRecord")
                                                        
                                                        // Call the collector
                                                        collector(typedRecord)
                                                        
                                                        Log.d("SupabaseRepo", "✅ Processed subscription $subscriptionKey for table $table")
                                                    } catch (e: Exception) {
                                                        Log.e("SupabaseRepo", "Error converting record to ${config.clazz.simpleName}: ${e.message}")
                                                        // Still call the collector with the raw record
                                                        collector(record)
                                                        Log.d("SupabaseRepo", "✅ Processed subscription $subscriptionKey for table $table (raw record)")
                                                    }
                                                } else {
                                                    Log.d("SupabaseRepo", "⏭️ Skipped subscription $subscriptionKey - filter mismatch")
                                                }
                                            } else {
                                                Log.d("SupabaseRepo", "⏭️ Skipped subscription $subscriptionKey - action type mismatch")
                                            }
                                        }
                                    } catch (e: Exception) {
                                        Log.e("SupabaseRepo", "Error processing subscription $subscriptionKey: ${e.message}")
                                    }
                                }
                                
                            } catch (e: Exception) {
                                Log.e("SupabaseRepo", "Error processing unified channel update for table $table: ${e.message}")
                            }
                        }
                        .catch { e ->
                            Log.e("SupabaseRepo", "Error in unified channel flow for table $table: ${e.message}")
                            // Attempt to recover
                            try {
                                Log.d("SupabaseRepo", "🔄 Attempting to recover unified channel for table $table...")
                                delay(2000)
                                cleanupUnifiedChannel()
                                initializeUnifiedChannel()
                            } catch (recoveryError: Exception) {
                                Log.e("SupabaseRepo", "Failed to recover unified channel for table $table: ${recoveryError.message}")
                            }
                        }
                        .map { Unit } // Convert to Unit flow
                    
                    flows.add(flow)
                }
            }

            // Merge all flows into a single flow and collect it
            if (flows.isNotEmpty()) {
                val mergedFlow = flows.merge()
                unifiedChannelJob = CoroutineScope(Dispatchers.IO).launch {
                    Log.d("SupabaseRepo", "🔄 Starting unified channel flow collection with ${flows.size} table flows")
                    mergedFlow.collect()
                }
            } else {
                Log.w("SupabaseRepo", "⚠️ No flows to collect for unified channel")
            }

            // Subscribe the unified channel
            unifiedChannel!!.subscribe(blockUntilSubscribed = true)
            
            Log.d("SupabaseRepo", "✅ Unified channel initialized and subscribed successfully for ${flows.size} tables")
            
        } catch (e: Exception) {
            Log.e("SupabaseRepo", "❌ Failed to initialize unified channel: ${e.message}")
            throw e
        }
    }

    /**
     * Cleanup unified channel
     */
    suspend fun cleanupUnifiedChannel() {
        try {
            Log.d("SupabaseRepo", "🔄 Cleaning up unified channel...")
            
            unifiedChannelJob?.cancel()
            unifiedChannelJob = null
            
            unifiedChannel?.let { channel ->
                channel.unsubscribe()
                supabaseConfig.realtime.removeChannel(channel)
            }
            
            unifiedChannel = null
            activeChannels.remove(UNIFIED_CHANNEL_ID)
            
            Log.d("SupabaseRepo", "✅ Unified channel cleaned up successfully")
            
        } catch (e: Exception) {
            Log.e("SupabaseRepo", "Error cleaning up unified channel: ${e.message}")
        }
    }

    /**
     * Resubscribe all channels safely with queued event handling (unified channel approach)
     */
    suspend fun resubscribeAllChannels() {
        Log.d("SupabaseRepo", "🔄 Starting resubscription of unified channel...")
        
        if (channelConfigs.isEmpty()) {
            Log.w("SupabaseRepo", "⚠️ No channel configs found to resubscribe")
            return
        }
        
        Log.d("SupabaseRepo", "📋 Found ${channelConfigs.size} channel configs to resubscribe")
        Log.d("SupabaseRepo", "⏰ Any backend changes during unsubscribe period will be automatically received")
        
        try {
            // Cleanup existing unified channel
            cleanupUnifiedChannel()
            
            // Reinitialize unified channel with all existing subscriptions
            initializeUnifiedChannel()
            
            // Rebuild table subscriptions from channel configs
            tableSubscriptions.clear()
            for ((subscriptionKey, config) in channelConfigs) {
                val table = config.table
                if (!tableSubscriptions.containsKey(table)) {
                    tableSubscriptions[table] = mutableMapOf()
                }
                @Suppress("UNCHECKED_CAST")
                tableSubscriptions[table]!![subscriptionKey] = config.collector as suspend (Any?) -> Unit
            }
            
            Log.d("SupabaseRepo", "✅ Successfully resubscribed unified channel with ${channelConfigs.size} subscriptions")
            
        } catch (e: Exception) {
            Log.e("SupabaseRepo", "❌ Failed to resubscribe unified channel: ${e.message}")
        }
        
        // Log final status and wait for queued events to be processed
        delay(2000) // Wait for queued events to be processed
        val finalMetrics = getRealtimePerformanceMetrics()
        Log.d("SupabaseRepo", "🔄 Resubscription completed. Final status: $finalMetrics")
        Log.d("SupabaseRepo", "✅ All queued events from unsubscribe period have been processed")
    }

    suspend fun unsubscribe(table: String, filter: String) {
        val subscriptionKey = "${table}_${filter}"
        
        // Remove from table subscriptions
        tableSubscriptions[table]?.remove(subscriptionKey)
        if (tableSubscriptions[table]?.isEmpty() == true) {
            tableSubscriptions.remove(table)
        }
        
        // Remove from channel configs
        channelConfigs.remove(subscriptionKey)
        
        Log.d("SupabaseRepo", "Unsubscribed subscription: $subscriptionKey")
        
        // If no more subscriptions, cleanup unified channel
        if (channelConfigs.isEmpty()) {
            cleanupUnifiedChannel()
        }
    }

    suspend fun unsubscribeAll() {
        try {
            // Cleanup unified channel
            cleanupUnifiedChannel()
            
            // Clear all tracking maps
            activeChannels.clear()
            channelConfigs.clear()
            tableSubscriptions.clear()
            
            Log.d("SupabaseRepo", "Unsubscribed all channels and cleaned up unified channel")
        } catch (e: Exception) {
            Log.e("SupabaseRepo", "Error unsubscribing all channels: ${e.message}")
        }
    }

    /**
     * Unsubscribe all subscriptions (for backward compatibility with channelId-based approach)
     */
    suspend fun unsubscribeAllSubscriptions() {
        unsubscribeAll()
    }

    /**
     * Safely unsubscribe from a specific subscription with proper error handling (unified channel approach)
     */
    suspend fun safeUnsubscribe(table: String, filter: String) {
        try {
            val subscriptionKey = "${table}_${filter}"
            
            // Remove from table subscriptions
            tableSubscriptions[table]?.remove(subscriptionKey)
            if (tableSubscriptions[table]?.isEmpty() == true) {
                tableSubscriptions.remove(table)
            }
            
            // Remove from channel configs
            channelConfigs.remove(subscriptionKey)
            
            Log.d("SupabaseRepo", "Successfully unsubscribed from subscription: $subscriptionKey")
            
            // If no more subscriptions, cleanup unified channel
            if (channelConfigs.isEmpty()) {
                cleanupUnifiedChannel()
            }
        } catch (e: Exception) {
            Log.e("SupabaseRepo", "Error unsubscribing from subscription $table:$filter: ${e.message}")
            // Still remove from our tracking even if unsubscribe failed
            val subscriptionKey = "${table}_${filter}"
            channelConfigs.remove(subscriptionKey)
            tableSubscriptions[table]?.remove(subscriptionKey)
        }
    }

    /**
     * Get subscription status for debugging (unified channel approach)
     */
    fun getSubscriptionStatus(): Map<String, Any> {
        return mapOf(
            "isConnected" to isConnected,
            "unifiedChannelActive" to (unifiedChannel != null),
            "activeChannels" to activeChannels.keys.toList(),
            "channelConfigs" to channelConfigs.keys.toList(),
            "tableSubscriptions" to tableSubscriptions.mapValues { it.value.keys.toList() },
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
     * Get real-time performance metrics for debugging (unified channel approach)
     */
    fun getRealtimePerformanceMetrics(): Map<String, Any> {
        return mapOf(
            "isConnected" to isConnected,
            "unifiedChannelActive" to (unifiedChannel != null),
            "activeChannelsCount" to activeChannels.size,
            "channelConfigsCount" to channelConfigs.size,
            "tableSubscriptionsCount" to tableSubscriptions.values.sumOf { it.size },
            "isOnline" to _isOnline.value,
            "supabaseConfigConnected" to supabaseConfig.isRealtimeConnected(),
            "activeChannels" to activeChannels.keys.toList(),
            "tableSubscriptions" to tableSubscriptions.mapValues { it.value.keys.toList() },
            "lastUpdateTime" to System.currentTimeMillis()
        )
    }
    
    /**
     * Force immediate reconnection for instant updates (unified channel approach)
     */
    suspend fun forceReconnectForInstantUpdates() {
        Log.d("SupabaseRepo", "🔄 Forcing reconnection for instant real-time updates...")
        try {
            // Cleanup unified channel first
            cleanupUnifiedChannel()
            
            // Force reconnect
            supabaseConfig.forceReconnect()
            
            // Update connection state
            isConnected = true
            _isOnline.value = true
            
            // Resubscribe all channels for instant updates
            resubscribeAllChannels()
            
            Log.d("SupabaseRepo", "✅ Reconnected successfully - real-time updates active")
            logMetricsToFile("Force reconnect successful")
        } catch (e: Exception) {
            Log.e("SupabaseRepo", "❌ Failed to force reconnect: ${e.message}")
            isConnected = false
            _isOnline.value = false
            logMetricsToFile("Force reconnect failed: ${e.message}")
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
                
                // Log periodic metrics
                logMetricsToFile("Periodic health check")
                
                // Check if connection is lost
                if (metrics["isConnected"] == false || metrics["supabaseConfigConnected"] == false) {
                    Log.w("SupabaseRepo", "⚠️ Connection lost detected, attempting recovery...")
                    logMetricsToFile("Connection lost detected during health check")
                    forceReconnectForInstantUpdates()
                }
                
                // Check if we have subscriptions but no unified channel
                val channelConfigsCount = metrics["channelConfigsCount"] as? Int ?: 0
                val unifiedChannelActive = metrics["unifiedChannelActive"] as? Boolean ?: false
                val isConnected = metrics["isConnected"] as? Boolean ?: false
                
                if (channelConfigsCount > 0 && !unifiedChannelActive && isConnected) {
                    Log.w("SupabaseRepo", "⚠️ Have subscriptions but no unified channel, resubscribing...")
                    logMetricsToFile("Have subscriptions but no unified channel - resubscribing")
                    resubscribeAllChannels()
                }
                
                // Check if we have subscriptions but no connection
                if (channelConfigsCount > 0 && !isConnected) {
                    Log.w("SupabaseRepo", "⚠️ Have subscriptions but no connection, resubscribing...")
                    logMetricsToFile("Have subscriptions but no connection - resubscribing")
                    resubscribeAllChannels()
                }
                
                // Check if unified channel is active but no subscriptions
                if (unifiedChannelActive && channelConfigsCount == 0) {
                    Log.w("SupabaseRepo", "⚠️ Unified channel active but no subscriptions, cleaning up...")
                    logMetricsToFile("Unified channel active but no subscriptions - cleaning up")
                    cleanupUnifiedChannel()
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
     * Manually trigger metrics logging (for debugging)
     */
    fun logMetricsNow(reason: String = "Manual trigger") {
        logMetricsToFile(reason)
    }
    
    /**
     * Force resubscribe all channels immediately (for debugging/manual recovery)
     */
    fun forceResubscribeAllChannels() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Log.d("SupabaseRepo", "🔄 Force resubscribing all channels...")
                resubscribeAllChannels()
            } catch (e: Exception) {
                Log.e("SupabaseRepo", "Error force resubscribing all channels: ${e.message}")
            }
        }
    }
    
    
    /**
     * Get metrics logger instance (for external access)
     */
    fun getMetricsLogger(): RealtimeMetricsLogger? {
        return metricsLogger
    }
    
    /**
     * Get summary of all metrics files
     */
    fun getMetricsSummary(): String {
        return metricsLogger?.createSummaryReport() ?: "Metrics logger not initialized"
    }
    
    /**
     * Get list of available metrics files
     */
    fun getAvailableMetricsFiles(): List<String> {
        return metricsLogger?.getMetricsFiles() ?: emptyList()
    }
    
    /**
     * Clear all metrics files (for testing/debugging)
     */
    fun clearAllMetrics() {
        metricsLogger?.clearAllMetrics()
    }
    
    /**
     * Resubscribe a specific subscription (unified channel approach)
     */
    suspend fun resubscribeChannel(table: String, filter: String) {
        try {
            val subscriptionKey = "${table}_${filter}"
            val config = channelConfigs[subscriptionKey]
            
            if (config != null) {
                Log.d("SupabaseRepo", "🔄 Resubscribing subscription: $subscriptionKey")
                
                // Remove from table subscriptions temporarily
                tableSubscriptions[table]?.remove(subscriptionKey)
                
                // Re-add to table subscriptions
                if (!tableSubscriptions.containsKey(table)) {
                    tableSubscriptions[table] = mutableMapOf()
                }
                @Suppress("UNCHECKED_CAST")
                tableSubscriptions[table]!![subscriptionKey] = config.collector as suspend (Any?) -> Unit
                
                // Ensure unified channel is active
                if (unifiedChannel == null) {
                    initializeUnifiedChannel()
                }
                
                Log.d("SupabaseRepo", "✅ Successfully resubscribed subscription: $subscriptionKey")
            } else {
                Log.w("SupabaseRepo", "Subscription $subscriptionKey not found")
            }
        } catch (e: Exception) {
            Log.e("SupabaseRepo", "❌ Failed to resubscribe subscription $table:$filter: ${e.message}")
        }
    }
    
    /**
     * Test realtime connection by triggering a test update
     */
    suspend fun testRealtimeConnection(deviceId: String) {
        try {
            Log.d("SupabaseRepo", "🧪 Testing realtime connection for device: $deviceId")
            
            // First, ensure unified channel is running
            Log.d("SupabaseRepo", "🔄 Ensuring unified channel is running before test...")
            if (unifiedChannel == null || unifiedChannelJob?.isActive != true) {
                Log.d("SupabaseRepo", "🔄 Starting unified channel for test...")
                initializeUnifiedChannel()
                delay(2000) // Give it time to initialize
            }
            
            var count = 4
            // Test with a simple update to the apk_version table
            val testData = mapOf(
                "version_code" to count++,
                "version_name" to "1.5"
            )
            
            Log.d("SupabaseRepo", "📤 Sending test update to apk_version table...")
            // This will trigger a realtime update if the connection is working
            supabaseConfig.database.from("apk_version")
                .update(testData) {
                    filter {
                        eq("id", "1")
                    }
                }

            Log.d("SupabaseRepo", "✅ Test update sent to apk_version table for device: $deviceId")
            
        } catch (e: Exception) {
            Log.e("SupabaseRepo", "❌ Failed to test realtime connection: ${e.message}")
        }
    }
    
    /**
     * Test if we can receive ANY database changes (for debugging)
     */
    suspend fun testRawRealtimeConnection() {
        try {
            Log.d("SupabaseRepo", "🧪 Testing raw realtime connection - listening to ALL changes")
            
            // Create a test channel to listen to ALL database changes
            val testChannel = supabaseConfig.realtime.channel("test_all_changes_${System.currentTimeMillis()}")
            
            // Listen to ALL tables without filtering
            val flow = testChannel.postgresChangeFlow<PostgresAction>(schema = "public") {
                // No table filter - listen to all tables
            }
                .onEach { action ->
                    Log.d("SupabaseRepo", "🔥 RAW REALTIME EVENT: ${action::class.simpleName}")
                    Log.d("SupabaseRepo", "🔥 RAW EVENT DATA: $action")
                }
                .catch { e ->
                    Log.e("SupabaseRepo", "🔥 RAW REALTIME ERROR: ${e.message}")
                }
            
            // Subscribe to the test channel
            testChannel.subscribe(blockUntilSubscribed = true)
            Log.d("SupabaseRepo", "✅ Raw realtime test channel subscribed")
            
            // Launch the flow
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    flow.collect()
                } catch (e: Exception) {
                    Log.e("SupabaseRepo", "🔥 Raw realtime flow error: ${e.message}")
                }
            }
            
            // Keep it running for 30 seconds
            delay(30000)
            
            // Cleanup
            testChannel.unsubscribe()
            supabaseConfig.realtime.removeChannel(testChannel)
            Log.d("SupabaseRepo", "✅ Raw realtime test completed")
            
        } catch (e: Exception) {
            Log.e("SupabaseRepo", "❌ Failed to test raw realtime connection: ${e.message}")
        }
    }

    /**
     * Unified subscription method that handles all table changes for a device
     * This replaces individual table subscriptions with a single comprehensive subscription
     */
    suspend fun subscribeToAllDeviceTables(
        deviceId: String,
        onOtpUpdate: suspend (Any?) -> Unit,
        onDeviceUpdate: suspend (Any?) -> Unit,
        onScheduleJsonUpdate: suspend (Any?) -> Unit,
        onScreenCaptureUpdate: suspend (Any?) -> Unit,
        onApkVersionUpdate: suspend (Any?) -> Unit
    ): Flow<Map<String, Any?>> = channelFlow {
        try {
            Log.d("SupabaseRepo", "🔄 Starting unified subscription for device: $deviceId")
            
            // Use repository's connection management
            ensureConnected()
            
            // Wait a bit for connection to stabilize
            delay(2000)
            
            // Verify connection is established
            if (!isConnected) {
                Log.w("SupabaseRepo", "⚠️ Connection not established after delay, retrying...")
                ensureConnected()
                delay(1000)
            }

            // Always reinitialize unified channel to ensure flows are running
            Log.d("SupabaseRepo", "🔄 Reinitializing unified channel to ensure flows are running...")
            cleanupUnifiedChannel()
            initializeUnifiedChannel()

            // Define all table subscriptions for this device
            val deviceSubscriptions = mapOf(
                "otp" to mapOf(
                    "filter" to "device_id=eq.$deviceId",
                    "collector" to onOtpUpdate
                ),
                "devices" to mapOf(
                    "filter" to "device_id=eq.$deviceId", 
                    "collector" to onDeviceUpdate
                ),
                "schedule_json" to mapOf(
                    "filter" to "device_id=eq.$deviceId",
                    "collector" to onScheduleJsonUpdate
                ),
                "device_screenshot" to mapOf(
                    "filter" to "device_id=eq.$deviceId",
                    "collector" to onScreenCaptureUpdate
                ),
                "apk_version" to mapOf(
                    "filter" to "id=eq.1",
                    "collector" to onApkVersionUpdate
                )
            )

            // Store all subscriptions
            deviceSubscriptions.forEach { (table, config) ->
                val subscriptionKey = "${table}_${config["filter"]}"
                
                // Store collector for this specific subscription
                val collector: suspend (Any?) -> Unit = { data ->

                    try {
                        println("Recieved Data::${Gson().toJson(data)}")
                        // Send data with table info
                        send(mapOf("table" to table, "data" to data, "subscriptionKey" to subscriptionKey))
                        
                        // Call the specific collector
                        @Suppress("UNCHECKED_CAST")
                        (config["collector"] as suspend (Any?) -> Unit)(data)
                        
                        Log.d("SupabaseRepo", "✅ Processed unified subscription for $table")
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        Log.d("SupabaseRepo", "Unified subscription $subscriptionKey collector cancelled (expected)")
                        throw e
                    } catch (e: Exception) {
                        e.printStackTrace()
                        Log.e("SupabaseRepo", "Error sending data from unified subscription $subscriptionKey: ${e.message}")
                    }
                }

                // Add to table subscriptions
                if (!tableSubscriptions.containsKey(table)) {
                    tableSubscriptions[table] = mutableMapOf()
                }
                tableSubscriptions[table]!![subscriptionKey] = collector

                // Store configuration for auto-resubscribe
                channelConfigs[subscriptionKey] = ChannelConfig(
                    table = table,
                    filter = config["filter"] as String,
                    onlyEvents = listOf(
                        PostgresAction.Insert::class.java,
                        PostgresAction.Update::class.java
                    ),
                    clazz = when (table) {
                        "devices" -> Devices::class.java
                        "schedule_json" -> ScheduleJsonConfig::class.java
                        "apk_version" -> UpdateInfo::class.java
                        "device_screenshot" -> ScreenCaptureInfo::class.java
                        "otp" -> Otp::class.java
                        else -> Any::class.java
                    },
                    collector = collector
                )

                Log.d("SupabaseRepo", "✅ Added unified subscription for $table with key=$subscriptionKey")
            }

            Log.d("SupabaseRepo", "🎯 Unified subscription setup complete for device: $deviceId")

            // Wait for flow to be cancelled
            awaitClose {
                try {
                    // Remove all device subscriptions
                    deviceSubscriptions.forEach { (table, config) ->
                        val subscriptionKey = "${table}_${config["filter"]}"
                        
                        // Remove from table subscriptions
                        tableSubscriptions[table]?.remove(subscriptionKey)
                        if (tableSubscriptions[table]?.isEmpty() == true) {
                            tableSubscriptions.remove(table)
                        }
                        
                        // Remove from channel configs
                        channelConfigs.remove(subscriptionKey)
                        
                        Log.d("SupabaseRepo", "✅ Removed unified subscription $subscriptionKey")
                    }
                    
                    // If no more subscriptions, cleanup unified channel
                    if (tableSubscriptions.isEmpty()) {
                        CoroutineScope(Dispatchers.IO).launch {
                            cleanupUnifiedChannel()
                        }
                    }
                } catch (e: Exception) {
                    Log.e("SupabaseRepo", "Error during unified subscription cleanup: ${e.message}")
                }
            }

        } catch (e: kotlinx.coroutines.CancellationException) {
            Log.d("SupabaseRepo", "Unified subscription cancelled (expected)")
            throw e
        } catch (e: Exception) {
            Log.e("SupabaseRepo", "Error in unified subscription: ${e.message}", e)
            throw e
        }
    }

    /**
     * Normalize Supabase record format to plain JSON
     * Converts from {"content":"value","isString":true} to "value"
     */
    private fun normalizeSupabaseRecord(record: Map<String, Any?>): Map<String, Any?> {
        return record.mapValues { (_, value) ->
            when (value) {
                is Map<*, *> -> {
                    // if Supabase sends {"content":"xyz","isString":true}
                    if (value.containsKey("content")) {
                        value["content"]
                    } else {
                        value // leave it as is
                    }
                }
                else -> value
            }
        }
    }
}
