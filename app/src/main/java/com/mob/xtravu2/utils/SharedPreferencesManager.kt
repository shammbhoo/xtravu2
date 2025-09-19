package com.mob.xtravu2.utils

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.mob.xtravu2.data.model.PlaylistConfig
import com.mob.xtravu2.data.model.ScheduleJsonConfig
import io.github.jan.supabase.gotrue.user.UserInfo
import javax.inject.Inject
import javax.inject.Singleton
import androidx.core.content.edit
import org.json.JSONObject

@Singleton
class SharedPreferencesManager @Inject constructor() {
    
    companion object {
        private const val PREF_NAME = "XtravuPlaylistPrefs"
        private const val KEY_PLAYLIST_CONFIG = "playlist_config"

        private const val KEY_SCHEDULE_JSON_CONFIG = "schedule_json_config"
        private const val KEY_DOWNLOAD_STATUS = "download_status"
        private const val KEY_SCHEDULE_DOWNLOAD_STATUS = "schedule_download_status"
        private const val KEY_LAST_UPDATE = "last_update"
        private const val KEY_AUTO_LAUNCH = "auto_launch"
        private const val KEY_SHOW_PROGRESS_BAR = "show_progress_bar"
        private const val KEY_USER_INFO = "user_info"
        private const val KEY_DEVICE_ID = "device_id"

    }

    
    private fun getSharedPreferences(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }
    fun saveStringData(context: Context?,key: String,data: String?){
        if (context == null) return
        val prefs = getSharedPreferences(context)
        prefs.edit()
            .putString(key, data)
            .apply()
    }
    fun getStringData(context: Context?,key: String): String?{
        if (context == null) return null
        val prefs = getSharedPreferences(context)
        val data = prefs.getString(key, null)
        return if (data!=null){
            return data
        }
        else{
            null
        }
    }
    
    fun clearStringData(context: Context?, key: String) {
        if (context == null) return
        val prefs = getSharedPreferences(context)
        prefs.edit()
            .remove(key)
            .apply()
    }
    
    fun hasStringData(context: Context?, key: String): Boolean {
        if (context == null) return false
        val prefs = getSharedPreferences(context)
        return prefs.contains(key) && !prefs.getString(key, null).isNullOrBlank()
    }
    fun saveDeviceId(context: Context?, deviceId: String?){
        if (context==null) return

        val prefs=getSharedPreferences(context)
        prefs.edit{
            putString(KEY_DEVICE_ID,deviceId)
        }
    }
    fun getDeviceId(context: Context): String?{
        val prefs=getSharedPreferences(context)
        return prefs.getString(KEY_DEVICE_ID,null)
    }
    fun saveUserInfo(context: Context?,userInfo: String?){
        if (context==null){
            return
        }
        val prefs=getSharedPreferences(context)
        prefs.edit {
            putString(KEY_USER_INFO, userInfo)
        }
    }

    fun getOrganizationId(context: Context): String?{
        if (context == null) return null
        val prefs=getSharedPreferences(context)
        val userInfo=prefs.getString(KEY_USER_INFO,null)
        if (userInfo!=null){
            try {
                val jsonObj= JSONObject(userInfo)
                val organizationId=jsonObj.getJSONObject("appMetadata").getJSONObject("organisation_id").getString("content")
                return organizationId
            }
            catch (e: Exception){
                e.printStackTrace()
                return null
            }
        }
        return null

    }

    fun getUserInfo(context: Context?): String?{
        if (context == null) return null
        val prefs=getSharedPreferences(context)
        val jsonString=prefs.getString(KEY_USER_INFO,null)
        return jsonString
    }
    
    fun savePlaylistConfig(context: Context?, playlistConfig: PlaylistConfig) {
        if (context == null) return
        val prefs = getSharedPreferences(context)
        val gson = Gson()
        val jsonString = gson.toJson(playlistConfig)
        
        prefs.edit {
            putString(KEY_PLAYLIST_CONFIG, jsonString)
                .putLong(KEY_LAST_UPDATE, System.currentTimeMillis())
        }
    }
    
