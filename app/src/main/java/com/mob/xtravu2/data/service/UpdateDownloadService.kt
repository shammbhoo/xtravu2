package com.mob.xtravu2.data.service

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.mob.xtravu2.data.model.DownloadProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UpdateDownloadService @Inject constructor() {
    
    companion object {
        private const val TAG = "UpdateDownloadService"
        private const val APK_FILE_NAME = "xtravu_update.apk"
        private const val FILE_PROVIDER_AUTHORITY = "com.mob.xtravu2.fileprovider"
    }
    
    private val _downloadProgress = MutableStateFlow<DownloadProgress>(DownloadProgress.Idle)
    val downloadProgress: StateFlow<DownloadProgress> = _downloadProgress.asStateFlow()
    
    private var downloadId: Long = -1
    private var downloadManager: DownloadManager? = null
    private var downloadReceiver: BroadcastReceiver? = null
    private var progressCheckingJob: kotlinx.coroutines.Job? = null
    private var downloadedApkPath: String? = null
    private var pendingInstallPath: String? = null
    
    /**
     * Download APK file using DownloadManager
     */
    fun downloadApk(context: Context, apkUrl: String) {
        try {
            Log.d(TAG, "Starting download from URL: $apkUrl")
            downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            
            // Create download directory if it doesn't exist
            val downloadDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "updates")
            if (!downloadDir.exists()) {
                val created = downloadDir.mkdirs()
                Log.d(TAG, "Download directory created: $created")
            }
            
            val apkFile = File(downloadDir, APK_FILE_NAME)
            Log.d(TAG, "APK file path: ${apkFile.absolutePath}")
            
            // Store the actual file path for later use
            downloadedApkPath = apkFile.absolutePath
            
            // Delete existing APK file if it exists
            if (apkFile.exists()) {
                val deleted = apkFile.delete()
                Log.d(TAG, "Existing APK file deleted: $deleted")
            }
            
            val request = DownloadManager.Request(Uri.parse(apkUrl))
                .setTitle("XtraVu Update")
                .setDescription("Downloading latest version...")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationUri(Uri.fromFile(apkFile))
                .setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI or DownloadManager.Request.NETWORK_MOBILE)
                .setAllowedOverRoaming(false)
            
            downloadId = downloadManager!!.enqueue(request)
            Log.d(TAG, "Download started with ID: $downloadId")
            
            // Register receiver to monitor download progress
            registerDownloadReceiver(context)
            
            // Set initial progress
            _downloadProgress.value = DownloadProgress.Progress(0)
            
            // Start periodic progress checking as backup
            startProgressChecking(context)
            
        } catch (e: Exception) {
            Log.e(TAG, "Error starting download", e)
            _downloadProgress.value = DownloadProgress.Error("Failed to start download: ${e.message}")
        }
    }
    
    /**
     * Start periodic progress checking as backup to broadcast receiver
     */
    private fun startProgressChecking(context: Context) {
        progressCheckingJob?.cancel() // Cancel any existing job
        progressCheckingJob = kotlinx.coroutines.GlobalScope.launch {
            while (downloadId != -1L && downloadManager != null && isActive) {
                checkDownloadStatus(context)
                kotlinx.coroutines.delay(1000) // Check every second
            }
        }
    }
    
    /**
     * Manually check download progress
     */
    fun checkDownloadProgress(context: Context) {
        if (downloadId != -1L && downloadManager != null) {
            Log.d(TAG, "Manually checking download progress for ID: $downloadId")
            checkDownloadStatus(context)
        } else {
            Log.w(TAG, "Cannot check progress: downloadId=$downloadId, downloadManager=$downloadManager")
        }
    }
    
    /**
     * Register broadcast receiver to monitor download progress
     */
    private fun registerDownloadReceiver(context: Context) {
        downloadReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    DownloadManager.ACTION_DOWNLOAD_COMPLETE -> {
                        val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                        if (id == downloadId) {
                            checkDownloadStatus(context)
                        }
                    }
                    DownloadManager.ACTION_NOTIFICATION_CLICKED -> {
                        // Handle notification click if needed
                    }
                }
            }
        }
        
        val filter = IntentFilter().apply {
            addAction(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
            addAction(DownloadManager.ACTION_NOTIFICATION_CLICKED)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(downloadReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(downloadReceiver, filter)
        }
    }
    
    /**
     * Unregister the download receiver
     */
    private fun unregisterDownloadReceiver(context: Context) {
        downloadReceiver?.let { receiver ->
            try {
                context.unregisterReceiver(receiver)
                Log.d(TAG, "Download receiver unregistered")
            } catch (e: Exception) {
                Log.e(TAG, "Error unregistering download receiver", e)
            }
        }
        downloadReceiver = null
    }
    
    /**
     * Check download status and handle completion
     */
    private fun checkDownloadStatus(context: Context) {
        val query = DownloadManager.Query().setFilterById(downloadId)
        val cursor: Cursor? = downloadManager?.query(query)
        
        Log.d(TAG, "Checking download status for ID: $downloadId")
        
        if (cursor?.moveToFirst() == true) {
            val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val localUri = cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))
            val bytesDownloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val totalBytes = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            
            Log.d(TAG, "Download status: $status, bytes: $bytesDownloaded/$totalBytes")
            
            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    Log.d(TAG, "Download completed successfully")
                    // Show 100% progress first, then completion
                    _downloadProgress.value = DownloadProgress.Progress(100)
                    kotlinx.coroutines.GlobalScope.launch {
                        kotlinx.coroutines.delay(1000) // Show 100% for 1 second
                        // Use the stored file path instead of localUri
                        val apkPath = downloadedApkPath ?: localUri ?: ""
                        Log.d(TAG, "Download completed, APK path: $apkPath")
                        _downloadProgress.value = DownloadProgress.Completed(apkPath)
                        // Unregister receiver after completion
                        unregisterDownloadReceiver(context)
                    }
                }
                DownloadManager.STATUS_FAILED -> {
                    val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    Log.e(TAG, "Download failed with reason: $reason")
                    _downloadProgress.value = DownloadProgress.Error("Download failed: $reason")
                    // Unregister receiver after failure
                    unregisterDownloadReceiver(context)
                }
                DownloadManager.STATUS_PAUSED -> {
                    Log.w(TAG, "Download paused")
                }
                DownloadManager.STATUS_PENDING -> {
                    Log.d(TAG, "Download pending")
                    _downloadProgress.value = DownloadProgress.Progress(0)
                }
                DownloadManager.STATUS_RUNNING -> {
                    if (totalBytes > 0) {
                        val percentage = ((bytesDownloaded * 100) / totalBytes).toInt()
                        _downloadProgress.value = DownloadProgress.Progress(percentage)
                        Log.d(TAG, "Download progress: $percentage% ($bytesDownloaded/$totalBytes bytes)")
                    } else {
                        Log.d(TAG, "Download running but total bytes unknown")
                        _downloadProgress.value = DownloadProgress.Progress(0)
                    }
                }
                else -> {
                    Log.w(TAG, "Unknown download status: $status")
                }
            }
        } else {
            Log.w(TAG, "No download found with ID: $downloadId")
        }
        cursor?.close()
    }
    
    /**
     * Install APK file
     */
    fun installApk(context: Context, apkPath: String) {
        try {
            Log.d(TAG, "Attempting to install APK: $apkPath")
            
            // Check if we have permission to install packages (Android 8.0+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    Log.e(TAG, "App does not have permission to install packages")
                    _downloadProgress.value = DownloadProgress.Error("Permission required to install APK. Please enable 'Install unknown apps' permission.")
                    return
                }
            }
            
            // Use the file path directly (should be a proper file path now)
            val apkFile = File(apkPath)
            
            Log.d(TAG, "Looking for APK file at: ${apkFile.absolutePath}")
            if (!apkFile.exists()) {
                Log.e(TAG, "APK file not found: ${apkFile.absolutePath}")
                _downloadProgress.value = DownloadProgress.Error("APK file not found: ${apkFile.absolutePath}")
                return
            }
            
            Log.d(TAG, "APK file exists, size: ${apkFile.length()} bytes")
            
            val intent = Intent(Intent.ACTION_VIEW)
            val apkUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                // Use FileProvider for Android 7.0+
                FileProvider.getUriForFile(context, FILE_PROVIDER_AUTHORITY, apkFile)
            } else {
                // Use file URI for older versions
                Uri.fromFile(apkFile)
            }
            
            intent.setDataAndType(apkUri, "application/vnd.android.package-archive")
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            
            Log.d(TAG, "Starting installation with URI: $apkUri")
            context.startActivity(intent)
            
        } catch (e: Exception) {
            Log.e(TAG, "Error installing APK", e)
            _downloadProgress.value = DownloadProgress.Error("Failed to install APK: ${e.message}")
        }
    }
    
    /**
     * Check if app has permission to install packages
     */
    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // For Android 8.0+, check if "Install unknown apps" is enabled for this app
            try {
                // Use PackageManager to check if we can request package installs
                // This returns true if the setting is enabled, false if disabled
                val canInstall = context.packageManager.canRequestPackageInstalls()
                Log.d(TAG, "Install permission check: canRequestPackageInstalls=$canInstall")
                canInstall
            } catch (e: Exception) {
                Log.e(TAG, "Error checking install permission: ${e.message}")
                false
            }
        } else {
            // For Android 7.1 and below, no special permission needed
            true
        }
    }
    
    /**
     * Request permission to install packages (Android 8.0+)
     */
    fun requestInstallPermission(context: Context, apkPath: String? = null) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Store the APK path for later installation
            if (apkPath != null) {
                pendingInstallPath = apkPath
                // Also persist to SharedPreferences in case app is killed
                val prefs = context.getSharedPreferences("update_prefs", Context.MODE_PRIVATE)
                prefs.edit().putString("pending_install_path", apkPath).apply()
                Log.d(TAG, "Stored pending install path: $apkPath")
            }
            
            val intent = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
            intent.data = Uri.parse("package:${context.packageName}")
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            context.startActivity(intent)
        }
    }
    
    /**
     * Clean up resources
     */
    fun cleanup(context: Context) {
        progressCheckingJob?.cancel()
        progressCheckingJob = null
        
        downloadReceiver?.let { receiver ->
            try {
                context.unregisterReceiver(receiver)
            } catch (e: Exception) {
                Log.e(TAG, "Error unregistering download receiver", e)
            }
        }
        downloadReceiver = null
        downloadManager = null
        downloadedApkPath = null
    }
    
    /**
     * Reset download progress
     */
    fun resetProgress() {
        progressCheckingJob?.cancel()
        progressCheckingJob = null
        downloadId = -1
        downloadedApkPath = null
        pendingInstallPath = null
        _downloadProgress.value = DownloadProgress.Idle
        // Note: We can't unregister receiver here as we don't have context
        // The receiver will be unregistered when download completes or fails
    }
    
    fun resetProgress(context: Context) {
        resetProgress()
        // Also clear SharedPreferences
        val prefs = context.getSharedPreferences("update_prefs", Context.MODE_PRIVATE)
        prefs.edit().remove("pending_install_path").apply()
    }
    
    /**
     * Force unregister receiver (for cleanup)
     */
    fun forceUnregisterReceiver(context: Context) {
        unregisterDownloadReceiver(context)
    }
    
    /**
     * Check if there's a pending installation and proceed if permission is granted
     */
    fun checkPendingInstallation(context: Context) {
        // First check if we have a pending path in memory
        var apkPath = pendingInstallPath
        
        // If not, check SharedPreferences (in case app was killed and restarted)
        if (apkPath == null) {
            val prefs = context.getSharedPreferences("update_prefs", Context.MODE_PRIVATE)
            apkPath = prefs.getString("pending_install_path", null)
            if (apkPath != null) {
                pendingInstallPath = apkPath
                Log.d(TAG, "Restored pending install path from SharedPreferences: $apkPath")
            }
        }
        
        Log.d(TAG, "Checking pending installation: pendingPath=$apkPath, hasPermission=${canInstallPackages(context)}")
        if (apkPath != null && canInstallPackages(context)) {
            Log.d(TAG, "Permission granted, proceeding with pending installation: $apkPath")
            // Update state to installing before proceeding
            _downloadProgress.value = DownloadProgress.Progress(100)
            installApk(context, apkPath)
            pendingInstallPath = null
            // Clear from SharedPreferences
            val prefs = context.getSharedPreferences("update_prefs", Context.MODE_PRIVATE)
            prefs.edit().remove("pending_install_path").apply()
        } else if (apkPath != null) {
            Log.d(TAG, "Still waiting for permission, pending path: $apkPath")
        }
    }
    
    /**
     * Check if there's a pending installation
     */
    fun hasPendingInstallation(): Boolean {
        return pendingInstallPath != null
    }
    
    /**
     * Check if there's a pending installation (including SharedPreferences)
     */
    fun hasPendingInstallation(context: Context): Boolean {
        if (pendingInstallPath != null) return true
        val prefs = context.getSharedPreferences("update_prefs", Context.MODE_PRIVATE)
        return prefs.getString("pending_install_path", null) != null
    }
}
