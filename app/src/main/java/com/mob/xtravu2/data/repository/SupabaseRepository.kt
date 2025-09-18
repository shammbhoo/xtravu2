package com.mob.xtravu2.data.repository

import android.util.Log
import com.google.gson.Gson
import com.mob.xtravu2.data.SupabaseConfig
import com.mob.xtravu2.data.model.DeviceTelemetry
import com.mob.xtravu2.data.model.Devices
import com.mob.xtravu2.data.model.GenerateDeviceOtp
import com.mob.xtravu2.data.model.Otp
import com.mob.xtravu2.data.model.PlaylistData
import com.mob.xtravu2.data.model.ScheduleJsonConfig
import com.mob.xtravu2.data.model.UpdateInfo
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
            kotlinx.coroutines.delay(500)
            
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

            // Remove previous channel if exists
            deviceChannel?.let {
                it.unsubscribe()
                supabaseConfig.realtime.removeChannel(it)
            }

            val channel: RealtimeChannel = supabaseConfig.realtime.channel("realtime:public:otp")
            deviceChannel = channel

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


// subscribe to listen the apk version changes

    suspend fun subscribeToApkVersionChanges(): Flow<UpdateInfo> {
        val deviceId="1"
        Log.d("SupabaseRepository", "Starting subscription to ApkVersion changes for deviceId: $deviceId")

        try {
            // Connect first
            supabaseConfig.realtime.connect()
            Log.d("SupabaseRepository", "Realtime connection for ApkVersion established")

            // Remove previous channel if exists
            deviceChannelForApkVersion?.let {
                it.unsubscribe()
                supabaseConfig.realtime.removeChannel(it)
            }

            val channel: RealtimeChannel = supabaseConfig.realtime.channel("realtime:public:apk_version")
            deviceChannelForApkVersion = channel

            Log.d("SupabaseRepository", "Channel created: realtime:public:apk_version")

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

                    val deviceEmail=record["device_email"]
                    println("deviceEmaildeviceEmail::$deviceEmail")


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

    suspend fun stopAPKVersionSubscription() {
        deviceChannelForApkVersion?.let {
            it.unsubscribe()
            supabaseConfig.realtime.removeChannel(it)
            deviceChannelForApkVersion = null
        }
    }
    fun subscribeToCheckDevicesForPlaylistUpdate(deviceId: String): Flow<Devices> {
        return flow {
            while (true) {
                try {
                    Log.d("SupabaseRepository", "Starting playlist subscription for device: $deviceId")
                    
                    // Ensure realtime connection with retry logic
                    try {
                        supabaseConfig.realtime.connect()
                        Log.d("SupabaseRepository", "Realtime connection established for playlist")
                    } catch (e: Exception) {
                        Log.e("SupabaseRepository", "Failed to connect to realtime: ${e.message}", e)
                        delay(2000) // Wait before retry
                        continue
                    }

                    // Remove previous channel if exists
                    deviceChannel?.let {
                        try {
                            it.unsubscribe()
                            supabaseConfig.realtime.removeChannel(it)
                        } catch (e: Exception) {
                            Log.w("SupabaseRepository", "Error removing previous channel: ${e.message}")
                        }
                    }

                    val channel = supabaseConfig.realtime.channel("realtime:public:devices")
                    deviceChannel = channel


                    val flow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                        table = "devices"
                        filter = "device_id=eq.$deviceId"
                    }
                        .filter { action ->
                            Log.d("SupabaseRepository", "🔔 Received action: ${action.javaClass.simpleName} for device: $deviceId")
                            val isRelevant = action is PostgresAction.Insert || action is PostgresAction.Update
                            Log.d("SupabaseRepository", "🔔 Action is relevant: $isRelevant")
                            isRelevant
                        }
                        .mapNotNull { action ->
                            val record = when (action) {
                                is PostgresAction.Insert -> action.record
                                is PostgresAction.Update -> action.record
                                else -> emptyMap()
                            }

                            if (record.isEmpty()) {
                                Log.w("SupabaseRepository", "Empty record received")
                                return@mapNotNull null
                            }

                            try {
                                Log.d("SupabaseRepository", "Record data: $record")
                                val jsonString="$record"
                                val gson = Gson()
                                val devices = gson.fromJson(jsonString, Devices::class.java)

                                println("Device ID: ${devices.device_id}")
                                println("Display Name: ${devices.display_name}")
                                println("Resolution: ${devices.screen_resolution?.width}x${devices.screen_resolution?.height}")
                                println("Schedule Name: ${devices.schedule_state?.getOrNull(0)?.schedule_name}")

                                Log.d("SupabaseRepository", "Successfully parsed device data: $devices")
                                devices
                            } catch (e: Exception) {
                                Log.e("SupabaseRepository", "Failed to parse device data: ${e.message}", e)
                                Log.e("SupabaseRepository", "Record data: $record")
                                null
                            }
                        }

                    // Subscribe to channel
                    channel.subscribe(blockUntilSubscribed = true)
                    Log.d("SupabaseRepository", "✅ Channel subscribed successfully for device: $deviceId")
                    Log.d("SupabaseRepository", "🔔 Listening for real-time updates on devices table...")

                    // Emit values until something fails
                    emitAll(flow)

                } catch (e: Exception) {
                    Log.e("SupabaseRepository", "Realtime subscription failed: ${e.message}", e)
                    delay(5000) // wait 5s before retry
                    Log.d("SupabaseRepository", "Retrying subscription...")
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
        deviceChannelForSchedule?.let {
            it.unsubscribe()
            supabaseConfig.realtime.removeChannel(it)
            deviceChannelForSchedule = null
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
    fun subscribeToCheckScheduleJsonUpdate(deviceId: String): Flow<ScheduleJsonConfig> {
        println("schedule DeviceId::$deviceId")
        return flow {
            while (true) {
                try {
                    Log.d("SupabaseRepository", "Starting schedule subscription for device: $deviceId")
                    
                    // Ensure realtime connection with retry logic
                    try {
                        supabaseConfig.realtime.connect()
                        Log.d("SupabaseRepository", "Realtime connection established for schedule")
                    } catch (e: Exception) {
                        Log.e("SupabaseRepository", "Failed to connect to realtime: ${e.message}", e)
                        delay(2000) // Wait before retry
                        continue
                    }

                    // Remove previous channel if exists
                    deviceChannelForSchedule?.let {
                        try {
                            it.unsubscribe()
                            supabaseConfig.realtime.removeChannel(it)
                        } catch (e: Exception) {
                            Log.w("SupabaseRepository", "Error removing previous schedule channel: ${e.message}")
                        }
                    }

                    val channel = supabaseConfig.realtime.channel("realtime:public:schedule_json")
                    deviceChannelForSchedule = channel

                    println("schedule channel name::realtime:public:schedule_json")

                     val flow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "schedule_json"
                    filter = "device_id=eq.$deviceId"
                }
                        .filter { action ->
                            println("schedule action:$action")
                            action is PostgresAction.Insert || action is PostgresAction.Update
                        }
                        .map { action ->
                            println("map schedule action:$action")
                            
                            // For UPDATE actions, we need to fetch the full data since realtime only sends changed columns
                            if (action is PostgresAction.Update)
                            {
                                println("Update detected, fetching full data for device: $deviceId")
                                try {
                                    // Fetch the complete row data including schedule_json
                                    val fullData = getScheduleJsonTable(deviceId)
                                    if (fullData.isSuccess && fullData.getOrNull() != null) {
                                        println("Successfully fetched full schedule data: ${fullData.getOrNull()}")
                                        fullData.getOrNull()!!
                                    } else {
                                        Log.e("SupabaseRepository", "Failed to fetch schedule data: ${fullData.exceptionOrNull()}")
                                        throw Exception("Failed to fetch updated schedule data: ${fullData.exceptionOrNull()?.message}")
                                    }
                                } catch (e: Exception) {
                                    Log.e("SupabaseRepository", "Error fetching full schedule data: ${e.message}", e)
                                    throw e
                                }
                            }
                            else if (action is PostgresAction.Insert)
                            {
                                println("Insert detected, fetching full data for device: $deviceId")
                                try {
                                    // Fetch the complete row data including schedule_json
                                    val fullData = getScheduleJsonTable(deviceId)
                                    if (fullData.isSuccess && fullData.getOrNull() != null) {
                                        println("Insert Successfully fetched full schedule data: ${fullData.getOrNull()}")
                                        fullData.getOrNull()!!
                                    } else {
                                        Log.e("SupabaseRepository", "InsertFailed to fetch schedule data: ${fullData.exceptionOrNull()}")
                                        throw Exception("Failed to fetch Insert schedule data: ${fullData.exceptionOrNull()?.message}")
                                    }
                                } catch (e: Exception) {
                                    Log.e("SupabaseRepository", "Insert Error fetching full schedule data: ${e.message}", e)
                                    throw e
                                }
                            }
                            else {
                                throw Exception("Unsupported action type: ${action.javaClass.simpleName}")
                            }
                        }

                    // Subscribe to channel
                    channel.subscribe(blockUntilSubscribed = true)
                    Log.d("SupabaseRepository", "Schedule Channel subscribed successfully")

                    // Emit values until something fails
                    emitAll(flow)

                } catch (e: Exception) {
                    e.printStackTrace()
                    Log.e("SupabaseRepository", "Realtime Schedule subscription failed: ${e.message}", e)
                    delay(5000) // wait 5s before retry
                    Log.d("SupabaseRepository", "Schedule Retrying subscription...")
                }
            }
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
    suspend fun getSubscribePlaylistChangedData(playlist_id: String): Flow<PlaylistChange> {
        Log.d("SupabaseRepository", "Starting subscription to playlist changes for playlistId: $playlist_id")

        try {
            // Connect first
            supabaseConfig.realtime.connect()
            Log.d("SupabaseRepository", "Realtime connection established")

            val channel: RealtimeChannel = supabaseConfig.realtime.channel("playlist")
            Log.d("SupabaseRepository", "Channel created: playlist")

            val gson = Gson()

            val flow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                table = "playlist"
                filter = "playlist_id=eq.$playlist_id"
            }
                .filter { action ->
                    action is PostgresAction.Insert ||
                            action is PostgresAction.Update ||
                            action is PostgresAction.Delete
                }
                .map { action ->
                    when (action) {
                        is PostgresAction.Insert -> {
                            Log.d("SupabaseRepository", "Insert action: ${action.record}")
                            val data = gson.fromJson(gson.toJson(action.record), PlaylistData::class.java)
                            PlaylistChange.Insert(data)
                        }
                        is PostgresAction.Update -> {
                            Log.d("SupabaseRepository", "Update action: ${action.record}")
                            val data = gson.fromJson(gson.toJson(action.record), PlaylistData::class.java)
                            PlaylistChange.Update(data)
                        }
                        is PostgresAction.Delete -> {
                            Log.d("SupabaseRepository", "Delete action: ${action.oldRecord}")
                            val data = gson.fromJson(gson.toJson(action.oldRecord), PlaylistData::class.java)
                            PlaylistChange.Delete(data)
                        }
                        else -> throw Exception("Unhandled action type: ${action.javaClass.simpleName}")
                    }
                }

            // Subscribe after creating flow
            channel.subscribe(blockUntilSubscribed = true)
            Log.d("SupabaseRepository", "Channel subscribed successfully")

            return flow

        } catch (e: Exception) {
            Log.e("SupabaseRepository", "Error in subscribeToPlaylistChanges: ${e.message}", e)
            throw e
        }
    }

    sealed class ScheduleChange {
        data class Insert(val data: ScheduleJsonConfig) : ScheduleChange()
        data class Update(val data: ScheduleJsonConfig) : ScheduleChange()
        data class Delete(val oldData: ScheduleJsonConfig) : ScheduleChange()
    }
    fun subscribeToCheckScheduleJsonUpdated(deviceId: String): Flow<ScheduleChange> {
        println("schedule DeviceId::$deviceId")
        return flow {
            while (true) {
                try {
                    // Ensure realtime connection
                    supabaseConfig.realtime.connect()

                    // Remove previous channel if exists
                    deviceChannelForSchedule?.let {
                        it.unsubscribe()
                        supabaseConfig.realtime.removeChannel(it)
                    }

                    val channel = supabaseConfig.realtime.channel("realtime:public:schedule_json")
                    deviceChannelForSchedule = channel

                    println("schedule channel name::realtime:public:schedule_json")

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
                    e.printStackTrace()
                    Log.e("SupabaseRepository", "Realtime Schedule subscription failed: ${e.message}", e)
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
     * Check if realtime connection is healthy
     */
    fun isRealtimeHealthy(): Boolean {
        return try {
            // Simple check - try to access realtime config
            supabaseConfig.realtime != null
        } catch (e: Exception) {
            Log.w("SupabaseRepository", "Error checking realtime health: ${e.message}")
            false
        }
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