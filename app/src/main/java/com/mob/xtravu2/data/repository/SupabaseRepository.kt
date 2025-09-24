package com.mob.xtravu2.data.repository

import android.util.Log
import com.google.gson.Gson
import com.mob.xtravu2.data.SupabaseConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import com.mob.xtravu2.data.model.DeviceTelemetry
import com.mob.xtravu2.data.model.Devices
import com.mob.xtravu2.data.model.GenerateDeviceOtp
import com.mob.xtravu2.data.model.Otp
import com.mob.xtravu2.data.model.PlaylistData
import com.mob.xtravu2.data.model.ScheduleJsonConfig
import com.mob.xtravu2.data.model.ScreenCaptureInfo
import com.mob.xtravu2.data.model.UpdateInfo
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.gotrue.providers.builtin.Email
import io.github.jan.supabase.gotrue.user.UserInfo
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import okhttp3.internal.notify
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton


@Singleton
class SupabaseRepository @Inject constructor(
    private val supabaseConfig: SupabaseConfig
)
{
    private var deviceChannel: RealtimeChannel? = null

    private var deviceChannelForApkVersion: RealtimeChannel? = null

    private var deviceChannelForSchedule: RealtimeChannel? = null

    private var deviceScreenCaputreChannel: RealtimeChannel? = null


    private val activeChannels = mutableMapOf<String, RealtimeChannel>()


    private var isConnected = false








    suspend fun ensureValidSession(): Boolean {
        val session = supabaseConfig.auth.currentSessionOrNull() ?: return false

        val now: Instant = Clock.System.now()
        val expiresAt: Instant? = session.expiresAt

        if (expiresAt != null && expiresAt < now) {
            return try {
                // refresh with the current refreshToken
                supabaseConfig.auth.refreshSession(session.refreshToken)
                true
            } catch (e: Exception) {
                false
            }
        }
        return true
    }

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
                .insert(deviceTelemetry)

            Log.d("SupabaseRepository", "Telemetry data upsert successful")

            // For upsert operations, we don't always get a response back
            // So we'll return the original data as confirmation
            Result.success(deviceTelemetry)

        } catch (e: Exception) {
            e.printStackTrace()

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

    suspend fun getAuthenticatedUser(): UserInfo? {
        return supabaseConfig.auth.currentUserOrNull()
    }

    suspend fun signIn(userEmail: String?, userPwd: String?): Result<String?> {
        return try {
            println("🔐 Starting Supabase authentication...")
            println("📧 Email: '$userEmail'")
            println("🔑 Password length: ${userPwd?.length ?: 0}")
            
            // Validate inputs
            if (userEmail.isNullOrBlank() || userPwd.isNullOrBlank()) {
                println("❌ Invalid credentials provided")
                return Result.failure(Exception("Email and password cannot be empty"))
            }
            
            // Ensure Supabase client is ready
            println("🔄 Attempting sign in with Supabase...")

            val result = supabaseConfig.auth.signInWith(Email) {
                email = userEmail
                password = userPwd
            }
            println("✅ Supabase sign in completed")
            
            // Wait a moment for the session to be established
            delay(500)
            
            // Try to get access token from Auth
            val token = supabaseConfig.auth.currentAccessTokenOrNull()
            println("🎫 Access token retrieved: ${if (token != null) "Success (${token.length} chars)" else "Null"}")

            if (token.isNullOrEmpty()) {
                // Try to get user info as alternative check
                val user = supabaseConfig.auth.currentUserOrNull()
                println("👤 Current user: ${user?.email ?: "None"}")
                
                if (user != null) {
                    // User is authenticated but no token - this might be a session issue
                    println("⚠️ User authenticated but no access token - trying to refresh session")
                    // Try to refresh the session
                    try {
                        supabaseConfig.auth.refreshCurrentSession()
                        val refreshedToken = supabaseConfig.auth.currentAccessTokenOrNull()
                        if (!refreshedToken.isNullOrEmpty()) {
                            println("✅ Session refreshed successfully")
                            return Result.success(refreshedToken)
                        }
                    } catch (refreshError: Exception) {
                        println("❌ Session refresh failed: ${refreshError.message}")
                    }
                }
                
                Result.failure(Exception("Logged in, but no access token—check email confirmation or RLS settings."))
            } else {
                println("🎉 Authentication successful!")
                Result.success(token)
            }
        } catch (e: Exception) {
            println("💥 Supabase authentication error: ${e.message}")
            e.printStackTrace()
            Result.failure(e)
        }
    }



    //update downloading status for playlist
    suspend fun updatePlaylistDownloadingStatus(
        status: String,
        deviceId: String
    ): Result<Unit> {
        println("Superbase repository updatePlaylistDownloadingStatus deviceId: $deviceId")
        return try {
            supabaseConfig.database
                .from("devices")
                .update(
                    mapOf("playlist_download_status" to status) // column update
                ) {
                    filter {
                        eq("device_id", deviceId) // WHERE device_id = deviceId
                    }
                }

            Result.success(Unit)
        } catch (e: Exception) {
            e.printStackTrace()
            Result.failure(e)
        }
    }
    //update downloading status for playlist
    suspend fun updateScheduleDownloadingStatus(
        status: String,
        deviceId: String
    ): Result<Unit> {
        return try {
            supabaseConfig.database
                .from("schedule_json")
                .update(
                    mapOf("schedule_download_status" to status) // column update
                ) {
                    filter {
                        eq("device_id", deviceId) // WHERE device_id = deviceId
                    }
                }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }


    suspend fun getDeviceById(deviceId: String): Result<Devices?> {
        return try {
            val response = supabaseConfig.database
                .from("devices")
                .select() {
                    filter{
                        eq("device_id", deviceId)
                    }
                }
            val devices = response.decodeList<Devices>()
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

    suspend fun getOtpData(deviceId: String): Result<Otp?> {
        return try {
            val response = supabaseConfig.database
                .from("otp")
                .select(){
                    filter {
                        eq("device_id", deviceId)
                    }
                }
            val devices = response.decodeList<Otp>()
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
              /*  val response = supabaseConfig.database
                    .rpc("generate_device_otp")*/

                Log.d("SupabaseRepository", "OTP generated successfully")
                return response.data

            } catch (e: Exception) {
                lastException = e
                Log.e("SupabaseRepository", "Attempt ${attempt + 1} failed: ${e.message}", e)

                if (attempt < 2) { // Don't sleep on the last attempt
                    val delayMs = (1000L * (1 shl attempt)) // Exponential backoff: 1s, 2s, 4s
                    Log.d("SupabaseRepository", "Retrying in ${delayMs}ms...")
                    delay(delayMs)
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
        return uploadFileWithRetry(bucket, path, data, maxRetries = 3)
    }
    
    private suspend fun uploadFileWithRetry(
        bucket: String, 
        path: String, 
        data: ByteArray, 
        maxRetries: Int = 3
    ): Result<String> {
        var lastException: Exception? = null
        
        repeat(maxRetries) { attempt ->
            try {
                Log.d("SupabaseRepository", "Uploading file attempt ${attempt + 1}/$maxRetries: $path (${data.size} bytes)")
                
                supabaseConfig.storage
                    .from(bucket)
                    .upload(path, data)
                
                Log.d("SupabaseRepository", "File uploaded successfully: $path")
                return Result.success(path)
                
            } catch (e: Exception) {
                lastException = e
                Log.w("SupabaseRepository", "Upload attempt ${attempt + 1} failed: ${e.message}")
                
                // Check if this is a retryable error
                if (isRetryableError(e) && attempt < maxRetries - 1) {
                    val delayMs = (1000 * (attempt + 1)).toLong() // Exponential backoff: 1s, 2s, 3s
                    Log.d("SupabaseRepository", "Retryable error detected, waiting ${delayMs}ms before retry...")
                    delay(delayMs)
                } else if (!isRetryableError(e)) {
                    // If it's not a retryable error, fail immediately
                    Log.e("SupabaseRepository", "Non-retryable error detected: ${e.message}")
                    return Result.failure(e)
                }
            }
        }
        
        Log.e("SupabaseRepository", "All upload attempts failed for: $path")
        return Result.failure(lastException ?: Exception("Upload failed after $maxRetries attempts"))
    }
    
    /**
     * Determines if an error is retryable
     */
    private fun isRetryableError(exception: Exception): Boolean {
        return when (exception) {
            is SocketTimeoutException -> true
            is UnknownHostException -> true
            is ConnectException -> true
            is IOException -> true
            is HttpRequestException -> {
                // Check if it's a server error (5xx) or specific client errors that might be temporary
                val message = exception.message ?: ""
                message.contains("timeout", ignoreCase = true) || 
                message.contains("connection", ignoreCase = true) ||
                message.contains("5", ignoreCase = true) // 5xx server errors
            }
            else -> false
        }
    }

    suspend fun subscribeToDeviceChanges(deviceId: String): Flow<Otp> {
        Log.d("SupabaseRepository", "Starting subscription to device changes for deviceId: $deviceId")

        try {
            // Connect first
            // Use improved connection management
            supabaseConfig.ensureRealtimeConnection()
            Log.d("SupabaseRepository", "Realtime connection established")

            // Remove previous channel if exists
            deviceChannel?.let {
                it.unsubscribe()
                supabaseConfig.realtime.removeChannel(it)
            }
            val  channelId="realtime:public:otp_$deviceId"
            val channel: RealtimeChannel = supabaseConfig.realtime.channel(channelId)
            deviceChannel = channel

            Log.d("SupabaseRepository", "Channel created: $channelId")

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

                    Log.d("SupabaseRepository", "subscribeToDeviceChanges Raw record data: $record")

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


                    Log.d("SupabaseRepository", "subscribeToDeviceChanges Created Otp object: $otpData")
                    otpData
                }

            // Must subscribe AFTER setting flow
            channel.subscribe(blockUntilSubscribed = true)
            Log.d("SupabaseRepository", "subscribeToDeviceChanges Channel subscribed successfully")

            return flow

        } catch (e: Exception) {
            Log.e("SupabaseRepository", "Error in subscribeToDeviceChanges: ${e.message}", e)
            throw e
        }
    }


    suspend fun subscribeToApkVersionChanges(): Flow<UpdateInfo> {
        val deviceId="1"
        Log.d("SupabaseRepository", "Starting subscription to ApkVersion changes for deviceId: $deviceId")

        try {
            // Connect first
            // Use improved connection management
            supabaseConfig.ensureRealtimeConnection()
            Log.d("SupabaseRepository", "Realtime connection for ApkVersion established")

            // Remove previous channel if exists
            deviceChannelForApkVersion?.let {
                it.unsubscribe()
                supabaseConfig.realtime.removeChannel(it)
            }
            val channelId="realtime:public:apk_version_$deviceId"
            val channel: RealtimeChannel = supabaseConfig.realtime.channel(channelId)
            deviceChannelForApkVersion = channel

            Log.d("SupabaseRepository", "Channel created: $channelId")

            // Create flow for changes
            val flow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                table = "apk_version"
                filter = "id=eq.$deviceId"
            }
                .filter { action ->
                    Log.d("SupabaseRepository", "ApkVersion Received action: $action")
                    action is PostgresAction.Insert || action is PostgresAction.Update
                }
                .map { action ->
                    Log.d("SupabaseRepository", "ApkVersion Processing action: $action")
                    val record = when (action) {
                        is PostgresAction.Insert -> {
                            Log.d("SupabaseRepository", "ApkVersion Insert action record: ${action.record}")
                            action.record
                        }
                        is PostgresAction.Update -> {
                            Log.d("SupabaseRepository", "ApkVersion Update action record: ${action.record}")
                            action.record
                        }
                        else -> {
                            Log.d("SupabaseRepository", "ApkVersion Unknown action type: ${action.javaClass.simpleName}")
                            emptyMap()
                        }
                    }

                    Log.d("SupabaseRepository", "ApkVersion Raw record data: $record")

                    // Check if record is empty
                    if (record.isEmpty()) {
                        Log.w("SupabaseRepository", "ApkVersion Empty record received from Supabase")
                    }

                    val gson = Gson()
                    // val json = gson.toJson(record)
                    val udateInfoData: UpdateInfo = gson.fromJson("$record", UpdateInfo::class.java)
                    println("by  Apk version version name::"+udateInfoData.version_name)
                    println("udateInfoData::$udateInfoData")

                    Log.d("SupabaseRepository", "Created Otp object: $udateInfoData")
                    udateInfoData
                }

            // Must subscribe AFTER setting flow
            channel.subscribe(blockUntilSubscribed = true)
            Log.d("SupabaseRepository", "Apk version Channel subscribed successfully")

            return flow

        } catch (e: Exception) {
            Log.e("SupabaseRepository", "Error in subscribeToDeviceChanges: ${e.message}", e)
            throw e
        }
    }


    suspend fun subscribeToScreenShotCaptured(deviceId: String): Flow<ScreenCaptureInfo> {
        Log.d("SupabaseRepository", "Starting subscription to ScreenShot changes for deviceId: $deviceId")

        try {
            // Connect first
            // Use improved connection management
            supabaseConfig.ensureRealtimeConnection()
            Log.d("SupabaseRepository", "Realtime connection for ScreenShot established")

            // Remove previous channel if exists
            deviceScreenCaputreChannel?.let {
                it.unsubscribe()
                supabaseConfig.realtime.removeChannel(it)
            }
            val channelId="realtime:public:device_screenshot_$deviceId"

            val channel: RealtimeChannel = supabaseConfig.realtime.channel(channelId)
            deviceScreenCaputreChannel = channel

            Log.d("SupabaseRepository", "Channel created: $channelId")

            // Create flow for changes
            val flow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                table = "device_screenshot"
                filter = "device_id=eq.$deviceId"
            }
                .filter { action ->
                    Log.d("SupabaseRepository", "ScreenCaputre Received action: $action")
                    action  is PostgresAction.Update
                }
                .map { action ->
                    Log.d("SupabaseRepository", "ScreenCaputre Processing action: $action")
                    val record = when (action) {
                        is PostgresAction.Update -> {
                            Log.d("SupabaseRepository", "ScreenCaputre Update action record: ${action.record}")
                            action.record
                        }
                        else -> {
                            Log.d("SupabaseRepository", "ScreenCaputre Unknown action type: ${action.javaClass.simpleName}")
                            emptyMap()
                        }
                    }

                    Log.d("SupabaseRepository", "Screen Caputre Raw record data: $record")

                    // Check if record is empty
                    if (record.isEmpty()) {
                        Log.w("SupabaseRepository", "Screen Caputre Empty record received from Supabase")
                    }

                    val gson = Gson()
                    // val json = gson.toJson(record)
                    val udateInfoData: ScreenCaptureInfo = gson.fromJson("$record", ScreenCaptureInfo::class.java)
                    println("by  ScreenCaputre action name::"+udateInfoData.action)
                    println("ScreenCaputre::$udateInfoData")

                    Log.d("SupabaseRepository", "ScreenCaputre object: $udateInfoData")
                    udateInfoData
                }

            // Must subscribe AFTER setting flow
            channel.subscribe(blockUntilSubscribed = true)
            Log.d("SupabaseRepository", "ScreenCaputre Channel subscribed successfully")

            return flow

        } catch (e: Exception) {
            Log.e("SupabaseRepository", "Error in ScreenCaputre: ${e.message}", e)
            throw e
        }
    }
    suspend fun stopScreenCapturedSubscription() {
        deviceScreenCaputreChannel?.let {
            it.unsubscribe()
            supabaseConfig.realtime.removeChannel(it)
            deviceScreenCaputreChannel = null
        }
    }
    suspend fun stopAPKVersionSubscription() {
        deviceChannelForApkVersion?.let {
            it.unsubscribe()
            supabaseConfig.realtime.removeChannel(it)
            deviceChannelForApkVersion = null
        }
    }
    suspend fun subscribeToCheckDevicesForPlaylistUpdate(deviceId: String): Flow<Devices> {
        val json = Json { ignoreUnknownKeys = true }

        return flow {
            while (true) {
                try {
                    Log.d("SupabaseRepository", "Starting device subscription for: $deviceId")
                    
                    // Check network connectivity first
                    if (!supabaseConfig.isNetworkAvailable()) {
                        Log.w("SupabaseRepository", "No network connectivity, waiting...")
                        if (!supabaseConfig.waitForNetwork()) {
                            Log.e("SupabaseRepository", "Network connectivity timeout")
                            delay(10000)
                            continue
                        }
                    }
                    
                    // Use improved connection management
                    supabaseConfig.ensureRealtimeConnection()

                    // Clean old channel
                    deviceChannel?.let {
                        try {
                            it.unsubscribe()
                            supabaseConfig.realtime.removeChannel(it)
                        } catch (e: Exception) {
                            Log.w("SupabaseRepository", "Error cleaning old channel: ${e.message}")
                        }
                    }
                    val channelId="realtime:public:devices_$deviceId"
                    val channel = supabaseConfig.realtime.channel(channelId)
                    deviceChannel = channel

                    // First, let's test if the device exists with a direct query
                    Log.d("SupabaseRepository", "Testing direct device query for deviceId: $deviceId")
                    try {
                        val directQueryResult = getDeviceById(deviceId)
                        directQueryResult.fold(
                            onSuccess = { device ->
                                if (device != null) {
                                    Log.d("SupabaseRepository", "Direct query SUCCESS - Device found: $device")
                                } else {
                                    Log.w("SupabaseRepository", "Direct query SUCCESS but device is NULL - No device found with ID: $deviceId")
                                }
                            },
                            onFailure = { error ->
                                Log.e("SupabaseRepository", "Direct query FAILED for deviceId $deviceId: ${error.message}", error)
                            }
                        )
                    }
                    catch (e: Exception) {
                        e.printStackTrace()
                        Log.e("SupabaseRepository", "Exception during direct device query: ${e.message}", e)
                    }

                    val changeFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                        table = "devices"
                        filter = "device_id=eq.$deviceId"
                    }
                        .filter { action ->
                            Log.d("SupabaseRepository", "Realtime action received: ${action.javaClass.simpleName}")
                            action is PostgresAction.Insert || action is PostgresAction.Update
                        }
                        .mapNotNull { action ->
                            Log.d("SupabaseRepository", "Processing action: ${action.javaClass.simpleName}")
                            val record = when (action) {
                                is PostgresAction.Insert -> {
                                    Log.d("SupabaseRepository", "Insert action - record: ${action.record}")
                                    action.record
                                }
                                is PostgresAction.Update -> {
                                    Log.d("SupabaseRepository", "Update action - record: ${action.record}")
                                    action.record
                                }
                                else -> {
                                    Log.d("SupabaseRepository", "Other action type: ${action.javaClass.simpleName}")
                                    null
                                }
                            }

                            if (record.isNullOrEmpty()) {
                                Log.w("SupabaseRepository", "Empty record received from action: ${action.javaClass.simpleName}")
                                return@mapNotNull null
                            }

                            // ✅ Convert Map to JSON string properly
                            try {
                                Log.d("SupabaseRepository", "Before Parsing Record data: $record")
                                val gson = Gson()
                                val device = gson.fromJson(record.toString(), Devices::class.java)
                                Log.d("SupabaseRepository", "Successfully parsed device: $device")
                                device
                            } catch (e: Exception) {
                                e.printStackTrace()
                               // Log.e("SupabaseRepository", "Failed to parse device data from record: $record", e)

                                val gson = Gson()
                                val jsonString = gson.toJson(record.toString())

                                // use kotlinx serialization with ignoreUnknownKeys
                                val devices = Json {
                                    ignoreUnknownKeys = true
                                }.decodeFromString<Devices>(jsonString)

                                devices
                            }
                        }

                    channel.subscribe(blockUntilSubscribed = true)
                    Log.d("SupabaseRepository", "Device subscription established successfully")
                    emitAll(changeFlow)

                } catch (e: Exception) {
                    // Check if this is a cancellation exception (expected when restarting subscriptions)
                    if (e is kotlinx.coroutines.CancellationException) {
                        Log.d("SupabaseRepository", "Playlist subscription cancelled (expected during restart): ${e.message}")
                        return@flow // Don't treat cancellation as an error, exit the flow
                    }
                    
                    Log.e("SupabaseRepository", "Subscription error: ${e.message}", e)
                    
                    // Check if it's a connection issue
                    if (e is SocketTimeoutException || e is ConnectException || e is UnknownHostException) {
                        Log.w("SupabaseRepository", "Network issue detected, forcing reconnection...")
                        try {
                            supabaseConfig.forceReconnect()
                        } catch (reconnectError: Exception) {
                            Log.e("SupabaseRepository", "Reconnection failed: ${reconnectError.message}")
                        }
                    }
                    
                    delay(5000) // Wait 5 seconds before retry
                }
            }
        }
    }

    // Call when you no longer need updates
   suspend fun stopDeviceSubscription() {
        deviceChannel?.let {
            it.unsubscribe()
            supabaseConfig.realtime.removeChannel(it)
            deviceChannel = null
        }
    }

    suspend fun stopDeviceSubscriptionForSchedule() {
        try {
            deviceChannelForSchedule?.let {
                Log.d("SupabaseRepository", "Stopping schedule subscription...")
                it.unsubscribe()
                supabaseConfig.realtime.removeChannel(it)
                deviceChannelForSchedule = null
                Log.d("SupabaseRepository", "Schedule subscription stopped successfully")
            }
        } catch (e: Exception) {
            Log.e("SupabaseRepository", "Error stopping schedule subscription: ${e.message}", e)
        }
    }
    
    suspend fun testRealtimeConnection(): Boolean {
        return try {
            Log.d("SupabaseRepository", "Testing realtime connection...")
            
            // Test connection by creating a simple test channel
            val testChannel = supabaseConfig.realtime.channel("test_connection_${System.currentTimeMillis()}")
            testChannel.subscribe(blockUntilSubscribed = true)
            testChannel.unsubscribe()
            supabaseConfig.realtime.removeChannel(testChannel)
            
            Log.d("SupabaseRepository", "Realtime connection test successful")
            true
        } catch (e: Exception) {
            Log.w("SupabaseRepository", "Realtime connection test failed: ${e.message}")
            false
        }
    }
    suspend fun getApkUpdateVersionData(): Result<UpdateInfo?> {
        return try {
            val response = supabaseConfig.database
                .from("apk_version")
                .select() {
                    filter{
                        eq("id", "1")
                    }
                }
            val playlist = response.decodeList<UpdateInfo>()
            Result.success(playlist.firstOrNull())
        } catch (e: Exception) {
            Result.failure(e)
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

    suspend fun getScheduleJsonTable(deviceId: String): Result<ScheduleJsonConfig?> {
        return try {
            val response = supabaseConfig.database
                .from("schedule_json")
                .select() {
                    filter{
                        eq("device_id", deviceId)
                    }
                }
            // ✅ Print raw JSON
            println("Raw JSON response: ${response.data}")
            val scheduleJsonConfigData = response.decodeList<ScheduleJsonConfig>()
            Result.success(scheduleJsonConfigData.firstOrNull())
        } catch (e: Exception) {
            e.printStackTrace()
            Result.failure(e)
        }
    }



    sealed class ScheduleChange {
        data class Insert(val data: ScheduleJsonConfig) : ScheduleChange()
        data class Update(val data: ScheduleJsonConfig) : ScheduleChange()
        data class Delete(val oldData: ScheduleJsonConfig) : ScheduleChange()
    }
    suspend fun subscribeToCheckScheduleJsonUpdated(deviceId: String): Flow<ScheduleChange>{
        println("schedule DeviceId::$deviceId")
        return flow {
            while (true) {
                try {
                    // Check network connectivity first
                    if (!supabaseConfig.isNetworkAvailable()) {
                        Log.w("SupabaseRepository", "Schedule subscription - No network connectivity, waiting...")
                        if (!supabaseConfig.waitForNetwork()) {
                            Log.e("SupabaseRepository", "Schedule subscription - Network connectivity timeout")
                            delay(10000)
                            continue
                        }
                    }
                    
                    // Use improved connection management
                    supabaseConfig.ensureRealtimeConnection()

                    // Remove previous channel if exists
                    deviceChannelForSchedule?.let {
                        it.unsubscribe()
                        supabaseConfig.realtime.removeChannel(it)
                    }
                    val channelId="realtime:public:schedule_json_$deviceId"
                    val channel = supabaseConfig.realtime.channel(channelId)
                    deviceChannelForSchedule = channel

                    println("schedule channel name::$channelId")

                    val gson = Gson()

                    val flow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                        table = "schedule_json"
                        filter = "device_id=eq.$deviceId"
                    }
                        .filter { action ->
                            println("schedule action:$action")
                            action is PostgresAction.Insert ||
                                    action is PostgresAction.Update ||
                                    action is PostgresAction.Delete
                        }
                        .map { action ->
                            println("map schedule action:$action")

                            when (action) {
                                is PostgresAction.Update -> {
                                    println("Update detected, fetching full data for device: $deviceId")
                                    try {
                                        val fullData = getScheduleJsonTable(deviceId)
                                        println("Update detected, getScheduleJsonTable: $fullData")
                                        if (fullData.isSuccess && fullData.getOrNull() != null) {
                                            println("Successfully fetched full schedule data: ${fullData.getOrNull()}")
                                            ScheduleChange.Update(fullData.getOrNull()!!)
                                        } else {
                                              fullData.fold(onSuccess = {supabaseConfig->
                                                  println("Success fetching full schedule data: $supabaseConfig")
                                                  ScheduleChange.Update(supabaseConfig!!)
                                               },
                                                  onFailure = {e->
                                                      Log.e("SupabaseRepository", "Error fetching full schedule data: ${e.message}", e)
                                                      throw e
                                                  })

                                           // throw Exception("Failed to fetch updated schedule data: ${fullData.exceptionOrNull()?.message}")
                                        }
                                    } catch (e: Exception) {
                                        Log.e("SupabaseRepository", "Error fetching full schedule data: ${e.message}", e)
                                        throw e
                                    }
                                }

                                is PostgresAction.Insert -> {
                                    println("Insert detected, fetching full data for device: $deviceId")
                                    try {
                                        val fullData = getScheduleJsonTable(deviceId)
                                        if (fullData.isSuccess && fullData.getOrNull() != null) {
                                            println("Insert Successfully fetched full schedule data: ${fullData.getOrNull()}")
                                            ScheduleChange.Update(fullData.getOrNull()!!)
                                        } else {
                                            fullData.fold(onSuccess = {supabaseConfig->
                                                println("Insert Success fetching full schedule data: $supabaseConfig")
                                                ScheduleChange.Update(supabaseConfig!!)
                                            },
                                                onFailure = {e->
                                                    Log.e("SupabaseRepository", "Insert Error fetching full schedule data: ${e.message}", e)
                                                    throw e
                                                })

                                            // throw Exception("Failed to fetch updated schedule data: ${fullData.exceptionOrNull()?.message}")
                                        }
                                    } catch (e: Exception) {
                                        Log.e("SupabaseRepository", "Insert Error fetching full schedule data: ${e.message}", e)
                                        throw e
                                    }
                                }

                                is PostgresAction.Delete -> {
                                    val oldRecord = action.oldRecord
                                    Log.d("SupabaseRepository", "Delete detected, old record: $oldRecord")

                                    if (oldRecord.isEmpty()) {
                                        throw Exception("Empty oldRecord received for delete")
                                    }

                                    try {
                                        val normalized = normalizeSupabaseRecord(oldRecord)
                                        val jsonString = gson.toJson(normalized)
                                        Log.d("SupabaseRepository", "Normalized JSON string for delete: $jsonString")

                                        val scheduleData: ScheduleJsonConfig =
                                            gson.fromJson(jsonString, ScheduleJsonConfig::class.java)

                                        ScheduleChange.Delete(scheduleData)
                                    } catch (e: Exception) {
                                        Log.e("SupabaseRepository", "Error parsing delete record: ${e.message}", e)
                                        throw e
                                    }
                                }



                                else -> throw Exception("Unsupported action type: ${action.javaClass.simpleName}")
                            }
                        }

                    // Subscribe to channel
                    channel.subscribe(blockUntilSubscribed = true)
                    Log.d("SupabaseRepository", "Schedule Channel subscribed successfully")

                    emitAll(flow)

                } catch (e: Exception) {
                    // Check if this is a cancellation exception (expected when restarting subscriptions)
                    if (e is kotlinx.coroutines.CancellationException) {
                        Log.d("SupabaseRepository", "Schedule subscription cancelled (expected during restart): ${e.message}")
                        return@flow // Don't treat cancellation as an error, exit the flow
                    }
                    
                    e.printStackTrace()
                    Log.e("SupabaseRepository", "Realtime Schedule subscription failed: ${e.message}", e)
                    
                    // Log specific error details for debugging
                    when (e) {
                        is java.net.SocketTimeoutException -> Log.e("SupabaseRepository", "Schedule subscription - Network timeout error")
                        is java.net.UnknownHostException -> Log.e("SupabaseRepository", "Schedule subscription - Network connection error")
                        is java.net.ConnectException -> Log.e("SupabaseRepository", "Schedule subscription - Connection refused error")
                        is io.github.jan.supabase.exceptions.RestException -> Log.e("SupabaseRepository", "Schedule subscription - Supabase REST API error: ${e.message}")
                        else -> Log.e("SupabaseRepository", "Schedule subscription - Unknown error type: ${e.javaClass.simpleName}")
                    }
                    
                    delay(5000) // wait 5s before retry
                    Log.d("SupabaseRepository", "Schedule Retrying subscription...")
                }
            }
        }
    }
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
    sealed class PlaylistChange {
        data class Insert(val data: PlaylistData) : PlaylistChange()
        data class Update(val data: PlaylistData) : PlaylistChange()
        data class Delete(val oldData: PlaylistData) : PlaylistChange()
    }
    

    /**
     * Force reconnect to realtime
     */
    suspend fun forceReconnect() {
        try {
            Log.d("SupabaseRepository", "🔄 Force reconnecting to realtime...")
            supabaseConfig.realtime.disconnect()
            delay(1000)
            supabaseConfig.realtime.connect()
            Log.d("SupabaseRepository", "✅ Realtime reconnected successfully")
        } catch (e: Exception) {
            Log.e("SupabaseRepository", "❌ Failed to reconnect to realtime: ${e.message}", e)
        }
    }
}