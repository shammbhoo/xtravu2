package com.mob.xtravu2.services
import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.mob.xtravu2.MainActivity
import com.mob.xtravu2.utils.SharedPreferencesManager


class WakeMonitorService : Service() {
    private var isAppInBackground = false
    private val handler = Handler(Looper.getMainLooper())
    private var reopenRunnable: Runnable? = null

    companion object {
        private const val TAG = "WakeMonitorService"
        private const val CHANNEL_ID = "WakeMonitorServiceChannel"
        private const val NOTIFICATION_ID = 1
        private const val REOPEN_DELAY = 10000L // 10 seconds in milliseconds
    }

    private fun isAppInForeground(): Boolean {
        val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val appProcesses = activityManager.runningAppProcesses
        if (appProcesses == null) return false
        
        val packageName = packageName
        for (appProcess in appProcesses) {
            if (appProcess.importance == RunningAppProcessInfo.IMPORTANCE_FOREGROUND 
                && appProcess.processName == packageName) {
                return true
            }
        }
        return false
    }

    private val wakeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Log.d(TAG, "Received intent: ${intent.action}")
            try {
                // Initialize SharedPreferencesManager
                val sessionManager = SharedPreferencesManager()
                
                Log.d(TAG, "Received intent sessionManager.isAutoLunch: ${sessionManager.getAutoLaunchSetting(context)}")

                when (intent.action) {
                    Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                        if (sessionManager.getAutoLaunchSetting(context) && !isAppInForeground()) {
                            val launchIntent = Intent(context, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(launchIntent)
                        }
                    }
                    Intent.ACTION_CLOSE_SYSTEM_DIALOGS -> {
                        val reason = intent.getStringExtra("reason")
                        if (reason == "homekey" || reason == "recentapps") {
                            isAppInBackground = true
                            scheduleReopen(context)
                        }
                    }
                    Intent.ACTION_SCREEN_OFF -> {
                        isAppInBackground = true
                        scheduleReopen(context)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling broadcast: ${e.message}", e)
            }
        }
    }

    private fun scheduleReopen(context: Context) {
        reopenRunnable?.let { handler.removeCallbacks(it) }
        reopenRunnable = Runnable {
            if (isAppInBackground && !isAppInForeground()) {
                val launchIntent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(launchIntent)
                isAppInBackground = false
            }
        }
        handler.postDelayed(reopenRunnable!!, REOPEN_DELAY)
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Service created.")
        createNotificationChannel()
        val notification = buildForegroundNotification()
        startForeground(NOTIFICATION_ID, notification)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(wakeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(wakeReceiver, filter)
        }
        Log.d(TAG, "Receiver registered.")

    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Check if app is in background when service starts
        isAppInBackground = true
        scheduleReopen(this)
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        reopenRunnable?.let { handler.removeCallbacks(it) }
        unregisterReceiver(wakeReceiver)
        Log.d(TAG, "Receiver unregistered.")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * Creates the notification channel for foreground service (Android 8.0+).
     */
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Wake Monitor Service Channel",
                NotificationManager.IMPORTANCE_LOW
            )
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }

    /**
     * Builds the notification to show for the foreground service.
     */
    private fun buildForegroundNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Wake Monitor Service")
            .setContentText("Monitoring app state")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}

