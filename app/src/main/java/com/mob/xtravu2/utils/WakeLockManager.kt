package com.mob.xtravu2.utils

import android.content.Context
import android.os.PowerManager
import android.util.Log

/**
 * Utility class to manage wake locks and prevent device sleep
 * This ensures the app stays active and doesn't go to background mode
 */
object WakeLockManager {
    
    private const val TAG = "WakeLockManager"
    private const val WAKE_LOCK_TAG = "Xtravu2::KeepScreenAwake"
    
    private var wakeLock: PowerManager.WakeLock? = null
    private var isInitialized = false
    
    /**
     * Initialize the wake lock manager
     * @param context Application context
     */
    fun initialize(context: Context) {
        try {
            if (!isInitialized) {
                val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = powerManager.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    WAKE_LOCK_TAG
                )
                isInitialized = true
                Log.d(TAG, "Wake lock manager initialized successfully")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing wake lock manager: ${e.message}", e)
        }
    }
    
    /**
     * Acquire wake lock to prevent device sleep
     * @param timeoutMs Timeout in milliseconds (0 for indefinite)
     */
    fun acquireWakeLock(timeoutMs: Long = 0) {
        try {
            if (isInitialized && wakeLock?.isHeld == false) {
                if (timeoutMs > 0) {
                    wakeLock?.acquire(timeoutMs)
                } else {
                    wakeLock?.acquire()
                }
                Log.d(TAG, "Wake lock acquired - device will stay awake")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error acquiring wake lock: ${e.message}", e)
        }
    }
    
    /**
     * Release wake lock to allow device sleep
     */
    fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
                Log.d(TAG, "Wake lock released - device can now sleep")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing wake lock: ${e.message}", e)
        }
    }
    
    /**
     * Check if wake lock is currently held
     */
    fun isWakeLockHeld(): Boolean {
        return wakeLock?.isHeld == true
    }
    
    /**
     * Clean up resources
     */
    fun cleanup() {
        try {
            releaseWakeLock()
            wakeLock = null
            isInitialized = false
            Log.d(TAG, "Wake lock manager cleaned up")
        } catch (e: Exception) {
            Log.e(TAG, "Error cleaning up wake lock manager: ${e.message}", e)
        }
    }
}



