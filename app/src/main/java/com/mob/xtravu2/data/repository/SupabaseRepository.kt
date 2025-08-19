package com.mob.xtravu2.data.repository

import android.util.Log
import com.mob.xtravu2.data.SupabaseConfig
import com.mob.xtravu2.data.model.DeviceTelemetry
import com.mob.xtravu2.data.model.Devices
import com.mob.xtravu2.data.model.Otp
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import io.github.jan.supabase.gotrue.providers.builtin.Email
import io.github.jan.supabase.gotrue.user.UserInfo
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
    // Device management methods
    suspend fun signIn(email: String?,password: String?): Result<UserInfo?> {
       val response= supabaseConfig.auth.signUpWith(Email) {
            this.email = email!!
            this.password = password!!
        }
        return Result.success(response)
    }
    suspend fun loginWithEmail(email: String, password: String) {
        try {
            val session = supabaseConfig.auth.signInWith(Email) {
                this.email = email
                this.password = password
            }
            println("✅ Logged in, token: ${session}")
            return session;
        } catch (e: Exception) {
            println("❌ Login failed: ${e.message}")
        }
    }
    // Device management methods
    suspend fun createDevice(device: Devices): Result<Devices> {
        return try {
            val response = supabaseConfig.database
                .from("devices")
                .upsert(device) {
                    select(Columns.list("device_id"))
                }
            val createdDevice = response.decodeSingle<Devices>()
            Result.success(createdDevice)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getDeviceById(deviceId: String): Result<Devices?> {
        return try {
            val response = supabaseConfig.database
                .from("devices")
                .select(Columns.list("device_id")) {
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


    suspend fun getDevice(): Result<Devices?> {
        return try {
            val response = supabaseConfig.database
                .from("devices")
                .select()
            val devices = response.decodeList<Devices>()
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

                    val otp = Otp(
                        id = (record["id"] as? Number)?.toInt() ?: 0,
                        device_id = record["device_id"]?.toString() ?: "",
                        otp = record["otp"]?.toString() ?: "",
                        otp_expiry = record["otp_expiry"]?.toString() ?: "",
                        otp_created = record["otp_created"]?.toString() ?: "",
                        is_pair = record["is_pair"]?.toString()?.toBoolean() ?: false,
                        device_email = record["device_email"]?.toString() ?: "",
                        device_password = record["device_password"]?.toString() ?: "",
                        device_metadata = record["device_metadata"]?.toString() ?: "",
                        created_at = record["created_at"]?.toString() ?: "",
                        updatedAt = record["updatedAt"]?.toString() ?: ""
                    )


                    Log.d("SupabaseRepository", "Created Otp object: $otp")
                    otp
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