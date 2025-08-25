package com.mob.xtravu2.data.repository

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.mob.xtravu2.data.SupabaseConfig
import com.mob.xtravu2.data.model.DeviceTelemetry
import com.mob.xtravu2.data.model.Devices
import com.mob.xtravu2.data.model.GenerateDeviceOtp
import com.mob.xtravu2.data.model.Otp
import com.mob.xtravu2.data.model.PlaylistConfig
import com.mob.xtravu2.data.model.PlaylistData
import com.mob.xtravu2.data.model.ScreenResolution
import io.github.jan.supabase.gotrue.providers.builtin.Email
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

import io.github.jan.supabase.realtime.RealtimeChannel
import kotlinx.coroutines.flow.flow

import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion







@Singleton
class SupabaseRepository @Inject constructor(
    private val supabaseConfig: SupabaseConfig
) {


    suspend fun signOut(): Result<Unit> {
        return try {
            supabaseConfig.auth.signOut()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Device management methods  telemetry_data
    suspend fun insertDeviceTelemetryData(deviceTelemetry: DeviceTelemetry): Result<DeviceTelemetry> {
        return try {
            Log.d("SupabaseRepository", "Attempting to insert telemetry data: $deviceTelemetry")

            // Try upsert first
            val response = supabaseConfig.database
                .from("telemetry_data")
                .upsert(deviceTelemetry)

            Log.d("SupabaseRepository", "Telemetry data upsert successful")

            // For upsert operations, we don't always get a response back
            // So we'll return the original data as confirmation
            Result.success(deviceTelemetry)

        } catch (e: Exception) {
            Log.e("SupabaseRepository", "Upsert failed, trying insert: ${e.message}", e)

            try {
                // Fallback to insert if upsert fails
                supabaseConfig.database
                    .from("telemetry_data")
                    .insert(deviceTelemetry)

                Log.d("SupabaseRepository", "Telemetry data insert successful")
                Result.success(deviceTelemetry)

            } catch (insertException: Exception) {
                Log.e("SupabaseRepository", "Both upsert and insert failed: ${insertException.message}", insertException)
                Result.failure(insertException)
            }
        }
    }



    suspend fun signIn(userEmail: String?, userPwd: String?): Result<String?> {
        println("email::$userEmail; password::$userPwd")

        return try {
            val session = supabaseConfig.auth.signInWith(Email) {
                this.email = userEmail.toString()
                this.password = userPwd.toString()
            }
            println("✅ Signed in! Access token: ${session}")
            val token=supabaseConfig.auth.currentAccessTokenOrNull()
            println("CurrentAccessToken::$token")
            Result.success(token)
        } catch (e: Exception) {
            println("⚠️ Sign in failed: ${e.message}")
            Result.failure(e)
        }

    }
    suspend fun loginWithEmail(emails: String, passwords: String) {
        try {
            val session = supabaseConfig.auth.signInWith(Email) {
                this.email = emails
                this.password = passwords
            }
            println("✅ Logged in, token: ${session}")
            return session
        } catch (e: Exception) {
            println("❌ Login failed: ${e.message}")
        }
    }
    // Device management methods
    suspend fun createDevice(device: GenerateDeviceOtp): Result<GenerateDeviceOtp> {
        return try {
            val response = supabaseConfig.database
                .from("devices")
                .upsert(device) {
                    select(Columns.list("device_id"))
                }
            val createdDevice = response.decodeSingle<GenerateDeviceOtp>()
            Result.success(createdDevice)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getDeviceById(deviceId: String): Result<GenerateDeviceOtp?> {
        return try {
            val response = supabaseConfig.database
                .from("devices")
                .select(Columns.list("device_id")) {
                    filter{
                        eq("device_id", deviceId)
                    }
                }
            val devices = response.decodeList<GenerateDeviceOtp>()
            Result.success(devices.firstOrNull())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }


    suspend fun getDevice(): Result<GenerateDeviceOtp?> {
        return try {
            val response = supabaseConfig.database
                .from("devices")
                .select()
            val devices = response.decodeList<GenerateDeviceOtp>()
            Result.success(devices.firstOrNull())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    suspend fun generateToOtp(deviceId: String): String? {
        Log.d("SupabaseRepository", "Generating OTP for deviceID: $deviceId")

        // Retry logic with exponential backoff
        var lastException: Exception? = null
        repeat(3) { attempt ->
            try {
                Log.d("SupabaseRepository", "Attempt ${attempt + 1} to generate OTP")

                val response = supabaseConfig.database
                    .rpc("generate_device_otp", mapOf("p_device_id" to deviceId))

                Log.d("SupabaseRepository", "OTP generated successfully")
                return response.data

            } catch (e: Exception) {
                lastException = e
                Log.e("SupabaseRepository", "Attempt ${attempt + 1} failed: ${e.message}", e)

                if (attempt < 2) { // Don't sleep on the last attempt
                    val delayMs = (1000L * (1 shl attempt)) // Exponential backoff: 1s, 2s, 4s
                    Log.d("SupabaseRepository", "Retrying in ${delayMs}ms...")
                    kotlinx.coroutines.delay(delayMs)
                }
            }
        }

        Log.e("SupabaseRepository", "All attempts to generate OTP failed", lastException)
        return null
    }

    suspend fun deleteDevice(deviceId: String): Result<Unit> {
        return try {
            supabaseConfig.database
                .from("devices")
                .delete {
                    filter{
                        eq("device_id", deviceId)
                    }

                }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Storage methods
    suspend fun uploadFile(bucket: String, path: String, data: ByteArray): Result<String> {
        return try {
            supabaseConfig.storage
                .from(bucket)
                .upload(path, data)
            Result.success(path)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun subscribeToDeviceChanges(deviceId: String): Flow<Otp> {
        Log.d("SupabaseRepository", "Starting subscription to device changes for deviceId: $deviceId")

        try {
            // Connect first
            supabaseConfig.realtime.connect()
            Log.d("SupabaseRepository", "Realtime connection established")

            val channel: RealtimeChannel = supabaseConfig.realtime.channel("realtime:public:otp")
            Log.d("SupabaseRepository", "Channel created: realtime:public:otp")

            // Create flow for changes
            val flow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                table = "otp"
                filter = "device_id=eq.$deviceId"
            }
                .filter { action ->
                    Log.d("SupabaseRepository", "Received action: $action")
                    action is PostgresAction.Insert || action is PostgresAction.Update
                }
                .map { action ->
                    Log.d("SupabaseRepository", "Processing action: $action")
                    val record = when (action) {
                        is PostgresAction.Insert -> {
                            Log.d("SupabaseRepository", "Insert action record: ${action.record}")
                            action.record
                        }
                        is PostgresAction.Update -> {
                            Log.d("SupabaseRepository", "Update action record: ${action.record}")
                            action.record
                        }
                        else -> {
                            Log.d("SupabaseRepository", "Unknown action type: ${action.javaClass.simpleName}")
                            emptyMap()
                        }
                    }

                    Log.d("SupabaseRepository", "Raw record data: $record")

                    // Check if record is empty
                    if (record.isEmpty()) {
                        Log.w("SupabaseRepository", "Empty record received from Supabase")
                    }

                    val gson = Gson()
                   // val json = gson.toJson(record)
                    val otpData: Otp = gson.fromJson("$record", Otp::class.java)
                    println("by  otp data deviceEmaildeviceEmail::"+otpData.device_email)
                    println("otpData::$otpData")

                    val deviceEmail=record["device_email"]
                    println("deviceEmaildeviceEmail::$deviceEmail")


                    Log.d("SupabaseRepository", "Created Otp object: $otpData")
                    otpData
                }

            // Must subscribe AFTER setting flow
            channel.subscribe(blockUntilSubscribed = true)
            Log.d("SupabaseRepository", "Channel subscribed successfully")

            return flow

        } catch (e: Exception) {
            Log.e("SupabaseRepository", "Error in subscribeToDeviceChanges: ${e.message}", e)
            throw e
        }
    }
    suspend fun subscribeToCheckDevicesForPlaylistUpdate(deviceId: String): Flow<Devices> {
        Log.d("SupabaseRepository", "Starting subscription for deviceId: $deviceId")

        return flow {
            try {
                // 1. Ensure realtime connection is established
                Log.d("SupabaseRepository", "Establishing realtime connection...")
                supabaseConfig.realtime.connect()
                
                // Wait for connection to stabilize
                kotlinx.coroutines.delay(1000)
                
                // 2. Create the main channel for devices table
                val channel = supabaseConfig.realtime.channel("realtime:public:devices")
                Log.d("SupabaseRepository", "Main channel created: realtime:public:devices")

                // 3. Query the initial device row first
                Log.d("SupabaseRepository", "Querying initial device data for deviceId: $deviceId")
                val response = supabaseConfig.database
                    .from("devices")
                    .select() {
                        filter {
                            eq("device_id", deviceId)
                        }
                    }

                val initial: Devices? = response.decodeList<Devices>().firstOrNull()
                Log.d("SupabaseRepository", "Initial device data: $initial")

                // 4. Emit initial data immediately if available
                if (initial != null) {
                    Log.d("SupabaseRepository", "Emitting initial device data: $initial")
                    emit(initial)
                } else {
                    Log.w("SupabaseRepository", "No initial device data found for deviceId: $deviceId")
                }

                // 5. Create and subscribe to realtime flow
                Log.d("SupabaseRepository", "Setting up realtime subscription...")
                
                // Create the postgres change flow
                val postgresFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "devices"
                    filter = "device_id=eq.$deviceId"
                }
                
                // Subscribe to the channel BEFORE processing the flow
                Log.d("SupabaseRepository", "Subscribing to channel...")
                channel.subscribe(blockUntilSubscribed = true)
                Log.d("SupabaseRepository", "Channel subscribed successfully")

                // 6. Process the realtime flow
                Log.d("SupabaseRepository", "Starting to process realtime updates...")
                postgresFlow
                    .filter { action: PostgresAction ->
                        Log.d("SupabaseRepository", "Received realtime action: $action for deviceId: $deviceId")
                        action is PostgresAction.Insert || action is PostgresAction.Update
                    }
                    .map { action: PostgresAction ->
                        val record = when (action) {
                            is PostgresAction.Insert -> action.record
                            is PostgresAction.Update -> action.record
                            else -> emptyMap()
                        }

                        Log.d("SupabaseRepository", "Processing realtime record: $record")
                        val gson = Gson()
                        val device = gson.fromJson(record.toString(), Devices::class.java)
                        Log.d("SupabaseRepository", "Parsed device from realtime: $device")
                        device
                    }
                    .collect { device ->
                        Log.d("SupabaseRepository", "Emitting realtime device update: $device")
                        emit(device)
                    }

            } catch (e: Exception) {
                Log.e("SupabaseRepository", "Error in subscribeToCheckDevicesForPlaylistUpdate: ${e.message}", e)
                throw e
            }
        }
    }


    



    suspend fun getPlaylistChangeData(playlist_id: String): Result<PlaylistData?> {
        return try {
            val response = supabaseConfig.database
                .from("playlist")
                .select() {
                    filter{
                        eq("playlist_id", playlist_id)
                    }
                }
            val playlist = response.decodeList<PlaylistData>()
            Result.success(playlist.firstOrNull())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getDeviceTableData(deviceId: String): Result<Devices?> {
        return try {
            val response = supabaseConfig.database
                .from("devices")
                .select() {
                    filter{
                        eq("device_id", deviceId)
                    }
                }
            val devicesData = response.decodeList<Devices>()
            Result.success(devicesData.firstOrNull())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }


    suspend fun getSubscribePlaylistChangeData(playlist_id: String): Flow<PlaylistData>{
        Log.d("SupabaseRepository", "Starting subscription to device changes for deviceId: $playlist_id")

        try {
            // Connect first
            supabaseConfig.realtime.connect()
            Log.d("SupabaseRepository", "Realtime connection established")

            val channel: RealtimeChannel = supabaseConfig.realtime.channel("playlist")
            Log.d("SupabaseRepository", "Channel created: playlist")

            // Create flow for changes
            val flow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                table = "playlist"
                filter = "playlist_id=eq.$playlist_id"
            }
                .filter { action ->
                    Log.d("SupabaseRepository", "Received action: $action")
                    action is PostgresAction.Insert || action is PostgresAction.Update
                }
                .map { action ->
                    Log.d("SupabaseRepository", "Processing action: $action")
                    val record = when (action) {
                        is PostgresAction.Insert -> {
                            Log.d("SupabaseRepository", "Insert action record: ${action.record}")
                            action.record
                        }
                        is PostgresAction.Update -> {
                            Log.d("SupabaseRepository", "Update action record: ${action.record}")
                            action.record
                        }
                        else -> {
                            Log.d("SupabaseRepository", "Unknown action type: ${action.javaClass.simpleName}")
                            emptyMap()
                        }
                    }

                    Log.d("SupabaseRepository", "Raw record data: $record")

                    // Check if record is empty
                    if (record.isEmpty()) {
                        Log.w("SupabaseRepository", "Empty record received from Supabase")
                        throw Exception("Empty record received from Supabase")
                    }

                    try {
                        val gson = Gson()
                        val jsonString = gson.toJson(record)
                        Log.d("SupabaseRepository", "JSON string created: $jsonString")
                        
                        val playlistData: PlaylistData = gson.fromJson(jsonString, PlaylistData::class.java)
                        Log.d("SupabaseRepository", "Created PlaylistData object: $playlistData")
                        playlistData
                    } catch (e: Exception) {
                        Log.e("SupabaseRepository", "Error parsing record to PlaylistData: ${e.message}", e)
                        Log.e("SupabaseRepository", "Record that failed: $record")
                        throw e
                    }
                }

            // Must subscribe AFTER setting flow
            channel.subscribe(blockUntilSubscribed = true)
            Log.d("SupabaseRepository", "Channel subscribed successfully")

            return flow

        } catch (e: Exception) {
            Log.e("SupabaseRepository", "Error in subscribeToDeviceChanges: ${e.message}", e)
            throw e
        }
    }
}