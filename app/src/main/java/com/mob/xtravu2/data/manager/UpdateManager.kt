package com.mob.xtravu2.data.manager

import android.content.Context
import android.util.Log
import com.mob.xtravu2.data.model.UpdateCheckResult
import com.mob.xtravu2.data.model.DownloadProgress
import com.mob.xtravu2.data.service.UpdateCheckerService
import com.mob.xtravu2.data.service.UpdateDownloadService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UpdateManager @Inject constructor(
    private val updateCheckerService: UpdateCheckerService,
    val updateDownloadService: UpdateDownloadService
) {
    
    companion object {
        private const val TAG = "UpdateManager"
    }
    
    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()
    
    private val _downloadProgress = MutableStateFlow<DownloadProgress>(DownloadProgress.Idle)
    val downloadProgress: StateFlow<DownloadProgress> = _downloadProgress.asStateFlow()
    
    init {
        // Forward download progress from service to our state
        // This will be handled by collecting the flow in the ViewModel
    }
    
    /**
     * Check for updates and handle the result
     */
    suspend fun checkForUpdates(context: Context) {
        try {
            _updateState.value = UpdateState.Checking
            Log.d(TAG, "Checking for updates...")
            
            when (val result = updateCheckerService.checkForUpdatesAndCompare(context)) {
                is UpdateCheckResult.NoUpdate -> {
                    _updateState.value = UpdateState.NoUpdate
                    Log.d(TAG, "No update available")
                }
                is UpdateCheckResult.UpdateAvailable -> {
                    _updateState.value = UpdateState.UpdateAvailable(result.updateInfo)
                    Log.d(TAG, "Update available: ${result.updateInfo.version_name}")
                }
                is UpdateCheckResult.Error -> {
                    _updateState.value = UpdateState.Error(result.message)
                    Log.e(TAG, "Error checking for updates: ${result.message}")
                }
            }
        } catch (e: Exception) {
            _updateState.value = UpdateState.Error("Failed to check for updates: ${e.message}")
            Log.e(TAG, "Exception while checking for updates", e)
        }
    }
    
    /**
     * Start downloading the update
     */
    fun startDownload(context: Context, apkUrl: String) {
        try {
            _updateState.value = UpdateState.Downloading
            Log.d(TAG, "Starting download from: $apkUrl")
            updateDownloadService.downloadApk(context, apkUrl)
            
            // Start collecting progress updates
            startProgressCollection(context)
        } catch (e: Exception) {
            _updateState.value = UpdateState.Error("Failed to start download: ${e.message}")
            Log.e(TAG, "Error starting download", e)
        }
    }
    
    /**
     * Check if currently downloading
     */
    fun isDownloading(): Boolean {
        return _updateState.value is UpdateState.Downloading
    }
    
    /**
     * Start collecting progress updates from the download service
     */
    private fun startProgressCollection(context: Context) {
        // The progress will be collected by the MainActivity's LaunchedEffect
        // This method is kept for future enhancements if needed
    }
    
    /**
     * Update download progress (called from MainActivity)
     */
    fun updateDownloadProgress(progress: DownloadProgress) {
        _downloadProgress.value = progress
        Log.d(TAG, "Download progress updated: $progress")
    }
    
    /**
     * Check download progress manually
     */
    fun checkDownloadProgress(context: Context) {
        updateDownloadService.checkDownloadProgress(context)
    }
    
    /**
     * Install the downloaded APK
     */
    fun installApk(context: Context, apkPath: String) {
        try {
            _updateState.value = UpdateState.Installing
            Log.d(TAG, "Installing APK: $apkPath")
            updateDownloadService.installApk(context, apkPath)
        } catch (e: Exception) {
            _updateState.value = UpdateState.Error("Failed to install APK: ${e.message}")
            Log.e(TAG, "Error installing APK", e)
        }
    }
    
    /**
     * Check if app can install packages
     */
    fun canInstallPackages(context: Context): Boolean {
        return updateDownloadService.canInstallPackages(context)
    }
    
    /**
     * Request permission to install packages
     */
    fun requestInstallPermission(context: Context, apkPath: String? = null) {
        updateDownloadService.requestInstallPermission(context, apkPath)
    }
    
    /**
     * Check for pending installation when app resumes
     */
    fun checkPendingInstallation(context: Context) {
        if (updateDownloadService.hasPendingInstallation(context)) {
            Log.d(TAG, "Found pending installation, checking permission...")
            _updateState.value = UpdateState.Installing
        }
        updateDownloadService.checkPendingInstallation(context)
    }
    
    /**
     * Check if there's a pending installation
     */
    fun hasPendingInstallation(): Boolean {
        return updateDownloadService.hasPendingInstallation()
    }
    
    /**
     * Reset update state
     */
    fun resetState() {
        _updateState.value = UpdateState.Idle
        updateDownloadService.resetProgress()
    }
    
    /**
     * Reset update state with context (for proper cleanup)
     */
    fun resetState(context: Context) {
        _updateState.value = UpdateState.Idle
        updateDownloadService.forceUnregisterReceiver(context)
        updateDownloadService.resetProgress(context)
    }
    
    /**
     * Get current app version
     */
    fun getCurrentAppVersion(context: Context): com.mob.xtravu2.data.model.AppVersion {
        return updateCheckerService.getCurrentAppVersion(context)
    }
    
    /**
     * Check if update is needed
     */
    fun isUpdateNeeded(currentVersion: com.mob.xtravu2.data.model.AppVersion, updateInfo: com.mob.xtravu2.data.model.UpdateInfo): Boolean {
        return updateCheckerService.isUpdateNeeded(currentVersion, updateInfo)
    }
    
    /**
     * Set update available state
     */
    fun setUpdateAvailable(updateInfo: com.mob.xtravu2.data.model.UpdateInfo) {
        _updateState.value = UpdateState.UpdateAvailable(updateInfo)
    }
    
    /**
     * Set update state directly
     */
    fun setUpdateState(state: UpdateState) {
        _updateState.value = state
    }
    
    /**
     * Clean up resources
     */
    fun cleanup(context: Context) {
        updateDownloadService.cleanup(context)
    }
}

/**
 * Sealed class representing update state
 */
sealed class UpdateState {
    object Idle : UpdateState()
    object Checking : UpdateState()
    object NoUpdate : UpdateState()
    data class UpdateAvailable(val updateInfo: com.mob.xtravu2.data.model.UpdateInfo) : UpdateState()
    object Downloading : UpdateState()
    object Installing : UpdateState()
    data class Error(val message: String) : UpdateState()
}
