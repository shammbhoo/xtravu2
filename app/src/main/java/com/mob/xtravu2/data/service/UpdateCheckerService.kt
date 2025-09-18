package com.mob.xtravu2.data.service

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.mob.xtravu2.data.model.UpdateCheckResult
import com.mob.xtravu2.data.model.UpdateInfo
import com.mob.xtravu2.data.model.AppVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UpdateCheckerService @Inject constructor() {
    
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
    
    companion object {
        private const val TAG = "UpdateCheckerService"
        private const val UPDATE_INFO_URL = "https://qnychtapequjwndsblki.supabase.co/storage/v1/object/public/xtravuapk/update_info.json"
    }
    
    /**
     * Get current app version from PackageManager
     */
    fun getCurrentAppVersion(context: Context): AppVersion {
        return try {
            val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val versionCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                packageInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode
            }
            AppVersion(
                versionCode = versionCode,
                versionName = packageInfo.versionName ?: "1.0"
            )
        } catch (e: PackageManager.NameNotFoundException) {
            Log.e(TAG, "Error getting package info", e)
            AppVersion(versionCode = 1, versionName = "1.0")
        }
    }
    
    /**
     * Check for updates by fetching update info from server
     */
    suspend fun checkForUpdates(): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Checking for updates from: $UPDATE_INFO_URL")
            
            val request = Request.Builder()
                .url(UPDATE_INFO_URL)
                .build()
            
            val response = httpClient.newCall(request).execute()
            
            if (!response.isSuccessful) {
                Log.e(TAG, "Failed to fetch update info: ${response.code} ${response.message}")
                return@withContext UpdateCheckResult.Error("Failed to fetch update info: ${response.code}")
            }
            
            val responseBody = response.body?.string()
            if (responseBody.isNullOrEmpty()) {
                Log.e(TAG, "Empty response body")
                return@withContext UpdateCheckResult.Error("Empty response from server")
            }
            
            Log.d(TAG, "Update info response: $responseBody")
            
            val updateInfo = json.decodeFromString<UpdateInfo>(responseBody)
            Log.d(TAG, "Parsed update info: versionCode=${updateInfo.version_code}, versionName=${updateInfo.version_name}")
            
            UpdateCheckResult.UpdateAvailable(updateInfo)
            
        } catch (e: IOException) {
            Log.e(TAG, "Network error while checking for updates", e)
            UpdateCheckResult.Error("Network error: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Error checking for updates", e)
            UpdateCheckResult.Error("Error: ${e.message}")
        }
    }
    
    /**
     * Check if update is needed by comparing version codes
     */
    fun isUpdateNeeded(currentVersion: AppVersion, updateInfo: UpdateInfo): Boolean {
        val isNewerVersion = updateInfo.version_code > currentVersion.versionCode
        Log.d(TAG, "Version comparison: current=${currentVersion.versionCode}, server=${updateInfo.version_name}, updateNeeded=$isNewerVersion")
        return isNewerVersion
    }
    
    /**
     * Check for updates and determine if update is needed
     */
    suspend fun checkForUpdatesAndCompare(context: Context): UpdateCheckResult = withContext(Dispatchers.IO) {
        val currentVersion = getCurrentAppVersion(context)
        Log.d(TAG, "Current app version: ${currentVersion.versionCode} (${currentVersion.versionName})")
        
        when (val updateResult = checkForUpdates()) {
            is UpdateCheckResult.UpdateAvailable -> {
                if (isUpdateNeeded(currentVersion, updateResult.updateInfo)) {
                    Log.d(TAG, "Update needed: ${updateResult.updateInfo.version_name}")
                    updateResult
                } else {
                    Log.d(TAG, "No update needed, app is up to date")
                    UpdateCheckResult.NoUpdate
                }
            }
            else -> updateResult
        }
    }
}
