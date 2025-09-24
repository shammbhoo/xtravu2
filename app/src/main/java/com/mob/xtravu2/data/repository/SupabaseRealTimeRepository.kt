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
     * Ensure the Realtime connection is established
     */
    suspend fun ensureConnected() {
        if (isConnected) return

        try {
            supabaseConfig.realtime.connect()
            isConnected = true
            _isOnline.value = true
            Log.d("SupabaseRepo", "Realtime connected")
            resubscribeAllChannels()
        } catch (e: Exception) {
            isConnected = false
            _isOnline.value = false
            Log.w("SupabaseRepo", "Realtime connect failed: ${e.message}")
            scheduleReconnect()
        }
    }

    private fun scheduleReconnect() {
        retryJob?.cancel()
        retryJob = CoroutineScope(Dispatchers.IO).launch {
            while (!isConnected) {
                delay(5000)
                try {
                    supabaseConfig.realtime.connect()
                    isConnected = true
                    _isOnline.value = true
                    Log.d("SupabaseRepo", "Realtime reconnected")
                    resubscribeAllChannels()
                } catch (e: Exception) {
                    _isOnline.value = false
                    Log.w("SupabaseRepo", "Retry failed: ${e.message}")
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
            val channel = supabaseConfig.realtime.channel(channelId)
            activeChannels[channelId] = channel

            // Store configuration for auto-resubscribe
            channelConfigs[channelId] = ChannelConfig(
                table = table,
                filter = filter,
                onlyEvents = onlyEvents,
                clazz = T::class.java,
                collector = { send(it) }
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

            // Collect flow in this coroutine
            launch { 
                flow.collect { 
                    try {
                        send(it) 
                    } catch (e: Exception) {
                        Log.e("SupabaseRepo", "Error sending data from channel $channelId: ${e.message}")
                    }
                } 
            }

            // ✅ Subscribe AFTER flow is created
            channel.subscribe(blockUntilSubscribed = true)
            Log.d("SupabaseRepo", "Successfully subscribed to $table with channelId=$channelId")

        } catch (e: Exception) {
            Log.e("SupabaseRepo", "Error subscribing to $table with channelId=$channelId: ${e.message}", e)
            throw e
        }

        awaitClose { 
            CoroutineScope(Dispatchers.IO).launch { 
                try {
                    unsubscribe(channelId) 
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

            // Collect flow to original collector
            CoroutineScope(Dispatchers.IO).launch {
                flow.collect { record ->
                    @Suppress("UNCHECKED_CAST")
                    (config.collector as suspend (Any?) -> Unit).invoke(record)
                }
            }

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
            "isOnline" to _isOnline.value
        )
    }
}
