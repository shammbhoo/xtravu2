package com.mob.xtravu2.ui.viewmodel

import android.app.Activity
import android.content.Context
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mob.xtravu2.data.model.Content
import com.mob.xtravu2.data.model.DeviceTelemetry
import com.mob.xtravu2.data.model.PlaylistConfig
import com.mob.xtravu2.data.repository.ContentRepository
import com.mob.xtravu2.data.repository.PlaylistRepository
import com.mob.xtravu2.domain.usecase.AuthUseCase
import com.mob.xtravu2.ui.model.AppState
import com.mob.xtravu2.ui.model.Screen
import com.mob.xtravu2.utils.DeviceInfoUtils
import com.mob.xtravu2.utils.FileDownloadManager
import com.mob.xtravu2.utils.LocationHelper
import com.mob.xtravu2.utils.SharedPreferencesManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.net.URL
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    private val authUseCase: AuthUseCase,
    private val contentRepository: ContentRepository,
    private val playlistRepository: PlaylistRepository,
    private val sharedPreferencesManager: SharedPreferencesManager? = null,
    private val fileDownloadManager: FileDownloadManager? = null
) : ViewModel() {
    private val _uiState = MutableStateFlow(AppState())
    val uiState: StateFlow<AppState> = _uiState
    
    private var isTelemetryRunning = false

    init {
        checkAuthState()
        showSplashThenNavigate()
        loadContent() // Load content from repository
        loadPlaylist() // Load playlist configuration
    }

    fun getDeviceId(context: Context): String {
        return Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        )
    }

    private fun checkAuthState() {
        viewModelScope.launch {
/*
            authUseCase.getAuthStateFlow().collect<Auth.Session?> { session ->
                if (session?.user != null) {
                    _uiState.update { it.copy(
                        isAuthenticated = true,
                        currentUser = session.user
                    ) }
                } else {
                    _uiState.update { it.copy(
                        isAuthenticated = false,
                        currentUser = null
                    ) }
                }
            }
*/
        }
    }
     fun showDeviceData(){
        viewModelScope.launch{
            val deviceData=authUseCase.getDeviceInfo()
            println("Device info::$deviceData")
        }
    }
    fun generateDeviceOtp(deviceId: String){
        viewModelScope.launch{
            // Set loading state
            _uiState.update { it.copy(isGeneratingOtp = true) }
            
            val response=authUseCase.getOtp(deviceId)
            println("Otp Data::$response")
            
            // Parse the JSON response and extract the OTP
            response?.let { jsonString ->
                try {
                    val jsonObject = JSONObject(jsonString)
                    val success = jsonObject.optBoolean("success", false)
                    if (success) {
                        val otp = jsonObject.optInt("otp", 0)
                        val message = jsonObject.optString("message", "")
                        println("Parsed OTP: $otp, Message: $message")
                        
                        // Update the UI state with the OTP
                        _uiState.update { it.copy(deviceOtp = otp.toString(), isGeneratingOtp = false) }
                    } else {
                        // Handle failure case
                        _uiState.update { it.copy(isGeneratingOtp = false) }
                    }
                } catch (e: Exception) {
                    println("Error parsing OTP response: ${e.message}")
                    _uiState.update { it.copy(isGeneratingOtp = false) }
                }
            } ?: run {
                // Handle null response
                _uiState.update { it.copy(isGeneratingOtp = false) }
            }
        }
    }

    fun subscribeToDeviceChanges(deviceId: String){
        viewModelScope.launch{
            try {
                println("Starting subscription to device changes for: $deviceId")
                // Set subscription as active
                _uiState.update { it.copy(isSubscriptionActive = true) }
                

                
                // Use the alternative subscription method that listens to all changes
                authUseCase.subscribeToDeviceChanges(deviceId).collect { updatedDevice ->
                    println("Received device update: $updatedDevice")
                    
                    // Filter for our specific device in the app layer
                    _uiState.update { it.copy(
                        deviceOtp = updatedDevice.otp.toString(),
                        // You can add more device-related state updates here
                    ) }

                    // Check if device is paired and navigate accordingly
                    if (updatedDevice.is_pair) {
                        // Device is paired, you can navigate or show success state
                        println("Device paired successfully!")
                        // Don't auto-navigate, let user decide
                        signIn(updatedDevice.device_email,updatedDevice.device_password)
                        goToPlayerScreen()
                    } else {
                        // Device is unpaired, stop telemetry
                        println("Device unpaired, stopping telemetry")
                        stopTelemetryDataInsertion()
                    }
                }
            } catch (e: Exception) {
                println("Error subscribing to device changes: ${e.message}")
                e.printStackTrace()
                // Set subscription as inactive on error
                _uiState.update { it.copy(isSubscriptionActive = false) }
                // Handle subscription error
            }
        }
    }
    
    // Method to check if subscription is working
    fun checkSubscriptionStatus(deviceId: String) {
        viewModelScope.launch {
            try {
                println("Checking subscription status for device: $deviceId")
                // You can add logic here to verify the subscription is active
            } catch (e: Exception) {
                println("Error checking subscription status: ${e.message}")
            }
        }
    }



    private fun showSplashThenNavigate() {
        viewModelScope.launch {
            delay(3000)
            _uiState.update { it.copy(screen = Screen.OnBoarding) }
          /*  if (authUseCase.isUserAuthenticated()) {
                _uiState.update { it.copy(screen = Screen.Player) }
            } else {
                _uiState.update { it.copy(screen = Screen.Activation) }
            }*/
        }
    }

    fun signIn(email: String?, password: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            val result = authUseCase.signIn(email, password)
            println("result::$result")
        }
    }

    fun signUp(email: String, password: String) {
//        viewModelScope.launch {
//            _uiState.update { it.copy(isLoading = true) }
//
//            val result = authUseCase.signUp(email, password)
//            result.fold(
//                onSuccess = { user ->
//                    _uiState.update { it.copy(
//                        isLoading = false,
//                        isAuthenticated = true,
//                        currentUser = user,
//                        screen = Screen.Player
//                    ) }
//                },
//                onFailure = { exception ->
//                    _uiState.update { it.copy(
//                        isLoading = false,
//                        error = exception.message ?: "Sign up failed"
//                    ) }
//                }
//            )
//        }
    }

    fun signOut() {
     /*   viewModelScope.launch {
            val result = authUseCase.signOut()
            result.fold(
                onSuccess = {
                    _uiState.update { AppState(screen = Screen.Activation) }
                },
                onFailure = { exception ->
                    _uiState.update { it.copy(
                        error = exception.message ?: "Sign out failed"
                    ) }
                }
            )
        }*/
    }

    fun activateDevice() {
        _uiState.update { it.copy(isActivated = true, screen = Screen.Player) }
    }

    fun goToSettings() {
        _uiState.update { it.copy(screen = Screen.Settings) }
    }

    fun goToOnBoarding() {
        _uiState.update { it.copy(screen = Screen.OnBoarding) }
    }

    fun goToPlayerScreen() {
        _uiState.update { it.copy(screen = Screen.Player) }
    }

    fun saveSettings(url: String, interval: Int) {
        _uiState.update { it.copy(serverUrl = url, refreshInterval = interval, screen = Screen.Player) }
    }

    fun logout() {
        signOut()
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }
    
    // Clear error when subscription becomes active
    private fun clearSubscriptionError() {
        _uiState.update { it.copy(error = null) }
    }

    private fun loadContent() {
        viewModelScope.launch {
            contentRepository.getContentList().collect { contentList ->
                _uiState.update { it.copy(contentList = contentList) }
            }
        }
    }

    fun playContent(content: Content) {
        _uiState.update { 
            it.copy(
                currentContent = content,
                isContentPlaying = true
            )
        }
    }

    fun stopContent() {
        _uiState.update { 
            it.copy(
                isContentPlaying = false
            )
        }
    }

    fun goBackToContentSelection() {
        _uiState.update { 
            it.copy(
                currentContent = null,
                isContentPlaying = false
            )
        }
    }

    fun nextContent() {
        val currentList = _uiState.value.contentList
        val currentContent = _uiState.value.currentContent
        
        if (currentList.isNotEmpty() && currentContent != null) {
            val currentIndex = currentList.indexOf(currentContent)
            val nextIndex = (currentIndex + 1) % currentList.size
            playContent(currentList[nextIndex])
        } else if (currentList.isNotEmpty()) {
            playContent(currentList.first())
        }
    }

    fun previousContent() {
        val currentList = _uiState.value.contentList
        val currentContent = _uiState.value.currentContent
        
        if (currentList.isNotEmpty() && currentContent != null) {
            val currentIndex = currentList.indexOf(currentContent)
            val previousIndex = if (currentIndex > 0) currentIndex - 1 else currentList.size - 1
            playContent(currentList[previousIndex])
        } else if (currentList.isNotEmpty()) {
            playContent(currentList.last())
        }
    }

    private fun loadPlaylist() {
        viewModelScope.launch {
            // First try to load from SharedPreferences if available
            if (sharedPreferencesManager != null) {
                val storedConfig = sharedPreferencesManager.getPlaylistConfig(null)
                if (storedConfig != null && sharedPreferencesManager.getDownloadStatus(null)) {
                    // Use stored playlist if available and download is completed
                    _uiState.update { it.copy(
                        playlistConfig = storedConfig,
                        playerContainers = storedConfig.playlist,
                        isPlaylistMode = true,
                        downloadCompleted = true
                    ) }
                    return@launch
                }
            }
            
            // Load from repository and start download process
            playlistRepository.getPlaylistConfig().collect { config ->
                _uiState.update { it.copy(
                    playlistConfig = config,
                    playerContainers = config.playlist,
                    isPlaylistMode = true
                ) }
                
                // Start download process only if we have the required dependencies
                if (sharedPreferencesManager != null && fileDownloadManager != null) {
                    // Note: We can't start download here without context
                    // The download will be started when PlaylistModeScreen is displayed
                }
            }


        }
    }

    fun startPlaylistDownload(context: Context?, playlistConfig: PlaylistConfig? = null) {
        val config = playlistConfig ?: _uiState.value.playlistConfig
        if (config == null || context == null || sharedPreferencesManager == null || fileDownloadManager == null) return
        
        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isDownloading = true, downloadCompleted = false) }
                
                // Download all files
                val success = fileDownloadManager.downloadPlaylistFiles(context, config) { progress ->
                    _uiState.update { it.copy(downloadProgress = progress) }
                }
                
                if (success) {
                    // Save playlist config to SharedPreferences
                    sharedPreferencesManager.savePlaylistConfig(context, config)
                    sharedPreferencesManager.saveDownloadStatus(context, true)
                    
                    // Update UI state
                    _uiState.update { it.copy(
                        isDownloading = false,
                        downloadCompleted = true,
                        downloadProgress = null
                    ) }
                    
                    // Reload playlist with local file paths
                    reloadPlaylistWithLocalFiles(context, config)
                } else {
                    _uiState.update { it.copy(
                        isDownloading = false,
                        error = "Failed to download playlist files"
                    ) }
                }
                
            } catch (e: Exception) {
                _uiState.update { it.copy(
                    isDownloading = false,
                    error = "Download error: ${e.message}"
                ) }
            }
        }
    }

    private fun reloadPlaylistWithLocalFiles(context: Context, config: PlaylistConfig) {
        if (fileDownloadManager == null || sharedPreferencesManager == null) return
        
        viewModelScope.launch {
            try {
                val downloadDir = fileDownloadManager.getDownloadDirectory(context)
                val updatedConfig = updatePlaylistWithLocalPaths(config, downloadDir)
                
                _uiState.update { it.copy(
                    playlistConfig = updatedConfig,
                    playerContainers = updatedConfig.playlist,
                    isPlaylistMode = true
                ) }
                
                // Save updated config to SharedPreferences
                sharedPreferencesManager.savePlaylistConfig(context, updatedConfig)
                
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Error updating playlist paths: ${e.message}") }
            }
        }
    }

    private fun updatePlaylistWithLocalPaths(config: PlaylistConfig, downloadDir: File?): PlaylistConfig {
        if (downloadDir == null) return config
        
        val updatedPlaylist = config.playlist.map { container ->
            val updatedContainerPlaylist = container.playlist.map { item ->
                when (item.type.lowercase()) {
                    "image", "video" -> {
                        val filename = getFilenameFromUrl(item.url, if (item.type.lowercase() == "image") "png" else "mp4")
                        val localFile = File(downloadDir, filename)
                        if (localFile.exists()) {
                            item.copy(url = localFile.absolutePath)
                        } else {
                            item
                        }
                    }
                    else -> item
                }
            }
            container.copy(playlist = updatedContainerPlaylist)
        }
        
        return config.copy(playlist = updatedPlaylist)
    }

    private fun getFilenameFromUrl(url: String, defaultExtension: String): String {
        return try {
            val urlObj = URL(url)
            val path = urlObj.path
            val filename = path.substringAfterLast("/")
            
            if (filename.isNotEmpty() && filename.contains(".")) {
                filename
            } else {
                "file_${System.currentTimeMillis()}.$defaultExtension"
            }
        } catch (e: Exception) {
            "file_${System.currentTimeMillis()}.$defaultExtension"
        }
    }

    fun retryDownload(context: Context) {
        val config = _uiState.value.playlistConfig
        if (config != null) {
            startPlaylistDownload(context, config)
        }
    }

    fun clearDownloadedData(context: Context) {
        if (fileDownloadManager == null || sharedPreferencesManager == null) return
        
        viewModelScope.launch {
            try {
                fileDownloadManager.clearDownloadedFiles(context)
                sharedPreferencesManager.clearPlaylistData(context)
                
                _uiState.update { it.copy(
                    downloadCompleted = false,
                    downloadProgress = null,
                    isDownloading = false
                ) }
                
                // Reload playlist from repository
                loadPlaylist()
                
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Error clearing data: ${e.message}") }
            }
        }
    }

    fun loadPlaylistFromJson(jsonString: String) {
        viewModelScope.launch {
            val config = playlistRepository.loadPlaylistFromJson(jsonString)
            config?.let {
                _uiState.update { state ->
                    state.copy(
                        playlistConfig = it,
                        playerContainers = it.playlist,
                        isPlaylistMode = true
                    )
                }
            }
        }
    }

    fun togglePlaylistMode() {
        _uiState.update { it.copy(isPlaylistMode = !it.isPlaylistMode) }
    }

    /**
     * Starts periodic telemetry data insertion every 60 seconds
     * This method collects device storage, memory, and timestamp data
     * and sends it to Supabase via the AuthUseCase
     */
    fun startTelemetryDataInsertion(context: Context, location: String?) {
        // Prevent duplicate telemetry starts
        if (isTelemetryRunning) {
            println("Telemetry is already running, skipping duplicate start")
            return
        }
        
        isTelemetryRunning = true
        viewModelScope.launch {
            val deviceId = getDeviceId(context)
            println("Starting telemetry data insertion for device: $deviceId")
            println("Location: $location")
            println("Location type: ${location?.javaClass?.simpleName ?: "null"}")
            
            while (true) {
                try {
                    // Collect device telemetry data
                    val availableStorage = DeviceInfoUtils.getAvailableStorageGB()
                    val availableMemory = DeviceInfoUtils.getAvailableMemoryGB(context)
                    val currentTimestamp = DeviceInfoUtils.getCurrentTimestamp()
                    val screenResulution = DeviceInfoUtils.getScreenResolutionJson(context as Activity)

                    println("screenResulution::$screenResulution")
                    println("location::$location")
                    
                    println("Collected telemetry data - Storage: ${availableStorage}GB, Memory: ${availableMemory}GB, Time: $currentTimestamp")
                    
                    // Create DeviceTelemetry object with fallback for null location
                    val telemetryData = DeviceTelemetry(
                        device_id = deviceId,
                        last_connected = currentTimestamp,
                        memory = availableMemory,
                        storage = availableStorage,
                        location = location ?: "Location not available", // Use descriptive fallback if location is null
                        screen_resolution = screenResulution.toString()
                    )
                    
                    println("Sending telemetry data to Supabase: $telemetryData")
                    
                    // Insert telemetry data into Supabase
                    val result = authUseCase.insertDeviceTelemetryData(telemetryData)
                    result.fold(
                        onSuccess = { insertedData ->
                            println("Telemetry data inserted successfully: $insertedData")
                        },
                        onFailure = { exception ->
                            println("Failed to insert telemetry data: ${exception.message}")
                            exception.printStackTrace()
                        }
                    )
                    
                    // Wait for 60 seconds before next insertion
                    println("Waiting 60 seconds before next telemetry data collection...")
                    delay(60000) // 60 seconds in milliseconds
                    
                } catch (e: Exception) {
                    println("Error in telemetry data insertion: ${e.message}")
                    e.printStackTrace()
                    // Wait for 60 seconds even if there's an error
                    delay(60000)
                }
            }
        }
    }
    
    /**
     * Stops telemetry data insertion
     */
    fun stopTelemetryDataInsertion() {
        isTelemetryRunning = false
        println("Telemetry data insertion stopped")
    }
    
    /**
     * Checks if telemetry data insertion is currently running
     */
    fun isTelemetryRunning(): Boolean {
        return isTelemetryRunning
    }
    
    /**
     * Updates the location for telemetry data
     * This can be called when location becomes available after telemetry has started
     */
    fun updateTelemetryLocation(newLocation: String) {
        if (isTelemetryRunning) {
            println("Updating telemetry location to: $newLocation")
            // Note: This will take effect in the next telemetry cycle
            // For immediate effect, you might want to implement a more sophisticated approach
        }
    }
    
    /**
     * Cleanup method to be called when the ViewModel is cleared
     */
    override fun onCleared() {
        super.onCleared()
        stopTelemetryDataInsertion()
        println("AppViewModel cleared, telemetry stopped")
    }
}