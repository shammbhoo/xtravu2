package com.mob.xtravu2.receiver

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mob.xtravu2.MainActivity
import com.mob.xtravu2.utils.SharedPreferencesManager


class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        System.out.println("Hello Auto Launched::HIII")

        System.out.println("Hello Auto Launched::HIII")
        
        // Initialize SharedPreferencesManager
        val sessionManager = SharedPreferencesManager()
        
        if (sessionManager.getAutoLaunchSetting(context)){

            System.out.println("Hello Auto Launched::hellllloooo")
            if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
                val launchIntent = Intent(context, MainActivity::class.java)
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)

                return
            }

        }

    }
    private fun isAppRunning(context: Context): Boolean {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val runningProcesses = activityManager.runningAppProcesses
        return runningProcesses?.any { it.processName == context.packageName } == true
    }
}