    fun getPlaylistConfig(context: Context?): PlaylistConfig? {
        if (context == null) return null
        val prefs = getSharedPreferences(context)
        val jsonString = prefs.getString(KEY_PLAYLIST_CONFIG, null)
        
        return if (jsonString != null) {
            try {
                val gson = Gson()
                gson.fromJson(jsonString, PlaylistConfig::class.java)
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        } else {
            null
        }
    }
    fun saveScheduleJsonConfig(context: Context?, scheduleJsonConfig: ScheduleJsonConfig?) {
        if (context == null) return
        val prefs = getSharedPreferences(context)
        val gson = Gson()
        val jsonString = gson.toJson(scheduleJsonConfig)

        prefs.edit()
            .putString(KEY_SCHEDULE_JSON_CONFIG, jsonString)
            .putLong(KEY_LAST_UPDATE, System.currentTimeMillis())
            .apply()
    }

    fun getScheduleJsonConfig(context: Context?): ScheduleJsonConfig? {
        if (context == null) return null
        val prefs = getSharedPreferences(context)
        val jsonString = prefs.getString(KEY_SCHEDULE_JSON_CONFIG, null)

        return if (jsonString != null) {
            try {
                val gson = Gson()
                gson.fromJson(jsonString, ScheduleJsonConfig::class.java)
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        } else {
            null
        }
    }
    fun saveScheduleDownloadStatus(context: Context?, isCompleted: Boolean) {
        if (context == null) return
        val prefs = getSharedPreferences(context)
        prefs.edit()
            .putBoolean(KEY_SCHEDULE_DOWNLOAD_STATUS, isCompleted)
            .apply()
    }
    fun getScheduleDownloadStatus(context: Context?): Boolean {
        if (context == null) return false
        val prefs = getSharedPreferences(context)
        return prefs.getBoolean(KEY_SCHEDULE_DOWNLOAD_STATUS, false)
    }
    fun saveDownloadStatus(context: Context?, isCompleted: Boolean) {
        if (context == null) return
        val prefs = getSharedPreferences(context)
        prefs.edit()
            .putBoolean(KEY_DOWNLOAD_STATUS, isCompleted)
            .apply()
    }
    
    fun getDownloadStatus(context: Context?): Boolean {
        if (context == null) return false
        val prefs = getSharedPreferences(context)
        return prefs.getBoolean(KEY_DOWNLOAD_STATUS, false)
    }
    
    fun clearPlaylistData(context: Context?) {
        if (context == null) return
        val prefs = getSharedPreferences(context)
        prefs.edit()
            .remove(KEY_PLAYLIST_CONFIG)
            .remove(KEY_DOWNLOAD_STATUS)
            .remove(KEY_LAST_UPDATE)
            .apply()
    }
    fun clearSchedulePlaylistData(context: Context?) {
        if (context == null) return
        val prefs = getSharedPreferences(context)
        prefs.edit()
            .remove(KEY_SCHEDULE_JSON_CONFIG)
            .remove(KEY_DOWNLOAD_STATUS)
            .remove(KEY_LAST_UPDATE)
            .apply()
    }
    
    fun hasStoredPlaylist(context: Context?): Boolean {
        if (context == null) return false
        val prefs = getSharedPreferences(context)
        return prefs.contains(KEY_PLAYLIST_CONFIG)
    }
    
    // Auto-launch functionality
    fun saveAutoLaunchSetting(context: Context?, isEnabled: Boolean) {
        if (context == null) return
        val prefs = getSharedPreferences(context)
        prefs.edit()
            .putBoolean(KEY_AUTO_LAUNCH, isEnabled)
            .apply()
    }
    
    fun getAutoLaunchSetting(context: Context?): Boolean {
        if (context == null) return false
        val prefs = getSharedPreferences(context)
        return prefs.getBoolean(KEY_AUTO_LAUNCH, true) // Default to true
    }
    
    // Show progress bar functionality
    fun saveShowProgressBarSetting(context: Context?, isEnabled: Boolean) {
        if (context == null) return
        val prefs = getSharedPreferences(context)
        prefs.edit()
            .putBoolean(KEY_SHOW_PROGRESS_BAR, isEnabled)
            .apply()
    }
    
    fun getShowProgressBarSetting(context: Context?): Boolean {
        if (context == null) return false
        val prefs = getSharedPreferences(context)
        return prefs.getBoolean(KEY_SHOW_PROGRESS_BAR, true) // Default to true
    }
    
    fun clearAllData(context: Context?) {
        if (context == null) return
        val prefs = getSharedPreferences(context)
        prefs.edit().clear().apply()
    }
}
