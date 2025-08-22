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

                    try {

                    }
                    catch (e: Exception){
                        e.printStackTrace()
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
        Log.d("SupabaseRepository", "Starting subscription to device changes for deviceId: $deviceId")

        try {
            // Connect first
            Log.d("SupabaseRepository", "Connecting to realtime...")
            supabaseConfig.realtime.connect()
            Log.d("SupabaseRepository", "Realtime connection established")

            // Create a simple channel for the devices table
            val channel: RealtimeChannel = supabaseConfig.realtime.channel("devices")
            Log.d("SupabaseRepository", "Channel created: devices")

            // Flow for changes on devices table
            Log.d("SupabaseRepository", "Creating postgresChangeFlow for devices table")
            val flow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                table = "devices"
            }
                .filter { action ->
                    Log.d("SupabaseRepository", "Received action: $action")
                    Log.d("SupabaseRepository", "Action type: ${action.javaClass.simpleName}")
                    
                    // First, let's see what we're getting
                    if (action is PostgresAction.Insert || action is PostgresAction.Update) {
                        val record = when (action) {
                            is PostgresAction.Insert -> action.record
                            is PostgresAction.Update -> action.record
                            else -> emptyMap()
                        }
                        
                        Log.d("SupabaseRepository", "Record keys: ${record.keys}")
                        Log.d("SupabaseRepository", "Full record: $record")
                        
                        // Check for device_id in different possible formats
                        val changedDeviceId = record["device_id"]?.toString() 
                            ?: record["deviceId"]?.toString()
                            ?: record["deviceid"]?.toString()
                        
                        Log.d("SupabaseRepository", "Change for device: $changedDeviceId, looking for: $deviceId")
                        
                        // For now, let ALL changes through to see what we're getting
                        Log.d("SupabaseRepository", "Allowing action through for debugging")
                        true
                    } else {
                        Log.d("SupabaseRepository", "Action is not Insert or Update, filtering out")
                        false
                    }
                }
                .map { action ->
                    Log.d("SupabaseRepository", "MAP: Processing action: $action")
                    
                    val record = when (action) {
                        is PostgresAction.Insert -> action.record
                        is PostgresAction.Update -> action.record
                        else -> emptyMap()
                    }
                    
                    Log.d("SupabaseRepository", "MAP: Record received: $record")
                    Log.d("SupabaseRepository", "MAP: Record type: ${record.javaClass.simpleName}")

                    if (record.isEmpty()) {
                        Log.w("SupabaseRepository", "MAP: Empty record received from Supabase")
                        throw Exception("Empty record received from Supabase")
                    }

                    try {
                        // Convert record map -> JSON string
                        val gson = Gson()


                        // Deserialize into Devices class
                        val devices: Devices = gson.fromJson("$record", Devices::class.java)
                        Log.d("SupabaseRepository", "Created Devices object: $devices")
                        devices
                    } catch (e: Exception) {
                        Log.e("SupabaseRepository", "MAP: Error parsing record to Devices: ${e.message}", e)
                        Log.e("SupabaseRepository", "MAP: Record that failed: $record")
                        throw e
                    }
                }

            // Must subscribe AFTER setting flow
            Log.d("SupabaseRepository", "Subscribing to channel...")
            channel.subscribe(blockUntilSubscribed = true)
            Log.d("SupabaseRepository", "Device Channel subscribed successfully")

            return flow

        } catch (e: Exception) {
            Log.e("SupabaseRepository", "Error in subscribeToCheckDevicesForPlaylistUpdate: ${e.message}", e)
            throw e
        }
    }

    
    // Test method to verify realtime connection
    suspend fun testRealtimeConnection(): Boolean {
        return try {
            Log.d("SupabaseRepository", "Testing realtime connection...")
            supabaseConfig.realtime.connect()
            Log.d("SupabaseRepository", "Realtime connection test successful")
            true
        } catch (e: Exception) {
            Log.e("SupabaseRepository", "Realtime connection test failed: ${e.message}", e)
            false
        }
    }
    
    // Test method to create a simple flow without filtering
    suspend fun testSimpleFlow(deviceId: String): Flow<PostgresAction> {
        Log.d("SupabaseRepository", "Testing simple flow for device: $deviceId")
        
        try {
            supabaseConfig.realtime.connect()
            Log.d("SupabaseRepository", "Realtime connection established for test")
            
            val channel: RealtimeChannel = supabaseConfig.realtime.channel("devices")
            Log.d("SupabaseRepository", "Test channel created: devices")
            
            val flow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                table = "devices"
            }
            
            Log.d("SupabaseRepository", "Test flow created successfully")
            channel.subscribe(blockUntilSubscribed = true)
            Log.d("SupabaseRepository", "Test channel subscribed successfully")
            
            return flow
        } catch (e: Exception) {
            Log.e("SupabaseRepository", "Test flow creation failed: ${e.message}", e)
            throw e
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


    suspend fun getSubscribePlaylistChangeData(playlist_id: String): Flow<PlaylistData>{
        Log.d("SupabaseRepository", "Starting subscription to device changes for deviceId: $playlist_id")

        try {
            // Connect first
            supabaseConfig.realtime.connect()
            Log.d("SupabaseRepository", "Realtime connection established")

            val channel: RealtimeChannel = supabaseConfig.realtime.channel("realtime:public:playlist")
            Log.d("SupabaseRepository", "Channel created: realtime:public:playlist")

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
                    }



                    val gson = Gson()

                    val playlistData: PlaylistData = gson.fromJson("$record", PlaylistData::class.java)

                    Log.d("SupabaseRepository", "Created Otp object: ${playlistData}")
                    playlistData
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