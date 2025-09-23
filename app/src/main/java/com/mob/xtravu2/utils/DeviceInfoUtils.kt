package com.mob.xtravu2.utils

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.util.DisplayMetrics
import kotlinx.serialization.json.JsonObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import org.json.JSONObject
object DeviceInfoUtils {




    fun JSONObject.toGsonObject(): JsonObject {
        return Json.parseToJsonElement(this.toString()).jsonObject
    }
    /**
     * Get available storage space in GB
     */
    fun getAvailableStorageGB(): Double {
        return try {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            val blockSize = stat.blockSizeLong
            val availableBlocks = stat.availableBlocksLong
            val availableBytes = availableBlocks * blockSize
            val availableGB = availableBytes / (1024.0 * 1024.0 * 1024.0)
            (availableGB * 100.0).roundToInt() / 100.0 // Round to 2 decimal places
        } catch (e: Exception) {
            0.0
        }
    }
    fun getScreenResolutionJson(activity: Activity): JsonObject {
        return buildJsonObject {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bounds = activity.windowManager.currentWindowMetrics.bounds
                put("width", JsonPrimitive(bounds.width()))
                put("height", JsonPrimitive(bounds.height()))
            } else {
                val displayMetrics = DisplayMetrics()
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay.getMetrics(displayMetrics)
                put("width", JsonPrimitive(displayMetrics.widthPixels))
                put("height", JsonPrimitive(displayMetrics.heightPixels))
            }
        }
    }
    /**
     * Get total storage space in GB
     */
    fun getTotalStorageGB(): Double {
        return try {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            val blockSize = stat.blockSizeLong
            val totalBlocks = stat.blockCountLong
            val totalBytes = totalBlocks * blockSize
            val totalGB = totalBytes / (1024.0 * 1024.0 * 1024.0)
            (totalGB * 100.0).roundToInt() / 100.0 // Round to 2 decimal places
        } catch (e: Exception) {
            0.0
        }
    }
    
    /**
     * Get available memory in GB
     */
    fun getAvailableMemoryGB(context: Context): Double {
        return try {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val memoryInfo = ActivityManager.MemoryInfo()
            activityManager.getMemoryInfo(memoryInfo)
            val availableBytes = memoryInfo.availMem
            val availableGB = availableBytes / (1024.0 * 1024.0 * 1024.0)
            (availableGB * 100.0).roundToInt() / 100.0 // Round to 2 decimal places
        } catch (e: Exception) {
            0.0
        }
    }
    
    /**
     * Get total memory in GB
     */
    fun getTotalMemoryGB(context: Context): Double {
        return try {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val memoryInfo = ActivityManager.MemoryInfo()
            activityManager.getMemoryInfo(memoryInfo)
            val totalBytes = memoryInfo.totalMem
            val totalGB = totalBytes / (1024.0 * 1024.0 * 1024.0)
            (totalGB * 100.0).roundToInt() / 100.0 // Round to 2 decimal places
        } catch (e: Exception) {
            0.0
        }
    }
    
    /**
     * Get current timestamp in ISO format (compatible with API level 24)
     */
    fun getCurrentTimestamp(): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        dateFormat.timeZone = TimeZone.getTimeZone("UTC")
        return dateFormat.format(Date())
    }

    fun normalizeSupabaseRecord(record: Map<String, Any?>): Map<String, Any?> {
        return record.mapValues { (_, value) ->
            when (value) {
                is Map<*, *> -> {
                    // unwrap supabase {content, isString}
                    if (value.containsKey("content")) {
                        value["content"]
                    } else {
                        value // nested JSON object (like screen_resolution)
                    }
                }
                else -> value
            }
        }
    }

}
