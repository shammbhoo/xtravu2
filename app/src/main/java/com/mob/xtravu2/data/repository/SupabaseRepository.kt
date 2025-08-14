package com.mob.xtravu2.data.repository

import android.util.Log
import com.mob.xtravu2.data.SupabaseConfig
import com.mob.xtravu2.data.model.Devices
import com.mob.xtravu2.data.model.Otp
import com.mob.xtravu2.data.model.PairedOtp
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.postgresListDataFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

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
        supabaseConfig.realtime.connect()

        val channel = supabaseConfig.realtime.channel("public:otp")

        // Create the flow BEFORE subscribing
        val flow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "otp"
            filter = "device_id=eq.$deviceId"
        }
            .filter {
                it is PostgresAction.Insert ||
                        it is PostgresAction.Update ||
                        it is PostgresAction.Delete
            }
            .map { action ->
                val record = when (action) {
                    is PostgresAction.Insert -> action.record
                    is PostgresAction.Update -> action.record
                    is PostgresAction.Delete -> action.oldRecord
                    else -> emptyMap()
                }
                Otp(
                    id = record["id"] as? Int ?: 0,
                    device_id = record["device_id"] as? String ?: "",
                    otp = record["otp"] as? Int ?: 0,
                    is_pair = record["is_pair"] as? Boolean ?: true
                )
            }

        // Now subscribe AFTER flow is set up
        channel.subscribe(blockUntilSubscribed = true)

        return flow
    }

}