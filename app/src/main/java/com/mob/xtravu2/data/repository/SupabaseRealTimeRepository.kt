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
import com.mob.xtravu2.ui.model.Constants.UNIFIED_CHANNEL_ID
import com.mob.xtravu2.utils.RealtimeMetricsLogger
import kotlinx.serialization.json.Json
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlin.time.Duration.Companion.minutes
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
    private var healthMonitorJob: Job? = null // Track health monitoring job
    private var isReconnecting = false // Prevent multiple simultaneous reconnection attempts
    private var isConnecting = false // Prevent multiple concurrent connection attempts
    private val reconnectLock = Any() // Lock for reconnection synchronization
    private val connectionLock = Any() // Lock for connection synchronization
    private var metricsLogger: RealtimeMetricsLogger? = null
    private var lastMetricsState: Map<String, Any>? = null
    
    // Callback for handling missed updates during disconnection
    private var onReconnectedCallback: (suspend () -> Unit)? = null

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
        Log.d("SupabaseRealTimeRepository", "Metrics logger initialized")
    }
    
    /**
     * Register callback to fetch latest data after reconnection
     * This ensures you don't miss updates that happened while disconnected
     */
    fun setOnReconnectedCallback(callback: suspend () -> Unit) {
        onReconnectedCallback = callback
        Log.d("SupabaseRealTimeRepository", "✅ Reconnection callback registered for catch-up mechanism")
    }
    
    /**
     * Ensure JWT token is valid and refresh if needed
     */
    suspend fun ensureValidSession(): Boolean {
        return try {
            val session = supabaseConfig.auth.currentSessionOrNull()
            if (session == null) {
                Log.w("SupabaseRealTimeRepository", "No active session found")
                return false
            }

            val now: Instant = Clock.System.now()
            val expiresAt: Instant? = session.expiresAt

            if (expiresAt != null && expiresAt < now) {
                Log.w("SupabaseRealTimeRepository", "JWT token expired, attempting refresh...")
                return try {
                    // Refresh with the current refreshToken
                    supabaseConfig.auth.refreshSession(session.refreshToken)
                    Log.d("SupabaseRealTimeRepository", "✅ JWT token refreshed successfully")
                    true
                } catch (e: Exception) {
                    Log.e("SupabaseRealTimeRepository", "❌ Failed to refresh JWT token: ${e.message}")
                    false
                }
            }
            
            Log.d("SupabaseRealTimeRepository", "✅ JWT token is valid")
            true
        } catch (e: Exception) {
            Log.e("SupabaseRealTimeRepository", "❌ Error checking JWT token validity: ${e.message}")
            false
        }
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
     * Ensure the Realtime connection is established
     * "Sticky" connection - trusts existing connection until it actually fails
     * No proactive disconnections, no token expiry checks in fast path
     * Synchronized to prevent multiple concurrent connection attempts
     * JWT validation is reactive (checked only when connection fails)
     */
    suspend fun ensureConnected() {
        // Prevent multiple concurrent connection attempts
        val shouldSkip = synchronized(connectionLock) {
            if (isConnecting) {
                true // Skip - already connecting
            } else if (isConnected && supabaseConfig.isRealtimeConnected()) {
                false // Need to check token outside synchronized block
            } else {
                isConnecting = true
                false // Proceed with connection
            }
        }
        
        if (shouldSkip) {
            Log.d("SupabaseRealTimeRepository", "⏭️ Connection attempt already in progress, skipping")
            return
        }
        
        // Check if connection is already active (trust it until it actually fails)
        if (isConnected && supabaseConfig.isRealtimeConnected()) {
            synchronized(connectionLock) {
                isConnecting = false
            }
            Log.d("SupabaseRealTimeRepository", "✅ Realtime connection already active")
            return
        }
        
        try {
            // Sync connection state first
            syncConnectionState()
            
            // If synced state shows we're connected, trust it
            if (isConnected && supabaseConfig.isRealtimeConnected()) {
                Log.d("SupabaseRealTimeRepository", "✅ Realtime connection active after sync")
                return
            }

            Log.d("SupabaseRealTimeRepository", "🔄 Establishing realtime connection...")
            
            // Let Supabase validate JWT - it will reject invalid tokens automatically
            // This is faster and lets Supabase handle authentication
            supabaseConfig.ensureRealtimeConnection()
            
            // Wait for connection to stabilize
            delay(1000)
            
            // Simple validation without creating test channels
            if (supabaseConfig.isRealtimeConnected()) {
                isConnected = true
                _isOnline.value = true
                Log.d("SupabaseRealTimeRepository", "✅ Realtime connected successfully")
                
                // Only resubscribe if we have configs but no unified channel
                if (channelConfigs.isNotEmpty() && unifiedChannel == null) {
                    resubscribeAllChannels()
                }
                
                logMetricsToFile("Connection established")
            } else {
                throw Exception("Connection not established")
            }
        } catch (e: Exception) {
            isConnected = false
            _isOnline.value = false
            
            // Reactive JWT check - only when connection fails
            val tokenValid = ensureValidSession()
            if (!tokenValid) {
                Log.w("SupabaseRealTimeRepository", "❌ Connection failed due to invalid JWT token")
                logMetricsToFile("Connection failed: Invalid JWT token")
            } else {
                Log.w("SupabaseRealTimeRepository", "❌ Connection failed: ${e.message}")
                logMetricsToFile("Connection failed: ${e.message}")
            }
            
            scheduleReconnect()
            throw e
        } finally {
            // Always reset the connecting flag
            synchronized(connectionLock) {
                isConnecting = false
            }
        }
    }
    

    private fun scheduleReconnect() {
        // Prevent multiple concurrent reconnection attempts
        synchronized(reconnectLock) {
            if (isReconnecting) {
                Log.d("SupabaseRealTimeRepository", "⏭️ Reconnection already in progress, skipping duplicate attempt")
                return
            }
            
            // Cancel any existing retry job before starting a new one
            retryJob?.cancel()
            isReconnecting = true
        }
        
        retryJob = CoroutineScope(Dispatchers.IO).launch {
            try {
                var retryCount = 0
                val maxRetries = 5
                val baseDelay = 2000L // Start with 2 seconds
                
                while (!isConnected && retryCount < maxRetries) {
                    try {
                        delay(baseDelay * (1 shl retryCount)) // Exponential backoff: 2s, 4s, 8s, 16s, 32s
                        retryCount++
                        
                        Log.d("SupabaseRealTimeRepository", "Reconnection attempt $retryCount/$maxRetries")
                        
                        // Check JWT token validity before reconnecting
                        if (!ensureValidSession()) {
                            Log.w("SupabaseRealTimeRepository", "JWT token invalid during reconnection attempt $retryCount")
                            _isOnline.value = false
                            if (retryCount >= maxRetries) {
                                Log.e("SupabaseRealTimeRepository", "Max reconnection attempts reached due to invalid JWT token")
                                break
                            }
                            continue
                        }
                        
                        // Use SupabaseConfig's connection management
                        supabaseConfig.ensureRealtimeConnection()
                        isConnected = true
                        _isOnline.value = true
                        Log.d("SupabaseRealTimeRepository", "Realtime reconnected on attempt $retryCount")
                        resubscribeAllChannels()
                        
                        // Trigger catch-up mechanism to fetch any missed updates
                        onReconnectedCallback?.let { callback ->
                            Log.d("SupabaseRealTimeRepository", "🔄 Triggering catch-up mechanism to fetch missed updates...")
                            try {
                                callback()
                                Log.d("SupabaseRealTimeRepository", "✅ Catch-up completed - all data refreshed")
                            } catch (e: Exception) {
                                Log.e("SupabaseRealTimeRepository", "❌ Error during catch-up: ${e.message}")
                            }
                        }
                        
                        break
                    } catch (e: CancellationException) {
                        Log.d("SupabaseRealTimeRepository", "Reconnection cancelled (expected)")
                        throw e // Re-throw to properly handle cancellation
                    } catch (e: Exception) {
                        _isOnline.value = false
                        Log.w("SupabaseRealTimeRepository", "Retry $retryCount failed: ${e.message}")
                        
                        if (retryCount >= maxRetries) {
                            Log.e("SupabaseRealTimeRepository", "Max reconnection attempts reached, giving up")
                            break
                        }
                    }
                }
            } finally {
                // Always reset the reconnecting flag when done
                synchronized(reconnectLock) {
                    isReconnecting = false
                }
                Log.d("SupabaseRealTimeRepository", "Reconnection attempt completed")
            }
        }
    }

    // Single channel for all table subscriptions to prevent connection conflicts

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
                    Log.d("SupabaseRealTimeRepository", "Subscription $subscriptionKey collector cancelled (expected)")
                    throw e
                } catch (e: Exception) {
                    Log.e("SupabaseRealTimeRepository", "Error sending data from subscription $subscriptionKey: ${e.message}")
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

            Log.d("SupabaseRealTimeRepository", "✅ Added subscription for $table with key=$subscriptionKey to unified channel")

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
                    
                    Log.d("SupabaseRealTimeRepository", "✅ Removed subscription $subscriptionKey from unified channel")
                    
                    // If no more subscriptions, cleanup unified channel
                    if (tableSubscriptions.isEmpty()) {
                        CoroutineScope(Dispatchers.IO).launch {
                            cleanupUnifiedChannel()
                        }
                    }
                } catch (e: Exception) {
                    Log.e("SupabaseRealTimeRepository", "Error during subscription cleanup: ${e.message}")
                }
            }

        } catch (e: kotlinx.coroutines.CancellationException) {
            Log.d("SupabaseRealTimeRepository", "Subscription to $table cancelled (expected)")
            throw e
        } catch (e: Exception) {
            Log.e("SupabaseRealTimeRepository", "Error subscribing to $table: ${e.message}", e)
            throw e
        }
    }

    /**
     * Initialize unified channel for all table subscriptions
     */
    suspend fun initializeUnifiedChannel() {
        try {
            Log.d("SupabaseRealTimeRepository", "🔄 Initializing unified channel for all table subscriptions...")
            
            // Create unified channel
            unifiedChannel = supabaseConfig.realtime.channel(UNIFIED_CHANNEL_ID)
            activeChannels[UNIFIED_CHANNEL_ID] = unifiedChannel!!

            // Create flows for each table that has subscriptions
            val flows = mutableListOf<Flow<Unit>>()
            
            for ((table, subscriptions) in tableSubscriptions) {
                if (subscriptions.isNotEmpty()) {
                    Log.d("SupabaseRealTimeRepository", "🔄 Setting up postgresChangeFlow for table: $table")
                    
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

                                Log.d("SupabaseRealTimeRepository", "📡 Unified channel received update for table: $table, action: ${action::class.simpleName}")
                                Log.d("SupabaseRealTimeRepository", "📡 Action details: $action")
                                Log.d("SupabaseRealTimeRepository", "📡 Record data: $record")

                                // Process each subscription for this table
                                for ((subscriptionKey, collector) in subscriptions) {
                                    try {
                                        // Get the configuration for this subscription
                                        val config = channelConfigs[subscriptionKey]
                                        if (config != null) {
                                            // Check if this action type matches the subscription's filter
                                            val matchesFilter = config.onlyEvents.any { it.isInstance(action) }
                                            
                                            Log.d("SupabaseRealTimeRepository", "🔍 Checking subscription $subscriptionKey: matchesFilter=$matchesFilter, filter=${config.filter}")
                                            Log.d("SupabaseRealTimeRepository", "🔍 Raw record data: $record")
                                            
                                            if (matchesFilter) {
                                                // Apply device_id filtering for device-specific tables
                                                val shouldProcess = if (config.filter.contains("device_id=eq.")) {
                                                    val deviceId = config.filter.substringAfter("device_id=eq.")
                                                    val recordDeviceId = record["device_id"]?.toString()?.removeSurrounding("\"")
                                                    val matchesDeviceId = recordDeviceId == deviceId
                                                    Log.d("SupabaseRealTimeRepository", "🔍 Device ID check: record=$recordDeviceId, filter=$deviceId, matches=$matchesDeviceId")
                                                    Log.d("SupabaseRealTimeRepository", "🔍 Device ID comparison: '$recordDeviceId' == '$deviceId' = $matchesDeviceId")
                                                    matchesDeviceId
                                                } else if (config.filter.contains("id=eq.")) {
                                                    val id = config.filter.substringAfter("id=eq.")
                                                    val recordId = record["id"]?.toString()?.removeSurrounding("\"")
                                                    val matchesId = recordId == id
                                                    Log.d("SupabaseRealTimeRepository", "🔍 ID check: record=$recordId, filter=$id, matches=$matchesId")
                                                    Log.d("SupabaseRealTimeRepository", "🔍 ID comparison: '$recordId' == '$id' = $matchesId")
                                                    matchesId
                                                } else {
                                                    true // No specific filter, process all
                                                }
                                                
                                                if (shouldProcess) {
                                                    try {
                                                        println("Process Record Data::$record")
                                                        
                                                        // Convert record to proper JSON string using Gson
                                                        val recordJson = record.toString()
                                                        Log.d("SupabaseRealTimeRepository", "🔍 Record JSON: $recordJson")
                                                        
                                                        val typedRecord = when (config.clazz) {
                                                            Devices::class.java -> Gson().fromJson(recordJson, Devices::class.java)
                                                            ScheduleJsonConfig::class.java -> Gson().fromJson(recordJson, ScheduleJsonConfig::class.java)
                                                            UpdateInfo::class.java -> Gson().fromJson(recordJson, UpdateInfo::class.java)
                                                            ScreenCaptureInfo::class.java -> Gson().fromJson(recordJson, ScreenCaptureInfo::class.java)
                                                            Otp::class.java -> Gson().fromJson(recordJson, Otp::class.java)
                                                            else -> {
                                                                Log.w("SupabaseRealTimeRepository", "Unknown class type: ${config.clazz.simpleName}, using raw record")
                                                                record
                                                            }
                                                        }
                                                        println("Process record::$typedRecord")
                                                        
                                                        // Call the collector
                                                        collector(typedRecord)
                                                        
                                                        Log.d("SupabaseRealTimeRepository", "✅ Processed subscription $subscriptionKey for table $table")
                                                    } catch (e: Exception) {
                                                        Log.e("SupabaseRealTimeRepository", "Error converting record to ${config.clazz.simpleName}: ${e.message}")
                                                        e.printStackTrace()
                                                        // Still call the collector with the raw record
                                                        collector(record)
                                                        Log.d("SupabaseRealTimeRepository", "✅ Processed subscription $subscriptionKey for table $table (raw record)")
                                                    }
                                                } else {
                                                    Log.d("SupabaseRealTimeRepository", "⏭️ Skipped subscription $subscriptionKey - filter mismatch")
                                                }
                                            } else {
                                                Log.d("SupabaseRealTimeRepository", "⏭️ Skipped subscription $subscriptionKey - action type mismatch")
                                            }
                                        }
                                    } catch (e: Exception) {
                                        Log.e("SupabaseRealTimeRepository", "Error processing subscription $subscriptionKey: ${e.message}")
                                    }
                                }
                                
                            } catch (e: Exception) {
                                Log.e("SupabaseRealTimeRepository", "Error processing unified channel update for table $table: ${e.message}")
                            }
                        }
                        .catch { e ->
                            Log.e("SupabaseRealTimeRepository", "Error in unified channel flow for table $table: ${e.message}")
                            // Attempt to recover
                            try {
                                Log.d("SupabaseRealTimeRepository", "🔄 Attempting to recover unified channel for table $table...")
                                delay(2000)
                                cleanupUnifiedChannel()
                                initializeUnifiedChannel()
                            } catch (recoveryError: Exception) {
                                Log.e("SupabaseRealTimeRepository", "Failed to recover unified channel for table $table: ${recoveryError.message}")
                            }
                        }
                        .map { Unit } // Convert to Unit flow
                    
                    flows.add(flow)
                }
            }

            // Subscribe the unified channel FIRST (before flow collection)
            unifiedChannel!!.subscribe(blockUntilSubscribed = true)
            Log.d("SupabaseRealTimeRepository", "✅ Unified channel subscribed")
            
            // Then start flow collection with robust error handling
            if (flows.isNotEmpty()) {
                val mergedFlow = flows.merge()
                unifiedChannelJob = CoroutineScope(Dispatchers.IO).launch {
                    Log.d("SupabaseRealTimeRepository", "🔄 Starting unified channel flow collection with ${flows.size} table flows")
                    try {
                        mergedFlow
                            .catch { e ->
                                Log.e("SupabaseRealTimeRepository", "❌ Flow collection error: ${e.message}")
                                // Don't stop - log and continue
                            }
                            .collect { 
                                // Flow is actively collecting
                                Log.v("SupabaseRealTimeRepository", "Flow collection active")
                            }
                        Log.w("SupabaseRealTimeRepository", "⚠️ Flow collection ended unexpectedly!")
                    } catch (e: CancellationException) {
                        Log.d("SupabaseRealTimeRepository", "Flow collection cancelled (expected)")
                    } catch (e: Exception) {
                        Log.e("SupabaseRealTimeRepository", "❌ Critical flow collection error: ${e.message}")
                        e.printStackTrace()
                    }
                }
                
                // Verify the job is running
                delay(500)
                if (unifiedChannelJob?.isActive != true) {
                    Log.e("SupabaseRealTimeRepository", "❌ WARNING: Flow collection job is not active!")
                } else {
                    Log.d("SupabaseRealTimeRepository", "✅ Flow collection job is running")
                }
            } else {
                Log.w("SupabaseRealTimeRepository", "⚠️ No flows to collect for unified channel")
            }
            
            Log.d("SupabaseRealTimeRepository", "✅ Unified channel initialized successfully for ${flows.size} tables")
            
        } catch (e: Exception) {
            Log.e("SupabaseRealTimeRepository", "❌ Failed to initialize unified channel: ${e.message}")
            throw e
        }
    }

    /**
     * Cleanup unified channel
     */
    suspend fun cleanupUnifiedChannel() {
        try {
            Log.d("SupabaseRealTimeRepository", "🔄 Cleaning up unified channel...")
            
            unifiedChannelJob?.cancel()
            unifiedChannelJob = null
            
            unifiedChannel?.let { channel ->
                channel.unsubscribe()
                supabaseConfig.realtime.removeChannel(channel)
            }
            
            unifiedChannel = null
            activeChannels.remove(UNIFIED_CHANNEL_ID)
            
            Log.d("SupabaseRealTimeRepository", "✅ Unified channel cleaned up successfully")
            
        } catch (e: Exception) {
            Log.e("SupabaseRealTimeRepository", "Error cleaning up unified channel: ${e.message}")
        }
    }

    /**
     * Resubscribe all channels safely with queued event handling (unified channel approach)
     */
    suspend fun resubscribeAllChannels() {
        Log.d("SupabaseRealTimeRepository", "🔄 Starting resubscription of unified channel...")
        
        if (channelConfigs.isEmpty()) {
            Log.w("SupabaseRealTimeRepository", "⚠️ No channel configs found to resubscribe")
            return
        }
        
        Log.d("SupabaseRealTimeRepository", "📋 Found ${channelConfigs.size} channel configs to resubscribe")
        Log.d("SupabaseRealTimeRepository", "⏰ Any backend changes during unsubscribe period will be automatically received")
        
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
            
            Log.d("SupabaseRealTimeRepository", "✅ Successfully resubscribed unified channel with ${channelConfigs.size} subscriptions")
            
        } catch (e: Exception) {
            Log.e("SupabaseRealTimeRepository", "❌ Failed to resubscribe unified channel: ${e.message}")
        }
        
        // Log final status and wait for queued events to be processed
        delay(2000) // Wait for queued events to be processed
        val finalMetrics = getRealtimePerformanceMetrics()
        Log.d("SupabaseRealTimeRepository", "🔄 Resubscription completed. Final status: $finalMetrics")
        Log.d("SupabaseRealTimeRepository", "✅ All queued events from unsubscribe period have been processed")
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
        
        Log.d("SupabaseRealTimeRepository", "Unsubscribed subscription: $subscriptionKey")
        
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
            
            Log.d("SupabaseRealTimeRepository", "Unsubscribed all channels and cleaned up unified channel")
        } catch (e: Exception) {
            Log.e("SupabaseRealTimeRepository", "Error unsubscribing all channels: ${e.message}")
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
            
            Log.d("SupabaseRealTimeRepository", "Successfully unsubscribed from subscription: $subscriptionKey")
            
            // If no more subscriptions, cleanup unified channel
            if (channelConfigs.isEmpty()) {
                cleanupUnifiedChannel()
            }
        } catch (e: Exception) {
            Log.e("SupabaseRealTimeRepository", "Error unsubscribing from subscription $table:$filter: ${e.message}")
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
     * Get detailed subscription information for debugging
     */
    fun getDetailedSubscriptionInfo(): Map<String, Any> {
        return mapOf(
            "isConnected" to isConnected,
            "unifiedChannelActive" to (unifiedChannel != null),
            "unifiedChannelJobActive" to (unifiedChannelJob?.isActive ?: false),
            "activeChannelsCount" to activeChannels.size,
            "channelConfigsCount" to channelConfigs.size,
            "tableSubscriptionsCount" to tableSubscriptions.values.sumOf { it.size },
            "isOnline" to _isOnline.value,
            "supabaseConfigConnected" to supabaseConfig.isRealtimeConnected(),
            "activeChannels" to activeChannels.keys.toList(),
            "channelConfigs" to channelConfigs.mapValues { (key, config) ->
                mapOf(
                    "table" to config.table,
                    "filter" to config.filter,
                    "onlyEvents" to config.onlyEvents.map { it.simpleName }
                )
            },
            "tableSubscriptions" to tableSubscriptions.mapValues { it.value.keys.toList() },
            "lastUpdateTime" to System.currentTimeMillis()
        )
    }
    
    /**
     * Diagnose why realtime updates might not be working
     */
    fun diagnoseRealtimeIssues(): String {
        val sb = StringBuilder()
        sb.appendLine("🔍 Realtime Connection Diagnosis:")
        sb.appendLine("================================")
        sb.appendLine("Connection Status:")
        sb.appendLine("  - isConnected: $isConnected")
        sb.appendLine("  - SupabaseConfig connected: ${supabaseConfig.isRealtimeConnected()}")
        sb.appendLine("  - isOnline: ${_isOnline.value}")
        sb.appendLine()
        sb.appendLine("Channel Status:")
        sb.appendLine("  - Unified channel exists: ${unifiedChannel != null}")
        sb.appendLine("  - Flow collection job active: ${unifiedChannelJob?.isActive ?: false}")
        sb.appendLine("  - Active channels: ${activeChannels.size}")
        sb.appendLine("  - Channel configs: ${channelConfigs.size}")
        sb.appendLine("  - Table subscriptions: ${tableSubscriptions.values.sumOf { it.size }}")
        sb.appendLine()
        sb.appendLine("Subscriptions Details:")
        tableSubscriptions.forEach { (table, subs) ->
            sb.appendLine("  - $table: ${subs.size} subscriptions")
            subs.keys.forEach { key ->
                sb.appendLine("    • $key")
            }
        }
        sb.appendLine()
        sb.appendLine("💡 Potential Issues:")
        if (!isConnected) sb.appendLine("  ⚠️ Not connected to realtime")
        if (unifiedChannel == null) sb.appendLine("  ⚠️ Unified channel is null")
        if (unifiedChannelJob?.isActive != true) sb.appendLine("  ⚠️ Flow collection job is NOT running!")
        if (channelConfigs.isEmpty()) sb.appendLine("  ⚠️ No channel configs (no subscriptions)")
        if (tableSubscriptions.isEmpty()) sb.appendLine("  ⚠️ No table subscriptions")
        
        return sb.toString()
    }
    
    /**
     * Sync connection state with SupabaseConfig
     */
    fun syncConnectionState() {
        val configConnected = supabaseConfig.isRealtimeConnected()
        if (configConnected != isConnected) {
            Log.d("SupabaseRealTimeRepository", "Syncing connection state: config=$configConnected, repo=$isConnected")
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
     * Get JWT token status for debugging
     */
    suspend fun getJwtTokenStatus(): Map<String, Any> {
        return try {
            val session = supabaseConfig.auth.currentSessionOrNull()
            if (session == null) {
                mapOf(
                    "hasSession" to false,
                    "isValid" to false,
                    "error" to "No active session found"
                )
            } else {
                val now: Instant = Clock.System.now()
                val expiresAt: Instant? = session.expiresAt
                val isExpired = expiresAt != null && expiresAt < now
                val isExpiringSoon = expiresAt != null && expiresAt < now.plus(5.minutes)
                
                mapOf(
                    "hasSession" to true,
                    "isValid" to !isExpired,
                    "isExpired" to isExpired,
                    "isExpiringSoon" to isExpiringSoon,
                    "expiresAt" to (expiresAt?.toString() ?: "null"),
                    "currentTime" to now.toString(),
                    "timeUntilExpiry" to (if (expiresAt != null) (expiresAt.toEpochMilliseconds() - now.toEpochMilliseconds()) / 1000 else 0L)
                )
            }
        } catch (e: Exception) {
            mapOf(
                "hasSession" to false,
                "isValid" to false,
                "error" to (e.message ?: "Unknown error")
            )
        }
    }
    
    /**
     * Force immediate reconnection for instant updates (unified channel approach)
     */
    suspend fun forceReconnectForInstantUpdates() {
        Log.d("SupabaseRealTimeRepository", "🔄 Forcing reconnection for instant real-time updates...")
        try {
            // Check JWT token validity first
            if (!ensureValidSession()) {
                Log.w("SupabaseRealTimeRepository", "❌ JWT token invalid, cannot force reconnect")
                isConnected = false
                _isOnline.value = false
                logMetricsToFile("Force reconnect failed: JWT token invalid")
                return
            }
            
            // Cleanup unified channel first
            cleanupUnifiedChannel()
            
            // Force reconnect
            supabaseConfig.forceReconnect()
            
            // Update connection state
            isConnected = true
            _isOnline.value = true
            
            // Resubscribe all channels for instant updates
            resubscribeAllChannels()
            
            Log.d("SupabaseRealTimeRepository", "✅ Reconnected successfully - real-time updates active")
            logMetricsToFile("Force reconnect successful")
        } catch (e: Exception) {
            Log.e("SupabaseRealTimeRepository", "❌ Failed to force reconnect: ${e.message}")
            isConnected = false
            _isOnline.value = false
            logMetricsToFile("Force reconnect failed: ${e.message}")
        }
    }
    
    /**
     * Monitor subscription health - PASSIVE MODE
     * Only logs connection status, does NOT trigger automatic reconnections
     * Let Supabase handle connection issues naturally
     */
    suspend fun monitorSubscriptionHealth() {
        while (true) {
            try {
                delay(120000) // Check every 2 minutes (very passive)
                
                val metrics = getRealtimePerformanceMetrics()
                val channelConfigsCount = metrics["channelConfigsCount"] as? Int ?: 0
                val unifiedChannelActive = metrics["unifiedChannelActive"] as? Boolean ?: false
                val isConnected = metrics["isConnected"] as? Boolean ?: false
                val supabaseConfigConnected = metrics["supabaseConfigConnected"] as? Boolean ?: false
                
                // Just log status - NO automatic reconnections
                if (channelConfigsCount > 0) {
                    if (isConnected && unifiedChannelActive) {
                        Log.d("SupabaseRealTimeRepository", "✅ Connection healthy: unified channel active with $channelConfigsCount subscriptions")
                    } else {
                        Log.w("SupabaseRealTimeRepository", "⚠️ Connection issue detected (connected: $isConnected, channel: $unifiedChannelActive, config: $supabaseConfigConnected)")
                        Log.w("SupabaseRealTimeRepository", "💡 Not auto-reconnecting - let Supabase handle it naturally")
                    }
                } else {
                    Log.d("SupabaseRealTimeRepository", "ℹ️ No subscriptions active")
                }
                
            } catch (e: Exception) {
                Log.e("SupabaseRealTimeRepository", "Error in health monitoring: ${e.message}")
            }
        }
    }
    
    /**
     * Start health monitoring (singleton-safe)
     * Only starts if not already running
     */
    fun startHealthMonitoring() {
        // Only start if not already running (singleton protection)
        if (healthMonitorJob?.isActive == true) {
            Log.d("SupabaseRealTimeRepository", "Health monitoring already running")
            return
        }
        
        healthMonitorJob = CoroutineScope(Dispatchers.IO).launch {
            Log.d("SupabaseRealTimeRepository", "Starting health monitoring (singleton instance)")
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
                Log.d("SupabaseRealTimeRepository", "🔄 Force resubscribing all channels...")
                resubscribeAllChannels()
            } catch (e: Exception) {
                Log.e("SupabaseRealTimeRepository", "Error force resubscribing all channels: ${e.message}")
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
                Log.d("SupabaseRealTimeRepository", "🔄 Resubscribing subscription: $subscriptionKey")
                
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
                
                Log.d("SupabaseRealTimeRepository", "✅ Successfully resubscribed subscription: $subscriptionKey")
            } else {
                Log.w("SupabaseRealTimeRepository", "Subscription $subscriptionKey not found")
            }
        } catch (e: Exception) {
            Log.e("SupabaseRealTimeRepository", "❌ Failed to resubscribe subscription $table:$filter: ${e.message}")
        }
    }
    
    /**
     * Test realtime connection by triggering a test update
     */
    suspend fun testRealtimeConnection(deviceId: String) {
        try {
            Log.d("SupabaseRealTimeRepository", "🧪 Testing realtime connection for device: $deviceId")
            
            // First, ensure unified channel is running
            Log.d("SupabaseRealTimeRepository", "🔄 Ensuring unified channel is running before test...")
            if (unifiedChannel == null || unifiedChannelJob?.isActive != true) {
                Log.d("SupabaseRealTimeRepository", "🔄 Starting unified channel for test...")
                initializeUnifiedChannel()
                delay(2000) // Give it time to initialize
            }
            
            var count = 4
            // Test with a simple update to the apk_version table
            val testData = mapOf(
                "version_code" to count++,
                "version_name" to "1.5"
            )
            
            Log.d("SupabaseRealTimeRepository", "📤 Sending test update to apk_version table...")
            // This will trigger a realtime update if the connection is working
            supabaseConfig.database.from("apk_version")
                .update(testData) {
                    filter {
                        eq("id", "1")
                    }
                }

            Log.d("SupabaseRealTimeRepository", "✅ Test update sent to apk_version table for device: $deviceId")
            
        } catch (e: Exception) {
            Log.e("SupabaseRealTimeRepository", "❌ Failed to test realtime connection: ${e.message}")
        }
    }
    
    /**
     * Test if we can receive ANY database changes (for debugging)
     */
    suspend fun testRawRealtimeConnection() {
        try {
            Log.d("SupabaseRealTimeRepository", "🧪 Testing raw realtime connection - listening to ALL changes")
            
            // Create a test channel to listen to ALL database changes
            val testChannel = supabaseConfig.realtime.channel("test_all_changes_${System.currentTimeMillis()}")
            
            // Listen to ALL tables without filtering
            val flow = testChannel.postgresChangeFlow<PostgresAction>(schema = "public") {
                // No table filter - listen to all tables
            }
                .onEach { action ->
                    Log.d("SupabaseRealTimeRepository", "🔥 RAW REALTIME EVENT: ${action::class.simpleName}")
                    Log.d("SupabaseRealTimeRepository", "🔥 RAW EVENT DATA: $action")
                }
                .catch { e ->
                    Log.e("SupabaseRealTimeRepository", "🔥 RAW REALTIME ERROR: ${e.message}")
                }
            
            // Subscribe to the test channel
            testChannel.subscribe(blockUntilSubscribed = true)
            Log.d("SupabaseRealTimeRepository", "✅ Raw realtime test channel subscribed")
            
            // Launch the flow
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    flow.collect()
                } catch (e: Exception) {
                    Log.e("SupabaseRealTimeRepository", "🔥 Raw realtime flow error: ${e.message}")
                }
            }
            
            // Keep it running for 30 seconds
            delay(30000)
            
            // Cleanup
            testChannel.unsubscribe()
            supabaseConfig.realtime.removeChannel(testChannel)
            Log.d("SupabaseRealTimeRepository", "✅ Raw realtime test completed")
            
        } catch (e: Exception) {
            Log.e("SupabaseRealTimeRepository", "❌ Failed to test raw realtime connection: ${e.message}")
        }
    }
    
    /**
     * Test device pairing/unpairing by simulating a device update
     */
    suspend fun testDevicePairingUpdate(deviceId: String) {
        try {
            Log.d("SupabaseRealTimeRepository", "🧪 Testing device pairing update for device: $deviceId")
            
            // Get current device data
            val currentDevice = supabaseConfig.database
                .from("devices")
                .select() {
                    filter {
                        eq("device_id", deviceId)
                    }
                }
                .decodeList<Devices>()
                .firstOrNull()
            
            Log.d("SupabaseRealTimeRepository", "📊 Current device data: $currentDevice")
            
            if (currentDevice == null) {
                Log.w("SupabaseRealTimeRepository", "⚠️ Device not found for deviceId: $deviceId")
                return
            }
            
            // Toggle the pair status
            val newPairStatus = !(currentDevice.pair ?: false)
            
            // Update the device pair status
            supabaseConfig.database
                .from("devices")
                .update(mapOf("pair" to newPairStatus)) {
                    filter {
                        eq("device_id", deviceId)
                    }
                }
            
            Log.d("SupabaseRealTimeRepository", "✅ Device pair status updated to: $newPairStatus")
            Log.d("SupabaseRealTimeRepository", "🔄 This should trigger a realtime update if the connection is working")
            
        } catch (e: Exception) {
            Log.e("SupabaseRealTimeRepository", "❌ Failed to test device pairing update: ${e.message}")
        }
    }
    

    
    /**
     * Start realtime subscriptions for authenticated user
     * Wrapper method that delegates to subscribeToAllDeviceTables
     * Connection and authentication are handled automatically
     */
    suspend fun startRealtimeSubscriptionsWhenAuthenticated(
        deviceId: String,
        onOtpUpdate: suspend (Any?) -> Unit,
        onDeviceUpdate: suspend (Any?) -> Unit,
        onScheduleJsonUpdate: suspend (Any?) -> Unit,
        onScreenCaptureUpdate: suspend (Any?) -> Unit,
        onApkVersionUpdate: suspend (Any?) -> Unit
    ): Flow<Map<String, Any?>> {
        Log.d("SupabaseRealTimeRepository", "🔄 Starting realtime subscriptions for device: $deviceId")
        
        // Delegate to main subscription method (handles connection and auth)
        return subscribeToAllDeviceTables(
            deviceId = deviceId,
            onOtpUpdate = onOtpUpdate,
            onDeviceUpdate = onDeviceUpdate,
            onScheduleJsonUpdate = onScheduleJsonUpdate,
            onScreenCaptureUpdate = onScreenCaptureUpdate,
            onApkVersionUpdate = onApkVersionUpdate
        )
    }

    /**
     * Unified subscription method that handles all table changes for a device
     * Automatically establishes connection and handles authentication
     * Optimized for performance - minimal delays and checks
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
            Log.d("SupabaseRealTimeRepository", "🔄 Starting unified subscription for device: $deviceId")
            
            // Ensure connection is established (will handle JWT validation if needed)
            ensureConnected()
            
            // Brief wait for connection to stabilize
            delay(1000)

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
                        
                        Log.d("SupabaseRealTimeRepository", "✅ Processed unified subscription for $table")
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        Log.d("SupabaseRealTimeRepository", "Unified subscription $subscriptionKey collector cancelled (expected)")
                        throw e
                    } catch (e: Exception) {
                        e.printStackTrace()
                        Log.e("SupabaseRealTimeRepository", "Error sending data from unified subscription $subscriptionKey: ${e.message}")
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
                        "otp" -> Otp::class.java
                        "devices" -> Devices::class.java
                        "schedule_json" -> ScheduleJsonConfig::class.java
                        "apk_version" -> UpdateInfo::class.java
                        "device_screenshot" -> ScreenCaptureInfo::class.java
                        else -> Any::class.java
                    },
                    collector = collector
                )

                Log.d("SupabaseRealTimeRepository", "✅ Added unified subscription for $table with key=$subscriptionKey")
            }

            // Now initialize unified channel after all subscriptions are set up
            Log.d("SupabaseRealTimeRepository", "🔄 Initializing unified channel with ${tableSubscriptions.size} tables...")
            cleanupUnifiedChannel()
            initializeUnifiedChannel()

            Log.d("SupabaseRealTimeRepository", "🎯 Unified subscription setup complete for device: $deviceId")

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
                        
                        Log.d("SupabaseRealTimeRepository", "✅ Removed unified subscription $subscriptionKey")
                    }
                    
                    // If no more subscriptions, cleanup unified channel
                    if (tableSubscriptions.isEmpty()) {
                        CoroutineScope(Dispatchers.IO).launch {
                            cleanupUnifiedChannel()
                        }
                    }
                } catch (e: Exception) {
                    Log.e("SupabaseRealTimeRepository", "Error during unified subscription cleanup: ${e.message}")
                }
            }

        } catch (e: kotlinx.coroutines.CancellationException) {
            Log.d("SupabaseRealTimeRepository", "Unified subscription cancelled (expected)")
            throw e
        } catch (e: Exception) {
            Log.e("SupabaseRealTimeRepository", "Error in unified subscription: ${e.message}", e)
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
