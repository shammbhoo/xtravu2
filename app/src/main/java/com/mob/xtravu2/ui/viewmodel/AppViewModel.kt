package com.mob.xtravu2.ui.viewmodel

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaMetadataRetriever
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import com.mob.xtravu2.XtravuApplication
import com.mob.xtravu2.data.model.DeviceTelemetry
import com.mob.xtravu2.data.model.Devices
import com.mob.xtravu2.data.model.Otp
import com.mob.xtravu2.data.model.PlayerContainer
import com.mob.xtravu2.data.model.PlaylistConfig
import com.mob.xtravu2.data.model.PlaylistItem
import com.mob.xtravu2.data.model.ScheduleJsonConfig
import com.mob.xtravu2.data.model.ScreenCaptureInfo
import com.mob.xtravu2.data.model.ServerPlaylistConfig
import com.mob.xtravu2.data.model.UpdateInfo
import com.mob.xtravu2.data.repository.SupabaseRealTimeRepository
import com.mob.xtravu2.data.repository.SupabaseRepository
import com.mob.xtravu2.domain.usecase.AuthUseCase
import com.mob.xtravu2.ui.model.AppState
import com.mob.xtravu2.ui.model.Constants
import com.mob.xtravu2.ui.model.Constants.ACCESS_TOKEN
import com.mob.xtravu2.ui.model.Constants.EMAIL
import com.mob.xtravu2.ui.model.Constants.PASSWORD
import com.mob.xtravu2.ui.model.DownloadingStatus
import com.mob.xtravu2.ui.model.Screen
import com.mob.xtravu2.ui.model.ScreenCapture
import com.mob.xtravu2.utils.DeviceInfoUtils
import com.mob.xtravu2.utils.NetworkMonitor
import com.mob.xtravu2.utils.FileDownloadManager
import com.mob.xtravu2.utils.SharedPreferencesManager

import com.mob.xtravu2.utils.getScheduleJsonConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    private val authUseCase: AuthUseCase,
    private val supabaseRealTimeRepository: SupabaseRealTimeRepository,
    private val sharedPreferencesManager: SharedPreferencesManager? = null,
    private val fileDownloadManager: FileDownloadManager? = null,
    private val qrCodeGenerator: com.mob.xtravu2.utils.QRCodeGenerator
) : ViewModel() {
    // Network monitoring
    private var networkMonitor: NetworkMonitor? = null
    
    // Subscription state tracking
    private var isSubscribing = false
    private var lastDeviceId: String? = null
    
    private val _deviceState = MutableStateFlow<Devices?>(null)
    val deviceState: StateFlow<Devices?> = _deviceState


    private val _uiState = MutableStateFlow(AppState())
    val uiState: StateFlow<AppState> = _uiState
    
    private var isTelemetryRunning = false
    
    // Remote navigation state
    private var _remoteNavigationTriggered = MutableStateFlow(false)
    val remoteNavigationTriggered: StateFlow<Boolean> = _remoteNavigationTriggered
    
    // Remote navigation key type
    private var _remoteNavigationKeyType = MutableStateFlow<String?>(null)
    val remoteNavigationKeyType: StateFlow<String?> = _remoteNavigationKeyType
    
    // Track previous screen for smart back navigation
    private var _previousScreen = MutableStateFlow<Screen?>(null)
    val previousScreen: StateFlow<Screen?> = _previousScreen



    var otpChannelId: String = ""
    var apkVersionChannelId: String = ""
    var jsonScheduleChannelId: String = ""
    var playlistUpdateChannelId: String = ""
    var screenShotChannelId: String = ""


    val isOnline = supabaseRealTimeRepository.isOnline

    
    /**
     * Initialize NetworkMonitor for internet connectivity tracking
     */
    fun initializeNetworkMonitor(context: Context) {
        networkMonitor = NetworkMonitor(context)
        networkMonitor?.setOnConnectivityChangedListener { isConnected ->
            Log.d("AppViewModel", "Connectivity changed: $isConnected")
            _uiState.update { it.copy(isConnected = isConnected) }
            
            // If connectivity is restored, retry network operations
            if (isConnected) {
                Log.d("AppViewModel", "initializeNetworkMonitor Connectivity restored, retrying network operations")
                retryNetworkOperations(context)
            }
        }
        networkMonitor?.startMonitoring()
        Log.d("AppViewModel", "NetworkMonitor initialized and started. Initial connectivity: ${isInternetConnected()}")
        
        // Update initial connectivity state
        _uiState.update { it.copy(isConnected = isInternetConnected()) }
    }
    
    /**
     * Check if internet is connected
     */
    fun isInternetConnected(): Boolean {
        val connected = networkMonitor?.isConnected ?: false
        Log.d("AppViewModel", "isInternetConnected: $connected")
        return connected
    }
    
    /**
     * Stop network monitoring
     */
    fun stopNetworkMonitoring() {
        networkMonitor?.stopMonitoring()
        networkMonitor = null
        Log.d("AppViewModel", "NetworkMonitor stopped")
    }
    
    /**
     * Force check connectivity status (useful for debugging)
     */
    fun forceCheckConnectivity(): Boolean {
        val connected = isInternetConnected()
        Log.d("AppViewModel", "Force check connectivity: $connected")
        return connected
    }

    
    /**
     * Retry all network operations when connectivity is restored
     */
    fun retryNetworkOperations(context: Context) {
        viewModelScope.launch {
            if (uiState.value.screen== Screen.Player){
                try {
                    Log.d("AppViewModel", "🔄 Retrying network operations after connectivity restored")

                    // Small delay to ensure connectivity is stable
                    delay(1000)

                    // Retry login first and wait for completion
                    Log.d("AppViewModel", "🔄 Retrying login...")
                    startToLoginAgain(context)

                    // Wait for login to complete
                    delay(2000)

                    // Check if login was successful
                    if (!authUseCase.ensureValidSession()) {
                        Log.w("AppViewModel", "⚠️ Login failed, skipping subscription retry")
                        return@launch
                    }

                    // Get device ID for other operations
                    val deviceId = getDeviceId(context)
                    Log.d("AppViewModel", "🔄 Device ID for retry: $deviceId")

                    if (deviceId.isNotEmpty()) {
                        // Stop existing subscriptions first to avoid duplicates
                        Log.d("AppViewModel", "🔄 Stopping existing subscriptions...")
                       // stopDeviceSubscription()
                       // stopDeviceSubscriptionSchedule()
                      //  stopApkVersionSubscription()
                       // stopScreenCapturedSubscription()

                        // Small delay to ensure subscriptions are stopped
                        delay(1000)

                        // Retry playlist operations first
                        Log.d("AppViewModel", "🔄 Retrying playlist operations...")
                        getDeviceDataByDeviceId(context, deviceId)

                        // Small delay to ensure subscriptions are stopped
                        delay(1000)
                        getScheduleJsonPlaylist(context, deviceId)

                        // Small delay before starting subscriptions
                        delay(1000)
                        _uiState.update { it.copy(
                            actionSubscribeAllChannelReqId = System.currentTimeMillis()
                        ) }

                        // Start periodic login check
                        Log.d("AppViewModel", "🔄 Starting periodic login check...")
                        startPeriodicLoginSessionCheck(context)
                    } else {
                        Log.w("AppViewModel", "⚠️ Device ID is empty, skipping device-specific operations")
                    }

                    Log.d("AppViewModel", "✅ Network operations retry completed")
                } catch (e: Exception) {
                    Log.e("AppViewModel", "❌ Error retrying network operations: ${e.message}", e)
                }
            }

        }
    }



    init {
        checkAuthState()
        showSplashThenNavigate()

    }

    fun getDeviceId(context: Context): String {
        val deviceId=Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID)
        sharedPreferencesManager!!.saveDeviceId(context,deviceId)
        return deviceId

    }
    fun getOrganizationId(context: Context): String {
        val deviceId= sharedPreferencesManager!!.getOrganizationId(context)
        return deviceId!!
    }
    
    // SharedPreferences methods for settings
    fun getAutoLaunchSetting(context: Context): Boolean {
        return sharedPreferencesManager?.getAutoLaunchSetting(context) ?: true
    }
    
    fun saveAutoLaunchSetting(context: Context, isEnabled: Boolean) {
        sharedPreferencesManager?.saveAutoLaunchSetting(context, isEnabled)
    }
    
    fun getShowProgressBarSetting(context: Context): Boolean {
        return sharedPreferencesManager?.getShowProgressBarSetting(context) ?: true
    }
    
    fun saveShowProgressBarSetting(context: Context, isEnabled: Boolean) {
        sharedPreferencesManager?.saveShowProgressBarSetting(context, isEnabled)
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
    fun Bitmap.ensureSoftwareBitmap(): Bitmap {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && this.config == Bitmap.Config.HARDWARE) {
            // Copy to a mutable ARGB_8888 bitmap
            this.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            this
        }
    }

    /**
     * Checks if a bitmap is blank (all black or all white)
     */
    private fun isBitmapBlank(bitmap: Bitmap): Boolean {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
            return true
        }
        
        try {
            // Sample a few pixels from different areas to check if they're all the same color
            val width = bitmap.width
            val height = bitmap.height
            
            // Sample pixels from corners and center
            val samplePoints = listOf(
                0 to 0, // Top-left
                width - 1 to 0, // Top-right
                0 to height - 1, // Bottom-left
                width - 1 to height - 1, // Bottom-right
                width / 2 to height / 2 // Center
            )
            
            val colors = samplePoints.mapNotNull { (x, y) ->
                if (x < width && y < height) {
                    try {
                        bitmap.getPixel(x, y)
                    } catch (e: Exception) {
                        null
                    }
                } else null
            }
            
            if (colors.isEmpty()) return true
            
            // Check if all sampled pixels are the same color (indicating blank image)
            val firstColor = colors.first()
            val isAllSameColor = colors.all { it == firstColor }
            
            // Check if it's all black (0xFF000000) or all white (0xFFFFFFFF)
            val isAllBlack = firstColor == 0xFF000000.toInt()
            val isAllWhite = firstColor == 0xFFFFFFFF.toInt()
            
            return isAllSameColor && (isAllBlack || isAllWhite)
        } catch (e: Exception) {
            Log.w("AppViewModel", "Error checking if bitmap is blank: ${e.message}")
            return true // Assume blank if we can't check
        }
    }

    /**
     * Captures a screenshot that works with video content by using multiple approaches:
     * 1. First tries to capture using hardware-accelerated methods
     * 2. Falls back to video frame extraction using MediaMetadataRetriever
     * 3. Final fallback to traditional View.draw() method
     * 4. Handles ExoPlayer and VideoView content properly
     */
    private fun captureVideoAwareScreenshot(view: View): Bitmap {
        Log.d("AppViewModel", "Starting video-aware screenshot capture...")
        
        return try {
            // Method 1: Try hardware-accelerated capture first (works best with video content)
            Log.d("AppViewModel", "Attempting hardware-accelerated capture...")
            val hardwareResult = captureUsingHardwareAcceleration(view)
            Log.d("AppViewModel", "Hardware-accelerated capture successful")
            hardwareResult
        } catch (e: Exception) {
            Log.w("AppViewModel", "Hardware acceleration failed, trying video frame extraction: ${e.message}")
            try {
                // Method 2: Try video frame extraction
                Log.d("AppViewModel", "Attempting video frame extraction...")
                val videoResult = captureWithVideoFrameExtraction(view)
                Log.d("AppViewModel", "Video frame extraction successful")
                videoResult
            } catch (e2: Exception) {
                Log.w("AppViewModel", "Video frame extraction failed, falling back to View.draw(): ${e2.message}")
                // Method 3: Final fallback
                Log.d("AppViewModel", "Attempting View.draw() fallback...")
                val fallbackResult = captureUsingViewDraw(view)
                Log.d("AppViewModel", "View.draw() fallback successful")
                fallbackResult
            }
        }
    }

    /**
     * Captures screenshot using hardware acceleration - works best with video content
     */
    private fun captureUsingHardwareAcceleration(view: View): Bitmap {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        
        try {
            // Create a hardware-accelerated canvas
            val canvas = android.graphics.Canvas(bitmap)
            canvas.drawColor(android.graphics.Color.BLACK)
            
            // Enable hardware acceleration for the view temporarily
            val originalLayerType = view.layerType
            view.setLayerType(View.LAYER_TYPE_HARDWARE, null)
            
            // Force a layout pass to ensure content is rendered
            view.measure(
                View.MeasureSpec.makeMeasureSpec(view.width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(view.height, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, view.width, view.height)
            
            // Draw the view
            view.draw(canvas)
            
            // Restore original layer type
            view.setLayerType(originalLayerType, null)
            
            Log.d("AppViewModel", "Screenshot captured using hardware acceleration")
            return bitmap
        } catch (e: Exception) {
            // Restore original layer type if something went wrong
            try {
                view.setLayerType(View.LAYER_TYPE_HARDWARE, null)
            } catch (e2: Exception) {
                Log.w("AppViewModel", "Error restoring layer type: ${e2.message}")
            }
            throw e
        }
    }


    /**
     * Traditional screenshot method using View.draw() - works for non-hardware-accelerated content
     * This method handles hardware bitmaps by using a hardware-accelerated canvas
     */
    private fun captureUsingViewDraw(view: View): Bitmap {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        
        try {
            // Try hardware-accelerated approach first
            val canvas = android.graphics.Canvas(bitmap)
            canvas.drawColor(android.graphics.Color.BLACK)
            view.draw(canvas)
            Log.d("AppViewModel", "Screenshot captured using View.draw() with hardware canvas")
        } catch (e: Exception) {
            Log.w("AppViewModel", "Hardware canvas failed, trying software approach: ${e.message}")
            try {
                // Fallback: Create a software-compatible bitmap and try again
                val softwareBitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                val softwareCanvas = android.graphics.Canvas(softwareBitmap)
                softwareCanvas.drawColor(android.graphics.Color.BLACK)
                
                // Force software rendering by disabling hardware acceleration temporarily
                view.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                view.draw(softwareCanvas)
                view.setLayerType(View.LAYER_TYPE_HARDWARE, null) // Restore hardware acceleration
                
                Log.d("AppViewModel", "Screenshot captured using software rendering fallback")
                return softwareBitmap
            } catch (e2: Exception) {
                Log.w("AppViewModel", "Software rendering also failed, creating blank screenshot: ${e2.message}")
                // Final fallback: return a blank black bitmap
                val blankBitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                val blankCanvas = android.graphics.Canvas(blankBitmap)
                blankCanvas.drawColor(android.graphics.Color.BLACK)
                return blankBitmap
            }
        }
        
        return bitmap
    }

    /**
     * Alternative method that tries to capture video content by finding and extracting frames
     * from ExoPlayer instances within the view hierarchy
     */
    private fun captureWithVideoFrameExtraction(view: View): Bitmap {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        
        // Set background to black
        canvas.drawColor(android.graphics.Color.BLACK)
        
        try {
            // First try to get current video frame from ExoPlayer directly
            val currentVideoFrame = getCurrentVideoFrameFromExoPlayer(view)
            if (currentVideoFrame != null) {
                // Scale the frame to fit the canvas if needed
                val scaledFrame = if (currentVideoFrame.width != view.width || currentVideoFrame.height != view.height) {
                    Bitmap.createScaledBitmap(currentVideoFrame, view.width, view.height, true)
                } else {
                    currentVideoFrame
                }
                canvas.drawBitmap(scaledFrame, 0f, 0f, null)
                Log.d("AppViewModel", "Screenshot captured using current ExoPlayer frame")
                return bitmap
            }
            
            // Fallback: Try to find video sources and extract frames using MediaMetadataRetriever
            val videoFrames = findAndExtractVideoFrames(view)
            
            if (videoFrames.isNotEmpty() && videoFrames.any { it != null && !it.isRecycled }) {
                // If we found valid video frames, draw the first one
                val validFrame = videoFrames.firstOrNull { it != null && !it.isRecycled }
                if (validFrame != null) {
                    // Scale the frame to fit the canvas if needed
                    val scaledFrame = if (validFrame.width != view.width || validFrame.height != view.height) {
                        Bitmap.createScaledBitmap(validFrame, view.width, view.height, true)
                    } else {
                        validFrame
                    }
                    canvas.drawBitmap(scaledFrame, 0f, 0f, null)
                    Log.d("AppViewModel", "Screenshot captured using video frame extraction")
                } else {
                    throw Exception("No valid video frames found")
                }
            } else {
                throw Exception("No video frames found")
            }
        } catch (e: Exception) {
            Log.w("AppViewModel", "Video frame extraction failed: ${e.message}, trying direct view capture")
            // Try a different approach - capture the view directly with better error handling
            try {
                // Force a layout pass to ensure content is rendered
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(view.width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(view.height, View.MeasureSpec.EXACTLY)
                )
                view.layout(0, 0, view.width, view.height)
                
                // Try to draw with different layer types
                val originalLayerType = view.layerType
                try {
                    view.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                    view.draw(canvas)
                } catch (e2: Exception) {
                    Log.w("AppViewModel", "Software layer failed: ${e2.message}, trying hardware layer")
                    view.setLayerType(View.LAYER_TYPE_HARDWARE, null)
                    view.draw(canvas)
                } finally {
                    view.setLayerType(originalLayerType, null)
                }
                
                Log.d("AppViewModel", "Screenshot captured using direct view capture")
            } catch (e2: Exception) {
                Log.w("AppViewModel", "Direct view capture also failed: ${e2.message}, using blank screenshot")
                // If even direct capture fails, just return the black background
            }
        }
        
        return bitmap
    }

    /**
     * Tries to get the current video frame directly from ExoPlayer
     * This is more reliable than MediaMetadataRetriever for current playback
     */
    private fun getCurrentVideoFrameFromExoPlayer(view: View): Bitmap? {
        when (view) {
            is androidx.media3.ui.PlayerView -> {
                val player = view.player
                if (player is androidx.media3.exoplayer.ExoPlayer) {
                    try {
                        // Get current video URL and playback position
                        val currentMediaItem = player.currentMediaItem
                        if (currentMediaItem != null) {
                            val uri = currentMediaItem.mediaId ?: currentMediaItem.localConfiguration?.uri?.toString()
                            if (uri != null && (uri.startsWith("http") || uri.startsWith("file"))) {
                                val currentPosition = player.currentPosition
                                Log.d("AppViewModel", "Found ExoPlayer with current position: $currentPosition ms")
                                
                                // Use MediaMetadataRetriever to get frame at current position
                                val retriever = MediaMetadataRetriever()
                                retriever.setDataSource(uri)
                                
                                // Get frame at current playback time
                                val frame = retriever.getFrameAtTime(currentPosition * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                retriever.release()
                                
                                if (frame != null) {
                                    Log.d("AppViewModel", "Successfully extracted current video frame at position $currentPosition")
                                    return frame.ensureSoftwareBitmap()
                                }
                            }
                        }
                        return null
                    } catch (e: Exception) {
                        Log.w("AppViewModel", "Error getting ExoPlayer frame: ${e.message}")
                    }
                }
            }
            is ViewGroup -> {
                // Recursively search child views
                for (i in 0 until view.childCount) {
                    val frame = getCurrentVideoFrameFromExoPlayer(view.getChildAt(i))
                    if (frame != null) return frame
                }
            }
        }
        return null
    }

    /**
     * Uses MediaMetadataRetriever to extract video frames from video files
     * This is often more reliable than trying to capture from video players
     */
    private fun findAndExtractVideoFrames(view: View): List<Bitmap?> {
        val frames = mutableListOf<Bitmap?>()
        
        // Find video URLs in the view hierarchy
        val videoUrls = findVideoUrls(view).toMutableList()
        
        if (videoUrls.isEmpty()) {
            Log.d("AppViewModel", "No video URLs found, trying to get current playing video from ExoPlayer")
            // Try to get current playing video from ExoPlayer instances
            val currentVideoUrl = getCurrentPlayingVideoUrl(view)
            if (currentVideoUrl != null) {
                videoUrls.add(currentVideoUrl)
            }
        }
        
        videoUrls.forEach { url ->
            try {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(url)
                
                // Try to get frame at current playback time first, then fallback to beginning
                var frame = retriever.getFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) // Current time
                if (frame == null) {
                    // Fallback to beginning of video
                    frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                
                if (frame != null) {
                    Log.d("AppViewModel", "Successfully extracted video frame from: $url")
                    // Convert hardware bitmap to software-compatible format
                    val softwareFrame = frame.ensureSoftwareBitmap()
                    frames.add(softwareFrame)
                } else {
                    Log.w("AppViewModel", "Failed to extract frame from video: $url")
                }
                
                retriever.release()
            } catch (e: Exception) {
                Log.w("AppViewModel", "Error extracting video frame from $url: ${e.message}")
            }
        }
        
        return frames
    }

    /**
     * Gets the current playing video URL from ExoPlayer instances
     */
    private fun getCurrentPlayingVideoUrl(view: View): String? {
        when (view) {
            is androidx.media3.ui.PlayerView -> {
                val player = view.player
                if (player is androidx.media3.exoplayer.ExoPlayer) {
                    try {
                        val currentMediaItem = player.currentMediaItem
                        if (currentMediaItem != null) {
                            // Try to get the URI from the media item
                            val uri = currentMediaItem.mediaId ?: currentMediaItem.localConfiguration?.uri?.toString()
                            if (uri != null && (uri.startsWith("http") || uri.startsWith("file"))) {
                                Log.d("AppViewModel", "Found current playing video URL: $uri")
                                return uri
                            }
                        }
                    } catch (e: Exception) {
                        Log.w("AppViewModel", "Error getting current video URL: ${e.message}")
                    }
                }
            }
            is ViewGroup -> {
                // Recursively search child views
                for (i in 0 until view.childCount) {
                    val url = getCurrentPlayingVideoUrl(view.getChildAt(i))
                    if (url != null) return url
                }
            }
        }
        return null
    }

    /**
     * Recursively searches the view hierarchy for video URLs
     */
    private fun findVideoUrls(view: View): List<String> {
        val urls = mutableListOf<String>()
        
        when (view) {
            is androidx.media3.ui.PlayerView -> {
                val player = view.player
                if (player is androidx.media3.exoplayer.ExoPlayer) {
                    try {
                        val currentMediaItem = player.currentMediaItem
                        if (currentMediaItem != null) {
                            // Try to get the URI from the media item
                            val uri = currentMediaItem.mediaId ?: currentMediaItem.localConfiguration?.uri?.toString()
                            if (uri != null && (uri.startsWith("http") || uri.startsWith("file"))) {
                                urls.add(uri)
                                Log.d("AppViewModel", "Found ExoPlayer video URL: $uri")
                            }
                        }
                    } catch (e: Exception) {
                        Log.w("AppViewModel", "Error getting ExoPlayer URL: ${e.message}")
                    }
                }
            }
            is android.widget.VideoView -> {
                try {
                    // VideoView doesn't have a direct videoPath property, we need to check differently
                    // For now, we'll skip VideoView URL extraction as it's complex
                    Log.d("AppViewModel", "Found VideoView but skipping URL extraction (not directly accessible)")
                } catch (e: Exception) {
                    Log.w("AppViewModel", "Error getting VideoView URL: ${e.message}")
                }
            }
            is ViewGroup -> {
                // Recursively search child views
                for (i in 0 until view.childCount) {
                    urls.addAll(findVideoUrls(view.getChildAt(i)))
                }
            }
        }
        
        return urls
    }

    /**
     * Recursively searches the view hierarchy for ExoPlayer instances and extracts video frames
     */
    private fun findAndExtractExoPlayerFrames(view: View): List<Bitmap?> {
        val frames = mutableListOf<Bitmap?>()
        
        when (view) {
            is androidx.media3.ui.PlayerView -> {
                // Try to extract frame from ExoPlayer
                val player = view.player
                if (player is androidx.media3.exoplayer.ExoPlayer) {
                    try {
                        // This is a simplified approach - in practice, you might need to use
                        // VideoFrameMetadataListener or other ExoPlayer APIs to get actual video frames
                        Log.d("AppViewModel", "Found ExoPlayer, attempting frame extraction")
                        // For now, we'll just draw the PlayerView normally
                        frames.add(null) // Placeholder - actual implementation would extract frame
                    } catch (e: Exception) {
                        Log.w("AppViewModel", "Failed to extract ExoPlayer frame: ${e.message}")
                    }
                }
            }
            is android.widget.VideoView -> {
                // For VideoView, we can try to get the current frame
                try {
                    Log.d("AppViewModel", "Found VideoView, attempting frame extraction")
                    // VideoView doesn't provide direct frame access, so we'll draw it normally
                    frames.add(null) // Placeholder
                } catch (e: Exception) {
                    Log.w("AppViewModel", "Failed to extract VideoView frame: ${e.message}")
                }
            }
            is ViewGroup -> {
                // Recursively search child views
                for (i in 0 until view.childCount) {
                    frames.addAll(findAndExtractExoPlayerFrames(view.getChildAt(i)))
                }
            }
        }
        
        return frames
    }
    fun captureScreenBase(activity: Activity): Bitmap {
        val rootView = activity.window.decorView.rootView
        val bitmap = Bitmap.createBitmap(
            rootView.width,
            rootView.height,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        rootView.draw(canvas)
        return bitmap
    }

/*    fun uploadScreenShotFile( organizationId: String,
                              deviceId: String,
                              bucket: String,
                              view: View) {
         viewModelScope.launch {
            try {
                if (!isInternetConnected()) {
                    Log.w("AppViewModel", "Otp internet connection available, skipping login attempt")
                    _uiState.update { it.copy(error = "Otp No internet connection. Please check your network and try again.") }
                    return@launch
                }

                // Take screenshot using a method that works with video content
                Log.d("AppViewModel", "Starting screenshot capture - view dimensions: ${view.width}x${view.height}")

                // Add a small delay to ensure UI is fully rendered before capturing
                delay(100) // 100ms delay to ensure video frames are rendered
                
                val bitmap = captureUsingViewDraw(view)

                // Validate the bitmap before proceeding
                if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
                    Log.e("AppViewModel", "Screenshot capture failed - invalid bitmap")
                    return@launch
                }
                
                // Check if bitmap is blank (all black or all white)
                if (isBitmapBlank(bitmap)) {
                    Log.w("AppViewModel", "Screenshot appears to be blank, retrying with different method...")
                    // Try a different capture method
                    val retryBitmap = captureUsingViewDraw(view)
                    if (!isBitmapBlank(retryBitmap)) {
                        Log.d("AppViewModel", "Retry successful - using fallback method")
                        return@launch // Use the retry bitmap
                    }
                }
                
                Log.d("AppViewModel", "Screenshot captured successfully - bitmap dimensions: ${bitmap.width}x${bitmap.height}, config: ${bitmap.config}")

                // ✅ Ensure software-compatible bitmap before compress
                val safeBitmap = bitmap.ensureSoftwareBitmap()
                
                // Additional validation
                if (safeBitmap == null || safeBitmap.isRecycled) {
                    Log.e("AppViewModel", "Screenshot processing failed - invalid safe bitmap")
                    return@launch
                }

                // Convert to byte array
                val outputStream = ByteArrayOutputStream()
                safeBitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
                val byteArray = outputStream.toByteArray()
                
                // Validate byte array
                if (byteArray.isEmpty()) {
                    Log.e("AppViewModel", "Screenshot compression failed - empty byte array")
                    return@launch
                }
                
                Log.d("AppViewModel", "Screenshot processed successfully - size: ${byteArray.size} bytes")

                // Build upload path
                val fileName = "screenshot_${System.currentTimeMillis()}.png"
                val path = "$organizationId/$deviceId/$fileName"
                Log.d("AppViewModel", "Uploading screenshot to path: $path")

                val result = authUseCase.uploadFile(bucket, path, byteArray)
                result.fold(
                    onSuccess = { result ->
                        Log.d("AppViewModel", "🎉 Screenshot uploaded successfully!")
                        Log.d("AppViewModel", "🎉 Upload result: $result")
                    },
                    onFailure = { exception ->
                        exception.printStackTrace()
                        Log.e("AppViewModel", "Failed to upload screenshot: ${exception.message}", exception)
                    }
                )
            }
            catch (e: Exception){
                e.printStackTrace()
            }
        }
    }*/
fun uploadScreenShotFileBitmap( organizationId: String,
                          deviceId: String,
                          bucket: String,
                          bitmap: Bitmap) {
    viewModelScope.launch {
        try {
            if (!isInternetConnected()) {
                Log.w("AppViewModel", "Otp internet connection available, skipping login attempt")
                _uiState.update { it.copy(error = "Otp No internet connection. Please check your network and try again.") }
                return@launch
            }

            if (bitmap != null) {
                // save or upload bitmap
                // example: saveBitmapToPictures(activity, bitmap)


                // ✅ Ensure software-compatible bitmap before compress
                val safeBitmap = bitmap.ensureSoftwareBitmap()

                // Additional validation
                if (safeBitmap == null || safeBitmap.isRecycled) {
                    Log.e("AppViewModel", "Screenshot processing failed - invalid safe bitmap")
                    return@launch
                }

                // Convert to byte array
                val outputStream = ByteArrayOutputStream()
                safeBitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
                val byteArray = outputStream.toByteArray()

                // Validate byte array
                if (byteArray.isEmpty()) {
                    Log.e("AppViewModel", "Screenshot compression failed - empty byte array")
                    return@launch
                }

                Log.d("AppViewModel", "Screenshot processed successfully - size: ${byteArray.size} bytes")

                // Build upload path
                val fileName = "screenshot_${System.currentTimeMillis()}.png"
                val path = "$organizationId/$deviceId/$fileName"
                Log.d("AppViewModel", "Uploading screenshot to path: $path")

                val result = authUseCase.uploadFile(bucket, path, byteArray)
                result.fold(
                    onSuccess = { result ->
                        Log.d("AppViewModel", "🎉 Screenshot uploaded successfully!")
                        Log.d("AppViewModel", "🎉 Upload result: $result")
                    },
                    onFailure = { exception ->
                        exception.printStackTrace()
                        Log.e("AppViewModel", "Failed to upload screenshot: ${exception.message}", exception)
                    }
                )

            }
            else{
                println("capturing screen shots issue..")
            }

        }
        catch (e: Exception){
            e.printStackTrace()
        }
    }
}

/*    fun uploadScreenShotFile( organizationId: String,
                              deviceId: String,
                              bucket: String,
                              activity: Activity) {
        viewModelScope.launch {
            try {
                if (!isInternetConnected()) {
                    Log.w("AppViewModel", "Otp internet connection available, skipping login attempt")
                    _uiState.update { it.copy(error = "Otp No internet connection. Please check your network and try again.") }
                    return@launch
                }
                val bitmap = captureComposeRoot(activity)
                if (bitmap != null) {
                    // save or upload bitmap
                    // example: saveBitmapToPictures(activity, bitmap)


                    // ✅ Ensure software-compatible bitmap before compress
                    val safeBitmap = bitmap.ensureSoftwareBitmap()

                    // Additional validation
                    if (safeBitmap == null || safeBitmap.isRecycled) {
                        Log.e("AppViewModel", "Screenshot processing failed - invalid safe bitmap")
                        return@launch
                    }

                    // Convert to byte array
                    val outputStream = ByteArrayOutputStream()
                    safeBitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
                    val byteArray = outputStream.toByteArray()

                    // Validate byte array
                    if (byteArray.isEmpty()) {
                        Log.e("AppViewModel", "Screenshot compression failed - empty byte array")
                        return@launch
                    }

                    Log.d("AppViewModel", "Screenshot processed successfully - size: ${byteArray.size} bytes")

                    // Build upload path
                    val fileName = "screenshot_${System.currentTimeMillis()}.png"
                    val path = "$organizationId/$deviceId/$fileName"
                    Log.d("AppViewModel", "Uploading screenshot to path: $path")

                    val result = authUseCase.uploadFile(bucket, path, byteArray)
                    result.fold(
                        onSuccess = { result ->
                            Log.d("AppViewModel", "🎉 Screenshot uploaded successfully!")
                            Log.d("AppViewModel", "🎉 Upload result: $result")
                        },
                        onFailure = { exception ->
                            exception.printStackTrace()
                            Log.e("AppViewModel", "Failed to upload screenshot: ${exception.message}", exception)
                        }
                    )

                }
                else{
                    println("capturing screen shots issue..")
                }

              }
            catch (e: Exception){
                e.printStackTrace()
            }
        }
    }*/
    fun getAlreadyPairedOtpData(context:Context,deviceId: String){
        viewModelScope.launch {
            try {
                if (!isInternetConnected()) {
                    Log.w("AppViewModel", "Otp internet connection available, skipping login attempt")
                    _uiState.update { it.copy(error = "Otp No internet connection. Please check your network and try again.") }
                    return@launch
                }

                val result = authUseCase.getOtpData(deviceId)

                result.fold(
                    onSuccess = { updatedDevice ->
                        if (updatedDevice != null) {
                            println("🎉 Device paired successfully!")
                            println("📧 Device email: '${updatedDevice.device_email}'")
                            println("🔑 Device password: '${updatedDevice.device_password}'")
                            println("📏 Email length: ${updatedDevice.device_email?.length}")
                            println("📏 Password length: ${updatedDevice.device_password?.length}")
                            println("❓ Email is blank: ${updatedDevice.device_email.isNullOrBlank()}")
                            println("❓ Password is blank: ${updatedDevice.device_password.isNullOrBlank()}")

                            // Validate credentials before attempting sign in
                            if (!updatedDevice.device_email.isNullOrBlank() && !updatedDevice.device_password.isNullOrBlank()) {
                                // Enhanced credential cleaning
                                val cleanedEmail = updatedDevice.device_email
                                    .replace(Regex("^\"|\"$"), "") // Remove surrounding quotes
                                    .replace(Regex("^\\s+|\\s+$"), "") // Trim whitespace
                                    .trim()

                                val cleanedPassword = updatedDevice.device_password
                                    .replace(Regex("^\"|\"$"), "") // Remove surrounding quotes
                                    .replace(Regex("^\\s+|\\s+$"), "") // Trim whitespace
                                    .trim()

                                println("🧹 Cleaned email: '$cleanedEmail' (length: ${cleanedEmail.length})")
                                println("🧹 Cleaned password: '$cleanedPassword' (length: ${cleanedPassword.length})")

                                // Additional validation
                                if (cleanedEmail.isNotEmpty() && cleanedPassword.isNotEmpty() &&
                                    android.util.Patterns.EMAIL_ADDRESS.matcher(cleanedEmail).matches()) {
                                    _uiState.update { it.copy(
                                        isOtpSubscriptionActive = false,
                                        isPlaylistSubscriptionActive = false,
                                        isScheduleSubscriptionActive = false) }
                                    println("🚀 Starting authentication with cleaned credentials...")


                                    signIn(context, cleanedEmail, cleanedPassword)
                                    goToPlayerScreen()
                                } else {
                                    println("❌ Invalid credentials after cleaning")
                                    _uiState.update { it.copy(
                                        error = "Invalid device credentials format",
                                        isOtpSubscriptionActive = false,
                                        isPlaylistSubscriptionActive = false,
                                        isScheduleSubscriptionActive = false
                                    ) }
                                }
                            } else {
                                println("❌ Error: Device credentials are null or empty")
                                _uiState.update { it.copy(
                                    error = "Device credentials not available",
                                    isAuthenticated = false,
                                    isOtpSubscriptionActive = false,
                                    isPlaylistSubscriptionActive = false,
                                    isScheduleSubscriptionActive = false
                                ) }
                            }

                        } else {
                            Log.w("AppViewModel", "Otp data is null ")
                        }
                    },
                    onFailure = { exception ->
                        Log.e("AppViewModel", "Failed to get Otp data: ${exception.message}", exception)
                        println("Error getting Otp data: ${exception.message}")
                    }
                )
            } catch (e: Exception) {
                Log.e("AppViewModel", "Exception in Otp: ${e.message}", e)
                e.printStackTrace()
            }
        }
    }
    fun generateDeviceOtp(context: Context,deviceId: String, useSimpleFormat: Boolean = true){
        viewModelScope.launch{
            // Set loading state
            _uiState.update { it.copy(isGeneratingOtp = true) }
            
            val response=authUseCase.generateToOtp(deviceId)
            println("Otp Data::$response")
            
            // Parse the JSON response and extract the OTP
            response?.let { jsonString ->
                try {
                    val jsonObject = JSONObject(jsonString)
                    val success = jsonObject.optBoolean("success", false)
                    val message = jsonObject.optString("message", "")
                    if (success) {
                        val otp = jsonObject.optInt("otp", 0)
                        println("Parsed OTP: $otp, Message: $message")

                      //  {"success" : false, "message" : "Device already paired"}
                        
                        // Generate QR code for the OTP based on format preference
                        val qrCodeBitmap = if (useSimpleFormat) {
                            qrCodeGenerator.generateSimpleOTPQRCode(otp.toString(), 512, 512)
                        } else {
                            qrCodeGenerator.generateOTPQRCode(otp.toString(), deviceId, 512, 512)
                        }
                        println("QR Code generated: ${if (qrCodeBitmap != null) "Success" else "Failed"}")
                        
                        // Update the UI state with the OTP and QR code
                        _uiState.update {
                            it.copy(
                                deviceOtp = otp.toString(), 
                                isGeneratingOtp = false,
                                qrCodeBitmap = qrCodeBitmap
                            )
                        }
                    } else {

                        if (message.toString() == "Device already paired"){
                            println("Message: $message ")
                            getAlreadyPairedOtpData(context,deviceId)
                        }
                        else{
                            _uiState.update { it.copy(
                                isGeneratingOtp = false,
                                qrCodeBitmap = null
                            ) }
                        }
                        // Handle failure case

                    }
                } catch (e: Exception) {
                    println("Error parsing OTP response: ${e.message}")
                    _uiState.update { it.copy(
                        isGeneratingOtp = false,
                        qrCodeBitmap = null
                    ) }
                }
            } ?: run {
                // Handle null response
                _uiState.update { it.copy(
                    isGeneratingOtp = false,
                    qrCodeBitmap = null
                ) }
            }
        }
    }

    fun subscribeToDeviceChanges(context: Context,deviceId: String){
        viewModelScope.launch{
            try {
                println("Starting subscription to device changes for: $deviceId")

                if (!isInternetConnected()) {
                    Log.w("AppViewModel", "No internet connection available, skipping login attempt")
                    _uiState.update { it.copy(error = "No internet connection. Please check your network and try again.") }
                    return@launch
                }
                // Set subscription as active
                _uiState.update {
                    it.copy(isOtpSubscriptionActive = true)
                }
                otpChannelId="otp_device_$deviceId"
                supabaseRealTimeRepository.subscribeToTable<Otp>(
                    channelId = otpChannelId,
                    table = "otp",
                    filter = "device_id=eq.$deviceId"
                ).collect { updatedDevice ->
                    println("otp_device_Received device update: $updatedDevice")

                    // Generate QR code for the updated OTP with better text recognition
                    val qrCodeBitmap = qrCodeGenerator.generateSimpleOTPQRCode(updatedDevice.otp.toString(), 512, 512)
                    println("QR Code updated from subscription: ${if (qrCodeBitmap != null) "Success" else "Failed"}")

                    // Filter for our specific device in the app layer
                    _uiState.update { it.copy(
                        deviceOtp = updatedDevice.otp.toString(),
                        qrCodeBitmap = qrCodeBitmap,
                        // You can add more device-related state updates here
                    ) }

                    // Check if device is paired and navigate accordingly
                    if (updatedDevice.is_pair) {
                        // Device is paired, you can navigate or show success state
                        println("🎉 Device paired successfully!")
                        println("📧 Device email: '${updatedDevice.device_email}'")
                        println("🔑 Device password: '${updatedDevice.device_password}'")
                        println("📏 Email length: ${updatedDevice.device_email?.length}")
                        println("📏 Password length: ${updatedDevice.device_password?.length}")
                        println("❓ Email is blank: ${updatedDevice.device_email.isNullOrBlank()}")
                        println("❓ Password is blank: ${updatedDevice.device_password.isNullOrBlank()}")

                        // Validate credentials before attempting sign in
                        if (!updatedDevice.device_email.isNullOrBlank() && !updatedDevice.device_password.isNullOrBlank()) {
                            // Enhanced credential cleaning
                            val cleanedEmail = updatedDevice.device_email
                                .replace(Regex("^\"|\"$"), "") // Remove surrounding quotes
                                .replace(Regex("^\\s+|\\s+$"), "") // Trim whitespace
                                .trim()

                            val cleanedPassword = updatedDevice.device_password
                                .replace(Regex("^\"|\"$"), "") // Remove surrounding quotes
                                .replace(Regex("^\\s+|\\s+$"), "") // Trim whitespace
                                .trim()

                            println("🧹 Cleaned email: '$cleanedEmail' (length: ${cleanedEmail.length})")
                            println("🧹 Cleaned password: '$cleanedPassword' (length: ${cleanedPassword.length})")

                            // Additional validation
                            if (cleanedEmail.isNotEmpty() && cleanedPassword.isNotEmpty() &&
                                android.util.Patterns.EMAIL_ADDRESS.matcher(cleanedEmail).matches()) {

                                _uiState.update { it.copy(
                                    isOtpSubscriptionActive = false,
                                    isPlaylistSubscriptionActive = false,
                                    isScheduleSubscriptionActive = false) }
                                println("🚀 Starting authentication with cleaned credentials...")

                                // Add a small delay to ensure UI state is updated before authentication
                                kotlinx.coroutines.delay(100)

                                signIn(context, cleanedEmail, cleanedPassword)
                                goToPlayerScreen()
                            } else {
                                println("❌ Invalid credentials after cleaning")
                                _uiState.update { it.copy(
                                    error = "Invalid device credentials format",
                                    isOtpSubscriptionActive = false,
                                    isPlaylistSubscriptionActive = false,
                                    isScheduleSubscriptionActive = false
                                ) }
                            }
                        } else {
                            println("❌ Error: Device credentials are null or empty")
                            _uiState.update { it.copy(
                                error = "Device credentials not available",
                                isAuthenticated = false,
                                isOtpSubscriptionActive = false,
                                isPlaylistSubscriptionActive = false,
                                isScheduleSubscriptionActive = false
                            ) }
                        }
                    } else {
                        _uiState.update { it.copy(
                            isAuthenticated = false,
                            isOtpSubscriptionActive = false,
                            isPlaylistSubscriptionActive = false,
                            isScheduleSubscriptionActive = false) }
                        // Device is unpaired, stop telemetry
                        println("Device unpaired, stopping telemetry")
                        stopTelemetryDataInsertion()
                    }
                }
            } catch (e: Exception) {

                // Check if this is a cancellation exception (expected when restarting subscriptions)
                if (e is kotlinx.coroutines.CancellationException) {
                    Log.d("AppViewModel", "Subscription cancelled (expected during restart): ${e.message}")
                    return@launch // Don't treat cancellation as an error
                }

                println("Error subscribing to otp changes: ${e.message}")
                Log.e("AppViewModel", "Error subscribing to otp changes: ${e.message}", e)
                e.printStackTrace()

                // Set subscription as inactive on error
                _uiState.update { it.copy(isOtpSubscriptionActive = false) }

                // Log specific error details for debugging
                when (e) {
                    is java.net.SocketTimeoutException -> Log.e("AppViewModel", "Network timeout error")
                    is java.net.UnknownHostException -> Log.e("AppViewModel", "Network connection error")
                    is io.github.jan.supabase.exceptions.RestException -> Log.e("AppViewModel", "Supabase REST API error: ${e.message}")
                    else -> Log.e("AppViewModel", "Unknown error type: ${e.javaClass.simpleName}")
                }

                // Attempt to reconnect after a delay
                delay(5000) // Wait 5 seconds before retrying
                Log.d("AppViewModel", "Attempting to reconnect to subscription...")
                subscribeToDeviceChanges(context, deviceId)

            }
        }
    }



    private var screenCapturedSubscriptionJob: Job? = null
    fun subscribeToScreenShotCaptured(context: Context){
        screenCapturedSubscriptionJob?.cancel()
        screenCapturedSubscriptionJob=viewModelScope.launch{
            try {

                if (!isInternetConnected()) {
                    Log.w("AppViewModel", "No internet connection available, skipping login attempt")
                    _uiState.update { it.copy(error = "No internet connection. Please check your network and try again.") }
                    return@launch
                }

                // Set subscription as active
                _uiState.update {
                    it.copy(isScreenCaptureSubscriptionActive = true)
                }


                val deviceId=getDeviceId(context)

                screenShotChannelId="realtime:public:device_screenshot_$deviceId"
                val table="device_screenshot"
                supabaseRealTimeRepository.subscribeToTable<ScreenCaptureInfo>(
                    channelId = screenShotChannelId,
                    table = table,
                    filter = "device_id=eq.$deviceId"
                ).collect {  screenCaptureInfo ->
                    println("subscribeToApkVersionChanges Received update: $screenCaptureInfo")
                    // Filter for our specific device in the app layer
                    if (screenCaptureInfo!==null) {

                        _uiState.update {
                            it.copy(
                                actionReq = screenCaptureInfo.action,
                                actionReqId = System.currentTimeMillis()
                            )
                        }
                    }
                }

            } catch (e: Exception) {

                // Check if this is a cancellation exception (expected when restarting subscriptions)
                if (e is kotlinx.coroutines.CancellationException) {
                    Log.d("AppViewModel", "Subscription cancelled  Apk version (expected during restart): ${e.message}")
                    return@launch // Don't treat cancellation as an error
                }

                println("Apk version Error subscribing to otp changes: ${e.message}")
                Log.e("AppViewModel", "Apk version Error subscribing to otp changes: ${e.message}", e)
                e.printStackTrace()

                // Set subscription as inactive on error
                _uiState.update { it.copy(isScreenCaptureSubscriptionActive = false) }

                // Log specific error details for debugging
                when (e) {
                    is java.net.SocketTimeoutException -> Log.e("AppViewModel", "Apk version Network timeout error")
                    is java.net.UnknownHostException -> Log.e("AppViewModel", "Apk version Network connection error")
                    is io.github.jan.supabase.exceptions.RestException -> Log.e("AppViewModel", "Apk version Supabase REST API error: ${e.message}")
                    else -> Log.e("AppViewModel", "Apk version Unknown error type: ${e.javaClass.simpleName}")
                }

                // Attempt to reconnect after a delay
                delay(5000) // Wait 5 seconds before retrying
                Log.d("AppViewModel", "Apk version Attempting to reconnect to subscription...")
                subscribeToApkVersionChanges(context)

            }
        }
    }




    private var apkVersionSubscriptionJob: Job? = null
    fun subscribeToApkVersionChanges(context: Context){
        apkVersionSubscriptionJob?.cancel()
        apkVersionSubscriptionJob=viewModelScope.launch{
            try {

                if (!isInternetConnected()) {
                    Log.w("AppViewModel", "No internet connection available, skipping login attempt")
                    _uiState.update { it.copy(error = "No internet connection. Please check your network and try again.") }
                    return@launch
                }

                // Set subscription as active
                _uiState.update {
                    it.copy(isApkVersionSubscriptionActive = true)
                }


                val deviceId=getDeviceId(context)



                apkVersionChannelId="realtime:public:apk_version_$deviceId"
                val table="apk_version"

                println("subscribeToApkVersionChanges : $apkVersionChannelId")

                supabaseRealTimeRepository.subscribeToTable<UpdateInfo>(
                    channelId = apkVersionChannelId,
                    table = table,
                    filter = "id=eq.1"
                ).collect {   updateInfo ->
                    println("subscribeToApkVersionChanges Received update: $updateInfo")


                    // Filter for our specific device in the app layer
                    _uiState.update { it.copy(
                        updateInfo = updateInfo,
                        // You can add more device-related state updates here
                    ) }
                }

            } catch (e: Exception) {

                // Check if this is a cancellation exception (expected when restarting subscriptions)
                if (e is kotlinx.coroutines.CancellationException) {
                    Log.d("AppViewModel", "Subscription cancelled  Apk version (expected during restart): ${e.message}")
                    return@launch // Don't treat cancellation as an error
                }

                println("Apk version Error subscribing to otp changes: ${e.message}")
                Log.e("AppViewModel", "Apk version Error subscribing to otp changes: ${e.message}", e)
                e.printStackTrace()

                // Set subscription as inactive on error
                _uiState.update { it.copy(isApkVersionSubscriptionActive = false) }

                // Log specific error details for debugging
                when (e) {
                    is java.net.SocketTimeoutException -> Log.e("AppViewModel", "Apk version Network timeout error")
                    is java.net.UnknownHostException -> Log.e("AppViewModel", "Apk version Network connection error")
                    is io.github.jan.supabase.exceptions.RestException -> Log.e("AppViewModel", "Apk version Supabase REST API error: ${e.message}")
                    else -> Log.e("AppViewModel", "Apk version Unknown error type: ${e.javaClass.simpleName}")
                }

                // Attempt to reconnect after a delay
                delay(5000) // Wait 5 seconds before retrying
                Log.d("AppViewModel", "Apk version Attempting to reconnect to subscription...")
                subscribeToApkVersionChanges(context)

            }
        }
    }

    fun updatePlaylistDownloadingStatus(context: Context, status: String) {
        // Cancel any existing subscription first
        viewModelScope.launch {
            try
            {
                val deviceId=sharedPreferencesManager!!.getDeviceId(context)
                println("updatePlaylistDownloadingStatus deviceId: $deviceId")
                if (!isInternetConnected()) {
                    Log.w("AppViewModel", "No internet connection available, skipping login attempt")
                    _uiState.update { it.copy(error = "No internet connection. Please check your network and try again.") }
                    return@launch
                }
                // Ensure valid session before subscribing
                if (!authUseCase.ensureValidSession()) {
                    val email = sharedPreferencesManager?.getStringData(context, EMAIL)
                    val password = sharedPreferencesManager?.getStringData(context, PASSWORD)
                    if (!email.isNullOrBlank() && !password.isNullOrBlank()) {
                        getRefreshAccessToke(context, email, password)
                    } else {
                        Log.e("AppViewModel", "No stored credentials found for refresh")
                        _uiState.update { it.copy(error = "No stored credentials found. Please sign in again.") }
                        return@launch
                    }
                }

              val result = authUseCase.updatePlaylistDownloadingStatus(status, deviceId!!)
              result.fold(onSuccess = { onSuccess ->
                    Log.d("AppViewmodel","updatePlaylistDownloadStatus updated ::$status")
                }, onFailure = { onFailure ->
                    onFailure.printStackTrace()
                    Log.d("AppViewModel","updatePlaylistDownloadStatus::${onFailure.message}")
                })
            }
            catch (e: Exception){
                e.printStackTrace()
        }

        }
    }

    fun updateScheduleDownloadingStatus(context: Context,status: String){
        viewModelScope.launch {
            try {
            val deviceId=sharedPreferencesManager!!.getDeviceId(context)
            println("updateScheduleDownloadingStatus deviceId: $deviceId")
                if (!isInternetConnected()) {
                    Log.w("AppViewModel", "No internet connection available, skipping login attempt")
                    _uiState.update { it.copy(error = "No internet connection. Please check your network and try again.") }
                    return@launch
                }
            // Ensure valid session before subscribing
            if (!authUseCase.ensureValidSession()) {
                val email = sharedPreferencesManager?.getStringData(context, EMAIL)
                val password = sharedPreferencesManager?.getStringData(context, PASSWORD)
                if (!email.isNullOrBlank() && !password.isNullOrBlank()) {
                    getRefreshAccessToke(context, email, password)
                } else {
                    Log.e("AppViewModel", "No stored credentials found for refresh")
                    _uiState.update { it.copy(error = "No stored credentials found. Please sign in again.") }
                    return@launch
                }
            }
            val result=authUseCase.updateScheduleDownloadingStatus(status,deviceId!!)
            result.fold(onSuccess = {onSuccess->
                Log.d("AppViewmodel","updateScheduleDownloadingStatus updated ::$status")
            },
                onFailure = {onFailure->
                    onFailure.printStackTrace()
                    Log.d("AppViewModel","updateScheduleDownloadingStatus::${onFailure.message}")
                })
        }
        catch (e: Exception){
            e.printStackTrace()
        }
      }
    }


    fun parseUpdateDeviceIngfo(context:Context,updatedDevice: Devices){
        println("Received Device update: $updatedDevice")
        Log.d("AppViewModel", "COLLECT: Received playlist update: $updatedDevice")

        // Validate the received device data
        if (updatedDevice == null) {
            Log.w("AppViewModel", "COLLECT: Received null device data, skipping")
            return
        }

        // Update UI state with device information
        _uiState.update { it.copy(
            playlistId = updatedDevice.playlist_id?.toString() ?: "",
            playlist_update_timestamp = updatedDevice.playlist_update_timestamp?.toString() ?: ""
        ) }

        // Check if device is paired and navigate accordingly
        if (updatedDevice.pair!=null && updatedDevice.pair!!) {
            Log.d("AppViewModel", "COLLECT: Device is paired, playlist_id: ${updatedDevice.playlist_id}")

            // Check if playlist has been updated by comparing timestamps
            val newTimestamp = updatedDevice.playlist_update_timestamp?.toString() ?: ""
            val storedTimestamp = sharedPreferencesManager?.getStringData(context, "playlist_update_timestamp") ?: ""

            Log.d("AppViewModel", "🕐 Timestamp comparison - New: '$newTimestamp', Stored: '$storedTimestamp'")

            if (newTimestamp.isNotEmpty() && newTimestamp != storedTimestamp) {
                Log.d("AppViewModel", "🔄 Playlist timestamp changed, getting new playlist data")

                // Save the new timestamp
                sharedPreferencesManager?.saveStringData(context, "playlist_update_timestamp", newTimestamp)

                // Get new playlist data
                updatedDevice.playlist_id?.let { playlistId ->
                    Log.d("AppViewModel", "COLLECT: Getting playlist data for1: $playlistId")
                    if (playlistId.isNotEmpty()) {
                        Log.d("AppViewModel", "COLLECT: Getting playlist data for2: $playlistId")
                        getPlaylistData(context, playlistId)

                    }
                    else {
                        clearDownloadedData(context)
                        Log.w("AppViewModel", "parseUpdateDeviceIngfo 1 COLLECT: playlist_id is empty")
                    }
                } ?: run {
                    clearDownloadedData(context)
                    Log.w("AppViewModel", "parseUpdateDeviceIngfo 2 COLLECT: playlist_id is null")
                }
            }
            else if (newTimestamp.isNotEmpty() && newTimestamp == storedTimestamp) {
                Log.d("AppViewModel", "⏭️ Playlist timestamp unchanged, skipping playlist fetch")
            } else {
                Log.w("AppViewModel", "⚠️ Invalid timestamp data - New: '$newTimestamp'")
            }

            // Check if there's any schedule content available when no playlist content
            checkForScheduleContentWhenNoPlaylist(context, updatedDevice)
        }
       else if (updatedDevice.pair==null && updatedDevice.pair!!) {
            Log.d("AppViewModel", "COLLECT: Device is paired, playlist_id: ${updatedDevice.playlist_id}")

            clearDownloadedData(context)
            // Check if there's any schedule content available when no playlist content
            checkForScheduleContentWhenNoPlaylist(context, updatedDevice)
            _uiState.update {
                it.copy(
                    playerContainers = emptyList() ,
                    isPlaylistMode = true,
                    downloadCompleted = false,
                    isDownloading = false,
                )
            }
        }
        else {
            // Device is unpaired, clear all data and show no content state
            Log.d("AppViewModel", "COLLECT: Device is not paired, clearing all data")

            clearDownloadedData(context)
            // Always clear schedule data when device is unpaired
            clearDownloadedScheduleData(context)
            sharedPreferencesManager!!.clearAllData(context)

            // Update UI state to show no content
            _uiState.update { it.copy(
                isPlaylistMode = false,
                playerContainers = emptyList(),
                playlistConfig = null,
                playlistScheduleJsonConfig = null,
                playlistId = "",
                playlist_update_timestamp = "",
                downloadCompleted = false,
                isDownloading = false,
                downloadProgress = null,
                isAuthenticated = false,
                screen = Screen.OnBoarding,//If failed then got onboard screen
            ) }

            Log.d("AppViewModel", "COLLECT: Switched to single player mode with no content after device unpaired")
        }
    }
    fun subscribeToCheckDevicesForPlaylistUpdate(context: Context, deviceId: String) {
        // Prevent duplicate subscriptions
        if (isSubscribing && lastDeviceId == deviceId) {
            Log.d("AppViewModel", "Subscription already active for device: $deviceId, skipping")
            return
        }
        
        // Cancel any existing subscription first
        viewModelScope.launch {
            try {
                isSubscribing = true
                lastDeviceId = deviceId
                
                println("Starting subscription to playlist changes for: $deviceId")
                Log.d("AppViewModel", "Starting subscription to playlist changes for: $deviceId")
                if (!isInternetConnected()) {
                    Log.w("AppViewModel", "No internet connection available, skipping subscription")
                    _uiState.update { it.copy(error = "No internet connection. Please check your network and try again.") }
                    isSubscribing = false
                    return@launch
                }

                // Set subscription as active
                _uiState.update { it.copy(isPlaylistSubscriptionActive = true) }

                // Test direct query first to verify device exists
                Log.d("AppViewModel", "Testing direct device query before starting subscription...")
                testDeviceQuery(context, deviceId)
                
                // Use the subscription method that listens to device changes
                Log.d("AppViewModel", "About to collect from subscription flow...")
               playlistUpdateChannelId="realtime:public:devices_$deviceId"
                val table="devices"
                supabaseRealTimeRepository.subscribeToTable<Devices>(
                    channelId = playlistUpdateChannelId,
                    table = table,
                    filter = "device_id=eq.$deviceId"
                ).collect { updatedDevice ->
                    Log.d("AppViewModel", "subscribeToCheckDevicesForPlaylistUpdate::$updatedDevice")
                    parseUpdateDeviceIngfo(context,updatedDevice)
                }


                Log.d("AppViewModel", "COLLECT: Flow collection completed (this shouldn't happen unless flow ends)")

            } catch (e: Exception) {
                // Check if this is a cancellation exception (expected when restarting subscriptions)
                if (e is kotlinx.coroutines.CancellationException) {
                    Log.d("AppViewModel", "Subscription cancelled (expected during restart): ${e.message}")
                    return@launch // Don't treat cancellation as an error
                }
                
                println("Error subscribing to playlist changes: ${e.message}")
                Log.e("AppViewModel", "Error subscribing to playlist changes: ${e.message}", e)
                e.printStackTrace()

                // Set subscription as inactive on error
                _uiState.update { it.copy(isPlaylistSubscriptionActive = false) }
                isSubscribing = false

                // Log specific error details for debugging
                when (e) {
                    is java.net.SocketTimeoutException -> Log.e("AppViewModel", "Network timeout error")
                    is java.net.UnknownHostException -> Log.e("AppViewModel", "Network connection error")
                    is io.github.jan.supabase.exceptions.RestException -> Log.e("AppViewModel", "Supabase REST API error: ${e.message}")
                    else -> Log.e("AppViewModel", "Unknown error type: ${e.javaClass.simpleName}")
                }

                // Attempt to reconnect after a delay
                delay(5000) // Wait 5 seconds before retrying
                Log.d("AppViewModel", "Attempting to reconnect to subscription...")
                subscribeToCheckDevicesForPlaylistUpdate(context, deviceId)
            }
        }
    }

    fun getScheduleJsonPlaylist(context: Context,deviceId: String){
        viewModelScope.launch {
            viewModelScope.launch {
                try {
                    if (!isInternetConnected()) {
                        Log.w("AppViewModel", "No internet connection available, skipping login attempt")
                        _uiState.update { it.copy(error = "No internet connection. Please check your network and try again.") }
                        return@launch
                    }
                    Log.d("AppViewModel", "Getting getScheduleJsonPlaylist ensureValidSession: ${authUseCase.ensureValidSession()}")
                    if (!authUseCase.ensureValidSession())
                    {
                        val email = sharedPreferencesManager?.getStringData(context, EMAIL)
                    val password = sharedPreferencesManager?.getStringData(context, PASSWORD)
                    if (!email.isNullOrBlank() && !password.isNullOrBlank()) {
                        getRefreshAccessToke(context, email, password)
                    } else {
                        Log.e("AppViewModel", "No stored credentials found for refresh")
                        _uiState.update { it.copy(error = "No stored credentials found. Please sign in again.") }
                    }
                    }
                    Log.d("AppViewModel", "scheduleJsonConfig Getting deviceId ID: $deviceId")
                    val result = authUseCase.getScheduleJsonTable(deviceId)

                    result.fold(
                        onSuccess = { scheduleJsonConfig  ->
                            println("scheduleJsonConfig::$scheduleJsonConfig")
                            if (scheduleJsonConfig?.schedule_json!=null) {
                                scheduleJsonPlaylistParsing(context, scheduleJsonConfig)
                            }
                            else{
                                clearDownloadedScheduleData(context)
                                Log.w("AppViewModel", "COLLECT: No Schedule is applied for this device")
                            }
                        },
                        onFailure = { exception ->
                            Log.e("AppViewModel", "Failed to get scheduleJsonConfig data: ${exception.message}", exception)
                            println("Error getting scheduleJsonConfig data: ${exception.message}")
                        }
                    )
                } catch (e: Exception) {
                    Log.e("AppViewModel", "Exception in scheduleJsonConfig: ${e.message}", e)
                    e.printStackTrace()
                }
            }
        }
    }
    fun scheduleJsonPlaylistParsing(context: Context,scheduleJsonConfig:ScheduleJsonConfig?){
        try {
            if (scheduleJsonConfig!=null){

                // Check if playlist has been updated by comparing timestamps
                val newTimestamp = scheduleJsonConfig.schedule_json_timestamp ?: ""



                val storedTimestamp = sharedPreferencesManager?.getStringData(context, "schedule_json_timestamp") ?: ""

                Log.d("AppViewModel", "🕐 ScheduleJson Timestamp comparison - New: '$newTimestamp', Stored: '$storedTimestamp'")

                if (newTimestamp.isNotEmpty() && newTimestamp != storedTimestamp) {
                    Log.d("AppViewModel", "🔄 ScheduleJson Playlist timestamp changed, getting new playlist data")

                    // Save the new timestamp
                    sharedPreferencesManager?.saveStringData(context, "schedule_json_timestamp", newTimestamp)

                    if (scheduleJsonConfig.schedule_json!=null){
                        scheduleJsonConfig.device_id?.let { device_id ->
                            if (device_id.isNotEmpty()) {
                                Log.d("AppViewModel", "COLLECT: Getting playlist data from ScheduleJson Table: $device_id")
                                scheduleJsonConfig.schedule_json.let { scheduleJsons ->
                                    getPlaylistDataFromScheduleJsonData(context, scheduleJsonConfig)
                                }
                            }
                            else {
                                clearDownloadedScheduleData(context)
                                Log.w("AppViewModel", "COLLECT: No Schedule is applied for this device")
                            }
                        } ?: run {
                            clearDownloadedScheduleData(context)
                            /*_uiState.update { it.copy(
                                isPlaylistMode = false,
                                playerContainers = emptyList(),
                                playlistScheduleJsonConfig = null,
                                downloadCompleted = false,
                                isDownloading = false,
                                downloadProgress = null,
                                error = "Device ID is not available for schedule content."
                            ) }*/
                            Log.w("AppViewModel", "COLLECT: No Schedule is applied for this device is null")
                        }
                    }
                    else{
                        clearDownloadedScheduleData(context)
                        Log.w("AppViewModel", "COLLECT: No Schedule JSON Data is applied for this device")
                    }
                    // Get new playlist data

                } else if (newTimestamp.isNotEmpty() && newTimestamp == storedTimestamp) {
                    Log.d("AppViewModel", "⏭️ Schedule timestamp unchanged, skipping playlist fetch")
                } else {
                    Log.w("AppViewModel", "⚠️ Invalid timestamp data - New: '$newTimestamp'")
                }
            }
            else {
                Log.d("AppViewModel", "COLLECT: Schedule not found")
                _uiState.update { it.copy(
                    error = "No schedule content found for this device."
                ) }
            }
        }
        catch (e: Exception){
            e.printStackTrace()
        }

    }

    private var scheduleSubscriptionJob: Job? = null


    fun subscribeToCheckScheduleJsonUpdate(context: Context, deviceId: String) {
        // Cancel any existing subscription first
        scheduleSubscriptionJob?.cancel()
        scheduleSubscriptionJob = viewModelScope.launch {
            try {
                println("Starting Schedule subscription to playlist changes for: $deviceId")
                Log.d("AppViewModel", "Starting Schedule subscription to playlist changes for: $deviceId")
                if (!isInternetConnected()) {
                    Log.w("AppViewModel", "No internet connection available, skipping schedule subscription")
                    _uiState.update { it.copy(error = "No internet connection. Please check your network and try again.") }
                    return@launch
                }

                // Set subscription as active
                _uiState.update { it.copy(isScheduleSubscriptionActive = true) }

                // Use the subscription method that listens to device changes
                Log.d("AppViewModel", "About to collect from Schedule subscription flow...")

                jsonScheduleChannelId="realtime:public:schedule_json_$deviceId"
                val table="schedule_json"
                supabaseRealTimeRepository.subscribeToTable<ScheduleJsonConfig>(
                    channelId = jsonScheduleChannelId,
                    table = table,
                    filter = "device_id=eq.$deviceId"
                ).collect { scheduleJsonConfig ->
                    Log.d("Collector", "Schedule updated: ${scheduleJsonConfig}")
                    scheduleJsonPlaylistParsing(context,scheduleJsonConfig)
                }

/*

                authUseCase.subscribeToCheckScheduleJsonUpdate(deviceId)
                    .collect { change ->
                        when (change) {
                            is SupabaseRepository.ScheduleChange.Insert -> {
                                Log.d("Collector", "Schedule inserted: ${change.data}")
                                val scheduleJsonConfig=change.data
                                // Update UI state with device information
                                scheduleJsonPlaylistParsing(context,scheduleJsonConfig)
                            }
                            is SupabaseRepository.ScheduleChange.Update -> {
                                Log.d("Collector", "Schedule updated: ${change.data}")
                                val scheduleJsonConfig=change.data
                                // Update UI state with device information
                                scheduleJsonPlaylistParsing(context,scheduleJsonConfig)
                            }
                            is SupabaseRepository.ScheduleChange.Delete -> {
                                Log.d("Collector", "Schedule deleted: ${change.oldData}")
                                clearDownloadedScheduleData(context)
                            }

                            null -> {
                                Log.d("AppViewModel", "Received null change, ignoring")
                            }
                        }
                    }*/

            } catch (e: Exception) {
                // Check if this is a cancellation exception (expected when restarting subscriptions)
                if (e is kotlinx.coroutines.CancellationException) {
                    Log.d("AppViewModel", "Schedule subscription cancelled (expected during restart): ${e.message}")
                    return@launch // Don't treat cancellation as an error
                }
                
                println("Error subscribing to playlist changes: ${e.message}")
                Log.e("AppViewModel", "Error Schedule changes: ${e.message}", e)
                e.printStackTrace()
                
                // Set subscription as inactive on error
                _uiState.update { it.copy(isScheduleSubscriptionActive = false) }
                
                // Log specific error details for debugging
                when (e) {
                    is java.net.SocketTimeoutException -> Log.e("AppViewModel", "Network timeout error")
                    is java.net.UnknownHostException -> Log.e("AppViewModel", "Network connection error")
                    is io.github.jan.supabase.exceptions.RestException -> Log.e("AppViewModel", "Supabase REST API error: ${e.message}")
                    else -> Log.e("AppViewModel", "Unknown error type: ${e.javaClass.simpleName}")
                }
                
                // Attempt to reconnect after a delay
                delay(5000) // Wait 5 seconds before retrying
                Log.d("AppViewModel", "Attempting to reconnect to schedule subscription...")
                subscribeToCheckScheduleJsonUpdate(context, deviceId)
            }
        }
    }

    fun unsubscribeChannelId(channelId: String){
        viewModelScope.launch{
            try {
                Log.d("AppViewModel", "Unsubscribing from channel: $channelId")
                supabaseRealTimeRepository.safeUnsubscribe(channelId)
            } catch (e: Exception) {
                Log.e("AppViewModel", "Error unsubscribing from channel $channelId: ${e.message}")
            }
        }
        isSubscribing = false
        lastDeviceId = null
    }

    fun stopApkVersionSubscription(){
        apkVersionSubscriptionJob?.cancel()
        viewModelScope.launch{
            authUseCase.stopApkVersionSubscription()
        }
    }

    fun stopScreenCapturedSubscription(){
        screenCapturedSubscriptionJob?.cancel()
        viewModelScope.launch{
            authUseCase.stopScreenCapturedSubscription()
        }
    }


    fun stopDeviceSubscriptionSchedule(){
        scheduleSubscriptionJob?.cancel()
        viewModelScope.launch{
            authUseCase.stopDeviceSubscriptionSchedule()
        }
    }


    private fun getPlaylistDataFromScheduleJsonData(
        context: Context,
        scheduleJsonData: ScheduleJsonConfig
    )
    {
        viewModelScope.launch {
            try {
                startScheduleJsonPlaylistDownload(context, scheduleJsonData)
            }
            catch (e: Exception){
                e.printStackTrace()
            }

        }

    }

    fun getApkUpdateVersionData() {
        viewModelScope.launch {
            try {
                if (!isInternetConnected()) {
                    Log.w("AppViewModel", "ApkVersionNo internet connection available, skipping login attempt")
                    _uiState.update { it.copy(error = "ApkVersion No internet connection. Please check your network and try again.") }
                    return@launch
                }

                val result = authUseCase.getApkUpdateVersionData()

                result.fold(
                    onSuccess = { updateInfo ->
                        if (updateInfo != null) {
                            _uiState.update { it.copy(
                                updateInfo = updateInfo,
                                // You can add more device-related state updates here
                            ) }

                        } else {
                            Log.w("AppViewModel", "ApkVersion data is null ")
                        }
                    },
                    onFailure = { exception ->
                        Log.e("AppViewModel", "Failed to get ApkVersion data: ${exception.message}", exception)
                        println("Error getting ApkVersion data: ${exception.message}")
                    }
                )
            } catch (e: Exception) {
                Log.e("AppViewModel", "Exception in ApkVersion: ${e.message}", e)
                e.printStackTrace()
            }
        }
    }


    fun getDeviceDataByDeviceId(context: Context,deviceId: String) {
        viewModelScope.launch {
            try {
                Log.d("AppViewModel", "Getting DeviceData data for ID: $deviceId")
                Log.d("AppViewModel", "Getting DeviceData ensureValidSession: ${authUseCase.ensureValidSession()}")


                val result = authUseCase.getDeviceById(deviceId)

                result.fold(
                    onSuccess = { updatedDevice ->

                        if (updatedDevice != null) {
                            Log.d("AppViewModel", "getDeviceDataByDeviceId data received: $updatedDevice")
                            parseUpdateDeviceIngfo(context,updatedDevice)
                        } else {
                            Log.w("AppViewModel", "getDeviceDataByDeviceId data is null for ID: $deviceId")
                        }
                    },
                    onFailure = { exception ->
                        Log.e("AppViewModel", "Failed to get device data: ${exception.message}", exception)
                        println("Error getting device data: ${exception.message}")
                    }
                )
            } catch (e: Exception) {
                Log.e("AppViewModel", "Exception in getDeviceDataByDeviceId: ${e.message}", e)
                e.printStackTrace()
            }
        }
    }

    // Debug method to test device query
    fun testDeviceQuery(context: Context, deviceId: String) {
        viewModelScope.launch {
            try {
                Log.d("AppViewModel", "🔍 DEBUG: Testing device query for ID: $deviceId")
                
                val result = authUseCase.getDeviceById(deviceId)
                result.fold(
                    onSuccess = { device ->
                        if (device != null) {
                            Log.d("AppViewModel", "✅ DEBUG: Device found - $device")
                        } else {
                            Log.w("AppViewModel", "⚠️ DEBUG: Device not found for ID: $deviceId")
                        }
                    },
                    onFailure = { error ->
                        Log.e("AppViewModel", "❌ DEBUG: Device query failed: ${error.message}", error)
                    }
                )
            } catch (e: Exception) {
                Log.e("AppViewModel", "❌ DEBUG: Exception in testDeviceQuery: ${e.message}", e)
            }
        }
    }


    fun getPlaylistData(context: Context,playlist_id: String) {
        viewModelScope.launch {
            try {
                Log.d("AppViewModel", "Getting playlist data for ID: $playlist_id")
                Log.d("AppViewModel", "Getting playlist ensureValidSession: ${authUseCase.ensureValidSession()}")
                if (!authUseCase.ensureValidSession()){
                    val email = sharedPreferencesManager?.getStringData(context, EMAIL)
                    val password = sharedPreferencesManager?.getStringData(context, PASSWORD)
                    
                    if (!email.isNullOrBlank() && !password.isNullOrBlank()) {
                        getRefreshAccessToke(context, email, password)
                    } else {
                        Log.e("AppViewModel", "No stored credentials found for playlist data refresh")
                        _uiState.update { it.copy(
                            error = "No stored credentials found. Please sign in again."
                        ) }
                        return@launch
                    }
                }

                val result = authUseCase.getPlaylistData(playlist_id)

                result.fold(
                    onSuccess = { playlist ->
                        if (playlist != null) {
                            Log.d("AppViewModel", "Playlist data received: $playlist")
                            println("playlist data::$playlist")

                            try {
                                // Convert record map -> JSON string
                                val gson = Gson()

                                Log.d("AppViewModel", "🔍 Raw playlist content: ${playlist.playlist_content}")
                                    // playlist.playlist_content.toString()


                                val rawJson = playlist.playlist_content.toString()

                                // First try to parse as the actual server response structure
                                val serverPlaylistConfig = gson.fromJson(rawJson, ServerPlaylistConfig::class.java)



                                if (serverPlaylistConfig != null && serverPlaylistConfig.playlist.isNotEmpty()) {
                                    Log.d("AppViewModel", "✅ Successfully parsed server playlist structure with ${serverPlaylistConfig.playlist.size} items")
                                    Log.d("AppViewModel", "   - Screen dimensions: ${serverPlaylistConfig.playlist_width}x${serverPlaylistConfig.playlist_height}")
                                    Log.d("AppViewModel", "   - First item: ${serverPlaylistConfig.playlist.first().name} (${serverPlaylistConfig.playlist.first().type})")

                                    // Convert server response to the format our app expects
                                    val convertedPlaylistConfig = convertServerResponseToAppFormat(serverPlaylistConfig)

                                    // Check if this is a new or updated playlist using a safer comparison method
                                    val currentPlaylist = _uiState.value.playlistConfig?.playlist
                                    val newPlaylist = convertedPlaylistConfig.playlist
                                    val isNewPlaylist = isPlaylistDifferent(currentPlaylist, newPlaylist)

                                    Log.d("AppViewModel", "Playlist comparison - Current containers: ${currentPlaylist?.size ?: 0}, New containers: ${newPlaylist?.size ?: 0}, IsNew: $isNewPlaylist")

                                    // Log playlist details for debugging
                                    newPlaylist?.forEachIndexed { index, container ->
                                        Log.d("AppViewModel", "Container $index: playlist size = ${container.playlist?.size ?: "null"}")
                                        if (container.playlist.isNullOrEmpty()) {
                                            Log.w("AppViewModel", "Container $index has null or empty playlist!")
                                        }
                                    }

                                    // Safely filter containers with null safety
                                    val validContainers = newPlaylist?.filterNotNull()?.filter { container ->
                                        container.playlist?.isNotEmpty() == true
                                    } ?: emptyList()

                                    Log.d("AppViewModel", "Filtered containers: ${validContainers.size} out of ${newPlaylist?.size ?: 0}")

                                    // Update UI state with playlist data
                                    _uiState.update { it.copy(
                                        playlistConfig = convertedPlaylistConfig,
                                        playerContainers = validContainers, // Filter out containers with null/empty playlists
                                        isPlaylistMode = true
                                    )
                                   }

                                   Log.d("AppViewModel", "Switched to PLAYLIST MODE with ${validContainers.size} containers")

                                   // Update screen mode automatically
                                   updateScreenMode()

                                   // Automatically start downloading media files for the new playlist
                                   if (validContainers.isNotEmpty() && isNewPlaylist) {
                                       Log.d("AppViewModel", "Starting automatic download for new/updated playlist")
                                       startPlaylistDownload(context, convertedPlaylistConfig)
                                   } else if (validContainers.isNotEmpty() && !isNewPlaylist) {
                                       Log.d("AppViewModel", "Playlist unchanged, skipping download")
                                       startPlaylistDownload(context, convertedPlaylistConfig)
                                   } else {
                                       Log.w("AppViewModel", "No valid containers found, skipping download")
                                   }

                                }
                                else {
                                    // Try fallback parsing for different server response structures
                                    Log.w("AppViewModel", "Failed to parse as ServerPlaylistConfig, trying fallback parsing...")
                                  //  clearDownloadedData(context)
                                  /*  val fallbackConfig = tryFallbackPlaylistParsing(playlist.playlist_content.toString())
                                    if (fallbackConfig != null) {
                                        Log.d("AppViewModel", "✅ Fallback parsing successful with ${fallbackConfig.playlist.size} containers")

                                        // Update UI state with fallback playlist data
                                        _uiState.update { it.copy(
                                            playlistConfig = fallbackConfig,
                                            playerContainers = fallbackConfig.playlist,
                                            isPlaylistMode = true
                                        ) }

                                        Log.d("AppViewModel", "Switched to PLAYLIST MODE with fallback config")
                                        updateScreenMode()

                                        // Start download for fallback config
                                        if (fallbackConfig.playlist.isNotEmpty()) {
                                            startPlaylistDownload(context, fallbackConfig)
                                        }
                                        else{

                                        }
                                    } else {
                                        Log.e("AppViewModel", "Failed to parse server playlist structure or playlist is empty")
                                        _uiState.update { it.copy(error = "Invalid playlist data received from server") }
                                    }*/
                                }

                            } catch (e: Exception) {
                                Log.e("AppViewModel", "Error processing playlist config: ${e.message}", e)
                                _uiState.update { it.copy(error = "Error processing playlist: ${e.message}") }
                            }
                        }
                        else {
                            Log.w("AppViewModel", "Playlist data is null for ID: $playlist_id")
                            clearDownloadedData(context)
                        }
                    },
                    onFailure = { exception ->
                        Log.e("AppViewModel", "Failed to get playlist data: ${exception.message}", exception)
                        println("Error getting playlist data: ${exception.message}")
                    }
                )
            } catch (e: Exception) {
                Log.e("AppViewModel", "Exception in getPlaylistData: ${e.message}", e)
                e.printStackTrace()
            }
        }
    }
    

    
    // Method to test if subscriptions are actually working by testing the connection
    suspend fun testSubscriptionHealth(): Boolean {
        return try {
            Log.d("AppViewModel", "Testing subscription health...")
            
            // Test realtime connection
            authUseCase.testRealtimeConnection()
            
            Log.d("AppViewModel", "Subscription health test passed")
            true
        } catch (e: Exception) {
            Log.w("AppViewModel", "Subscription health test failed: ${e.message}")
            false
        }
    }

    // Method to check and reconnect subscriptions after sleep mode
    fun checkAndReconnectSubscriptions(context: Context, deviceId: String) {
       /* viewModelScope.launch {
            try {
                Log.d("AppViewModel", "Checking subscription health for device: $deviceId")
                
                val currentState = _uiState.value
                
                // Check if subscriptions are actually active

                val isPlaylistActive = currentState.isPlaylistSubscriptionActive
                val isScheduleActive = currentState.isScheduleSubscriptionActive
                
                Log.d("AppViewModel", "Current subscription state - Playlist: $isPlaylistActive, Schedule: $isScheduleActive")
                
                // Test actual connection health
                val connectionHealthy = testSubscriptionHealth()
                Log.d("AppViewModel", "Connection health test result: $connectionHealthy")
                
                // Only reconnect if subscriptions are inactive OR connection is unhealthy
                if (!isPlaylistActive || !isScheduleActive || !connectionHealthy) {
                    Log.d("AppViewModel", "Subscription inactive or unhealthy, reconnecting...")

                    // Force reconnection at repository level first
                    try {
                        authUseCase.forceReconnect()
                        Log.d("AppViewModel", "Repository reconnection successful")
                    } catch (e: Exception) {
                        e.printStackTrace()
                        Log.w("AppViewModel", "Repository reconnection failed, continuing with subscription restart: ${e.message}")
                    }

                    // Re-establish playlist subscription only if inactive or unhealthy
                    if (!isPlaylistActive || !connectionHealthy) {
                        Log.d("AppViewModel", "Re-establishing playlist subscription")
                        subscribeToCheckDevicesForPlaylistUpdate(context, deviceId)
                    }

                    // Re-establish schedule subscription only if inactive or unhealthy
                    if (!isScheduleActive || !connectionHealthy) {
                        Log.d("AppViewModel", "Re-establishing schedule subscription")
                        subscribeToCheckScheduleJsonUpdate(context, deviceId)
                    }

                    Log.d("AppViewModel", "Subscriptions reconnected successfully")
                } else {
                    Log.d("AppViewModel", "Subscriptions are active and healthy, no reconnection needed")
                }
                
            } catch (e: Exception) {
                Log.e("AppViewModel", "Error checking/reconnecting subscriptions: ${e.message}", e)
                
                // Force reconnection on error
                try {
                    Log.d("AppViewModel", "Forcing subscription reconnection due to error...")
                    
                    // Force repository reconnection
                    try {
                        authUseCase.forceReconnect()
                    } catch (repoError: Exception) {
                        Log.w("AppViewModel", "Repository force reconnect failed: ${repoError.message}")
                    }
                    
                    // Reset subscription states and reconnect
                    _uiState.update { it.copy(
                        isPlaylistSubscriptionActive = false,
                        isScheduleSubscriptionActive = false
                    ) }
                    
                    subscribeToCheckDevicesForPlaylistUpdate(context, deviceId)
                    subscribeToCheckScheduleJsonUpdate(context, deviceId)
                } catch (reconnectError: Exception) {
                    Log.e("AppViewModel", "Failed to force reconnection: ${reconnectError.message}", reconnectError)
                }
            }
        }*/
    }

    // Method to handle app resume from sleep mode
    fun onAppResumed(context: Context, deviceId: String) {
        viewModelScope.launch {
            try {
                Log.d("AppViewModel", "App resumed, checking subscription status...")
                
                // Small delay to ensure app is fully resumed
                delay(3000)
                
                // Force reconnection check
                checkAndReconnectSubscriptions(context, deviceId)
                
            } catch (e: Exception) {
                Log.e("AppViewModel", "Error handling app resume: ${e.message}", e)
            }
        }
    }

    // Method to handle app pause (going to sleep)
    fun onAppPaused() {
        Log.d("AppViewModel", "App paused, subscriptions will be checked on resume")
        // Don't stop subscriptions immediately, let them continue in background
        // The checkAndReconnectSubscriptions will handle reconnection on resume
    }
    fun getUserInfo(context: Context){
        viewModelScope.launch {
            try {
                println("🔍 Checking authentication status...")
                Log.d("AppViewModel", "Getting getUserInfo ensureValidSession: ${authUseCase.ensureValidSession()}")

                val isValidSession = authUseCase.ensureValidSession()
                println("🔐 Authentication status: $isValidSession")
                
                if (!isValidSession) {
                    println("🔄 Session invalid, attempting to refresh...")
                    val email = sharedPreferencesManager?.getStringData(context, EMAIL)
                    val password = sharedPreferencesManager?.getStringData(context, PASSWORD)
                    
                    if (!email.isNullOrBlank() && !password.isNullOrBlank()) {
                        println("📧 Found stored credentials, refreshing access token...")
                        getRefreshAccessToke(context, email, password)
                    } else {
                        println("❌ No stored credentials found for refresh")
                        _uiState.update { it.copy(
                            error = "No stored credentials found. Please sign in again."
                        ) }
                        return@launch
                    }
                }
                
                val userInfo = authUseCase.getUserInfo()
                println("👤 User info retrieved: ${userInfo?.email ?: "None"}")

                println("👤 User info retrieved: ${Gson().toJson(userInfo)}")
                if (userInfo != null) {
                    _uiState.update { it.copy(
                        currentUser = Gson().toJson(userInfo)
                    ) }
                    sharedPreferencesManager!!.saveUserInfo(context,Gson().toJson(userInfo))
                } else {
                    println("⚠️ No user info available")
                }
            } catch (e: Exception) {
                println("💥 Error in getUserInfo: ${e.message}")
                e.printStackTrace()
                _uiState.update { it.copy(
                    error = "Failed to get user information: ${e.message}"
                ) }
            }
        }
    }



    private fun showSplashThenNavigate() {
        viewModelScope.launch {
            delay(3000)
            // After splash delay, always go to OnBoarding first
            // The actual auth check will happen when context is available
            println("Splash screen completed, navigating to OnBoarding")
            checkExistingAuthAndNavigate(XtravuApplication.context)
        }
    }
    
    /**
     * Checks if user has an existing access token and navigates accordingly
     * This method should be called from the UI layer when context is available
     */
    fun checkExistingAuthAndNavigate(context: Context) {
        viewModelScope.launch {
            try {
                val hasToken = sharedPreferencesManager?.hasStringData(context, ACCESS_TOKEN) ?: false
                
                if (hasToken) {
                    // User is already authenticated, go to Player screen
                    println("Existing access token found, navigating to Player screen")
                    
                    // Load any stored playlist data before navigating
                    startPeriodicLocalStorageCheck(context)
                   // loadPlaylistFromStorage(context)
                   // loadScheduleJsonPlaylistFromStorage(context)
                    _uiState.update { it.copy(
                        screen = Screen.Player,
                        isAuthenticated = true
                    ) }
                }
                else
                {
                    // No token found, go to OnBoarding screen
                    println("No access token found, navigating to OnBoarding screen")
                    sharedPreferencesManager?.clearAllData(context)
                    _uiState.update {
                        it.copy(screen = Screen.OnBoarding,
                            isAuthenticated = false)
                    }
                }
            } catch (e: Exception) {
                println("Error checking existing auth: ${e.message}")
                // Fallback to OnBoarding screen
            //    sharedPreferencesManager?.saveStringData(context, ACCESS_TOKEN, null)
                sharedPreferencesManager?.clearAllData(context)
                _uiState.update {
                    it.copy(screen = Screen.OnBoarding,
                        isAuthenticated = false)
                }
            }
        }
    }
    

    /**
     * Checks if user is currently authenticated
     * Returns true if access token exists, false otherwise
     */
    fun isUserAuthenticated(context: Context): Boolean {
        return sharedPreferencesManager?.hasStringData(context, ACCESS_TOKEN) ?: false
    }
    fun getRefreshAccessToke(context:Context,email: String,password: String){
        viewModelScope.launch { 
            try {
                println("🔄 Starting refresh access token process...")
                println("📧 Email: '$email' (length: ${email.length})")
                println("🔑 Password: '$password' (length: ${password.length})")

                _uiState.update { it.copy(isLoading = true, error = null) }

                // Use the existing AuthUseCase for sign in
                val result = authUseCase.signIn(email, password)

                println("🔐 Sign in result: $result")
                if (result.isSuccess) {
                    val token = result.getOrNull()
                    if (token != null) {
                        // Save token to SharedPreferences
                        sharedPreferencesManager?.saveStringData(context, PASSWORD, password)
                        sharedPreferencesManager?.saveStringData(context, EMAIL, email)
                        sharedPreferencesManager?.saveStringData(context, ACCESS_TOKEN, token.toString())
                        println("✅ Token saved successfully: $token")

                        // Load any stored playlist data before navigating
                        startPeriodicLocalStorageCheck(context)

                        // Update UI state and navigate to Player screen
                        _uiState.update { it.copy(
                            isLoading = false,
                            isAuthenticated = true,
                            screen = Screen.Player,
                            actionSubscribeAllChannelReqId = System.currentTimeMillis()
                        ) }
                        println("🎉 User authenticated successfully, navigating to Player screen")
                    } else {
                        println("❌ Token is null, authentication failed")
                        _uiState.update { it.copy(
                            isLoading = false,
                            isAuthenticated = true,
                            error = "Authentication failed: No token received"
                        ) }
                    }
                }
                else {
                    val error = result.exceptionOrNull()
                    println("❌ Authentication error: $error")
                    if (error.toString().contains("No address associated with hostname")){
                        println("No internet access")
                    }
                    else{
                        println("yes internet access")
                       // clearDownloadedData(context)
                      //  clearDownloadedScheduleData(context)
                        sharedPreferencesManager?.clearAllData(context)
                        _uiState.update { it.copy(
                            isLoading = false,
                            isAuthenticated = false,
                            screen = Screen.OnBoarding,//If failed then got onboard screen
                            error = "Authentication failed: ${error?.message ?: "Unknown error"}"
                        ) }
                    }

                }

            } catch (e: Exception) {
                println("💥 Sign in error: ${e.message}")
                println("🔍 Error type: ${e.javaClass.simpleName}")
                e.printStackTrace()
                _uiState.update { it.copy(
                    isLoading = false,
                    isAuthenticated = false,
                    error = "Sign in failed: ${e.message}"
                ) }
            }
        }

    }
    fun subcribeAllChannels(context: Context, deviceId: String){
        viewModelScope.launch {
            try {
                Log.d("AppViewModel", "Starting subscription to all channels for device: $deviceId")
                
                // Check internet connectivity first
                if (!isInternetConnected()) {
                    Log.w("AppViewModel", "No internet connection available, skipping subscriptions")
                    _uiState.update { it.copy(error = "No internet connection. Please check your network and try again.") }
                    return@launch
                }

                // Get initial data
                getDeviceDataByDeviceId(context, deviceId)
                getScheduleJsonPlaylist(context, deviceId)

                // Wait for initial data to load
                delay(1000)

                // Define subscription tasks with proper channel IDs
                val subscriptionTasks = listOf(
                    SubscriptionTask(
                        name = "Playlist Updates",
                        channelId = "realtime:public:devices_$deviceId",
                        unsubscribe = { playlistUpdateChannelId },
                        subscribe = { subscribeToCheckDevicesForPlaylistUpdate(context, deviceId) }
                    ),
                    SubscriptionTask(
                        name = "Schedule JSON Updates", 
                        channelId = "realtime:public:schedule_json_$deviceId",
                        unsubscribe = { jsonScheduleChannelId },
                        subscribe = { subscribeToCheckScheduleJsonUpdate(context, deviceId) }
                    ),
                    SubscriptionTask(
                        name = "Screen Capture Updates",
                        channelId = "realtime:public:device_screenshot_$deviceId", 
                        unsubscribe = { screenShotChannelId },
                        subscribe = { subscribeToScreenShotCaptured(context) }
                    ),
                    SubscriptionTask(
                        name = "APK Version Updates",
                        channelId = "realtime:public:apk_version_$deviceId",
                        unsubscribe = { apkVersionChannelId },
                        subscribe = { subscribeToApkVersionChanges(context) }
                    )
                )

                // Execute subscriptions sequentially with proper error handling
                for (task in subscriptionTasks) {
                    try {
                        Log.d("AppViewModel", "Processing ${task.name} subscription...")
                        
                        // Unsubscribe from existing channel if it exists
                        val existingChannelId = task.unsubscribe()
                        if (!existingChannelId.isNullOrEmpty()) {
                            Log.d("AppViewModel", "Unsubscribing from existing ${task.name} channel: $existingChannelId")
                            supabaseRealTimeRepository.safeUnsubscribe(existingChannelId)
                            delay(300) // Wait for unsubscribe to complete
                        }

                        // Subscribe to new channel
                        Log.d("AppViewModel", "Subscribing to ${task.name} with channelId: ${task.channelId}")
                        task.subscribe()
                        
                        // Wait between subscriptions to avoid overwhelming the connection
                        delay(500)
                        
                    } catch (e: Exception) {
                        Log.e("AppViewModel", "Error setting up ${task.name} subscription: ${e.message}", e)
                        // Continue with next subscription even if one fails
                    }
                }

                Log.d("AppViewModel", "All channel subscriptions completed for device: $deviceId")
                
                // Log subscription status for debugging
                val status = supabaseRealTimeRepository.getSubscriptionStatus()
                Log.d("AppViewModel", "Subscription status: $status")

            } catch (e: Exception) {
                Log.e("AppViewModel", "Error in subcribeAllChannels: ${e.message}", e)
                _uiState.update { it.copy(error = "Failed to setup subscriptions: ${e.message}") }
            }
        }
    }

    // Helper data class for subscription tasks
    private data class SubscriptionTask(
        val name: String,
        val channelId: String,
        val unsubscribe: () -> String?,
        val subscribe: () -> Unit
    )
    fun signIn(context:Context,email: String?, password: String?) {
        viewModelScope.launch {
            // Validate input parameters
            if (email.isNullOrBlank() || password.isNullOrBlank()) {
                println("❌ SignIn validation failed - Email: '$email', Password: '$password'")
                _uiState.update { it.copy(
                    isLoading = false,
                    error = "Email and password cannot be empty"
                ) }
                return@launch
            }

            println("🚀 Attempting sign in with:")
            println("  📧 Email: '$email' (length: ${email.length})")
            println("  🔑 Password: '$password' (length: ${password.length})")

            _uiState.update { it.copy(isLoading = true, error = null) }

            // Retry mechanism for authentication
            var retryCount = 0
            val maxRetries = 3
            var lastError: Exception? = null

            while (retryCount < maxRetries) {
                try {
                    println("🔄 Authentication attempt ${retryCount + 1}/$maxRetries")
                    
                    // Use the existing AuthUseCase for sign in
                    val result = authUseCase.signIn(email, password)

                    println("🔐 Sign in result: $result")
                    if (result.isSuccess) {
                        val token = result.getOrNull()
                        if (token != null) {
                            // Save token to SharedPreferences
                            sharedPreferencesManager!!.saveStringData(context, PASSWORD, password)
                            sharedPreferencesManager!!.saveStringData(context, EMAIL, email)
                            sharedPreferencesManager!!.saveStringData(context, ACCESS_TOKEN, token.toString())
                            println("✅ Token saved successfully: $token")


                            // Update UI state and navigate to Player screen
                            _uiState.update { it.copy(
                                isLoading = false,
                                isAuthenticated = true,
                                actionSubscribeAllChannelReqId = System.currentTimeMillis()
                            ) }
                            // Load any stored playlist data before navigating
                            startPeriodicLocalStorageCheck(context)

                            println("🎉 User authenticated successfully, navigating to Player screen")
                            return@launch // Success, exit retry loop
                        } else {
                            _uiState.update { it.copy(
                                isLoading = false,
                                isAuthenticated = false,
                                screen = Screen.Player
                            ) }
                            println("❌ Token is null, authentication failed")
                            lastError = Exception("Authentication failed: No token received")
                        }
                    } else {
                        val error = result.exceptionOrNull()
                        _uiState.update { it.copy(
                            isLoading = false,
                            isAuthenticated = false,
                            screen = Screen.Player
                        ) }
                        println("❌ Authentication error: $error")
                        lastError = (error ?: Exception("Unknown authentication error")) as Exception?
                    }

                } catch (e: Exception) {
                    _uiState.update { it.copy(
                        isLoading = false,
                        isAuthenticated = false,
                        screen = Screen.Player
                    ) }
                    println("💥 Sign in error: ${e.message}")
                    println("🔍 Error type: ${e.javaClass.simpleName}")
                    e.printStackTrace()
                    lastError = e
                }

                retryCount++
                if (retryCount < maxRetries) {
                    val delayMs = 1000L * retryCount // Exponential backoff
                    println("⏳ Retrying in ${delayMs}ms...")
                    kotlinx.coroutines.delay(delayMs)
                }
            }

            // All retries failed
            println("❌ All authentication attempts failed")
            _uiState.update { it.copy(
                isLoading = false,
                isAuthenticated = false,
                error = "Authentication failed after $maxRetries attempts: ${lastError?.message ?: "Unknown error"}"
            ) }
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

    fun signOut(context: Context) {
        viewModelScope.launch {
            try {
                // Clear the access token from SharedPreferences
                sharedPreferencesManager?.clearStringData(context, ACCESS_TOKEN)
                
                // Update UI state and navigate to OnBoarding
                _uiState.update { it.copy(
                    isAuthenticated = false,
                    error = null
                ) }
                
                println("User signed out successfully, access token cleared")
            } catch (e: Exception) {
                println("Error during sign out: ${e.message}")
                _uiState.update { it.copy(
                    error = "Sign out failed: ${e.message}"
                ) }
            }
        }
    }

    fun activateDevice() {
        _uiState.update { it.copy(isActivated = true, screen = Screen.Player) }
    }

    fun goToSettings() {
        // Store current screen as previous before navigating to settings
        val currentScreen = _uiState.value.screen
        _previousScreen.value = currentScreen
        println("Navigating to Settings from: $currentScreen (stored as previous)")
        _uiState.update { it.copy(screen = Screen.Settings) }
    }



    fun goToPlayerScreen() {
        _uiState.update { it.copy(screen = Screen.Player) }
    }
    
    fun goBackFromSettings() {
        // Navigate back to the previous screen, or default to OnBoarding
        val previous = _previousScreen.value ?: Screen.OnBoarding
        println("Navigating back from Settings to: $previous (previous screen was: ${_previousScreen.value})")
        _uiState.update { it.copy(screen = previous) }
    }
    
    fun setPreviousScreen(screen: Screen) {
        _previousScreen.value = screen
    }

    fun saveSettings(url: String, interval: Int) {
        _uiState.update { it.copy(serverUrl = url, refreshInterval = interval, screen = Screen.Player) }
    }

    fun logout(context: Context) {
        signOut(context)
    }


    /**
     * Clears the "no content" error message and resets to a clean state
     * This can be called when user wants to dismiss the no content message
     */
    fun clearNoContentMessage() {
        _uiState.update { it.copy(error = null) }
    }
    
    /**
     * Checks if there's any schedule content available when no playlist content is found
     * This helps determine the appropriate "no content" message to show
     */
    private fun checkForScheduleContentWhenNoPlaylist(context: Context, updatedDevice: Devices) {
        viewModelScope.launch {
            try {
                // Check if there's any stored schedule content
                val hasStoredScheduleContent = sharedPreferencesManager?.getScheduleJsonConfig(context) != null
                
                // If no playlist content and no schedule content, show comprehensive message
                if (!hasStoredScheduleContent) {
                    val currentError = _uiState.value.error
                    if (currentError == "No playlist content available for this device.") {
                        _uiState.update { it.copy(
                            error = "No playlist or schedule content available for this device."
                        ) }
                        Log.d("AppViewModel", "COLLECT: No playlist or schedule content available")
                    }
                } else {
                    Log.d("AppViewModel", "COLLECT: Schedule content is available, keeping current error message")
                }
            } catch (e: Exception) {
                Log.e("AppViewModel", "Error checking schedule content: ${e.message}", e)
            }
        }
    }
    




    private fun loadPlaylist() {
        viewModelScope.launch {
            // First try to load from SharedPreferences if available
            if (sharedPreferencesManager != null) {
                val storedConfig = sharedPreferencesManager.getPlaylistConfig(null)
                if (storedConfig != null && sharedPreferencesManager.getDownloadStatus(null)) {

                    println("storedConfig.playlist:: "+storedConfig.playlist)
                    // Log playlist details for debugging
                    storedConfig.playlist.forEachIndexed { index, container ->
                        Log.d("AppViewModel", "Container $index: playlist size = ${container.playlist?.size ?: "null"}")
                        if (container.playlist.isNullOrEmpty()) {
                            Log.w("AppViewModel", "Container $index has null or empty playlist!")
                        }
                    }
                    
                    // Use stored playlist if available and download is completed
                    val validContainers = storedConfig.playlist.filterNotNull().filter { container ->
                        container.playlist?.isNotEmpty() == true
                    }
                    Log.d("AppViewModel", "Filtered containers: ${validContainers.size} out of ${storedConfig.playlist.size}")
                    
                    _uiState.update { it.copy(
                        playlistConfig = storedConfig,
                        playerContainers = validContainers, // Filter out containers with null/empty playlists
                        isPlaylistMode = true,
                        downloadCompleted = true
                    ) }
                    return@launch
                }
            }

        }
    }
    
    /**
     * Manually refreshes playlist data from SharedPreferences
     * This can be called from UI to refresh stored playlist data
     */
    fun refreshPlaylistFromStorage(context: Context) {
        Log.d("AppViewModel", "🔄 Manual refresh of playlist from storage requested")
        startPeriodicLocalStorageCheck(context)
       // loadPlaylistFromStorage(context)
        //loadScheduleJsonPlaylistFromStorage(context)
    }
    

    fun startToLoginAgain(context: Context)
    {
        viewModelScope.launch {
            if (uiState.value.screen== Screen.Player){
                try {
                    Log.d("PlaylistModeScreen", "Starting login... again")

                    println("isInternetConnected::"+isInternetConnected())
                    // Check internet connectivity first
                    if (!isInternetConnected()) {
                        Log.w("AppViewModel", "No internet connection available, skipping login attempt")
                        _uiState.update { it.copy(error = "No internet connection. Please check your network and try again.") }
                        return@launch
                    }

                    Log.d("PlaylistModeScreen", "Internet connection available, proceeding with login")
                    Log.d("PlaylistModeScreen", "authUseCase.ensureValidSession()::${authUseCase.ensureValidSession()}")
                    val email = sharedPreferencesManager?.getStringData(context, EMAIL)
                    val password = sharedPreferencesManager?.getStringData(context, PASSWORD)
                    Log.d("PlaylistModeScreen", "Starting login... email::$email && password::: $PASSWORD")
                    if (!email.isNullOrBlank() && !password.isNullOrBlank()) {
                        signOut(context)
                        getRefreshAccessToke(context, email, password)
                    }
                    else {
                        Log.e("AppViewModel", "No stored credentials found for refresh")
                        _uiState.update { it.copy(error = "No stored credentials found. Please sign in again.") }
                    }
                }
                catch (e: Exception)
                {
                    e.printStackTrace()
                }
            }

        }
    }
    fun startPeriodicLocalStorageCheck(context: Context) {
        viewModelScope.launch {
            while (isActive) {
                loadLocalStorageDataFromScheduleOrPlaylist(context)
                delay(5000) // check every 5 seconds
            }
        }
    }


    fun startPeriodicLoginSessionCheck(context: Context) {
        viewModelScope.launch {
            if (uiState.value.screen== Screen.Player){
                while (isActive) {
                    if (!isInternetConnected()) {
                        Log.w("AppViewModel", "No internet connection available, skipping login attempt")
                        _uiState.update { it.copy(error = "No internet connection. Please check your network and try again.") }
                        return@launch
                    }
                    Log.d("PlaylistModeScreen", "Starting login check... again")
                    Log.d("PlaylistModeScreen", "authUseCase.ensureValidSession()::${authUseCase.ensureValidSession()}")
                    if (!authUseCase.ensureValidSession()){
                        val email = sharedPreferencesManager?.getStringData(context, EMAIL)
                        val password = sharedPreferencesManager?.getStringData(context, PASSWORD)
                        if (!email.isNullOrBlank() && !password.isNullOrBlank()) {
                            signOut(context)
                            getRefreshAccessToke(context, email, password)
                        }
                        else {
                            Log.e("AppViewModel", "No stored credentials found for refresh")
                            _uiState.update { it.copy(error = "No stored credentials found. Please sign in again.") }
                        }
                    }
                    delay(30000) // check every 30 seconds
                }
            }
        }
    }

    fun loadLocalStorageDataFromScheduleOrPlaylist(context: Context){
         viewModelScope.launch {
             try {
                 if (sharedPreferencesManager == null) {
                     Log.w("AppViewModel", "SharedPreferencesManager is null, cannot load from StorageDataFromScheduleOrPlaylist")
                     return@launch
                 }
                 // Check if we have stored playlist data
                 val scheduleJsonConfig = sharedPreferencesManager.getScheduleJsonConfig(context)
                 // Check if we have stored playlist data
                 val playlistConfig = sharedPreferencesManager.getPlaylistConfig(context)
                 val downloadStatus = sharedPreferencesManager.getDownloadStatus(context)
                 val scheduleDownloadStatus = sharedPreferencesManager.getScheduleDownloadStatus(context)

                 Log.d("AppViewModel", "loadLocalStorageDataFromScheduleOrPlaylist SharedPreferences check - Config: ${scheduleJsonConfig != null}, Download: $downloadStatus")
               /*  var storedConfig :PlaylistConfig?= null
                 storedConfig = if (scheduleJsonConfig!=null){
                     getScheduleJsonConfig(scheduleJsonConfig,playlistConfig)
                 } else{
                     playlistConfig
                 }*/
                 println("scheduleJsonConfig::$scheduleJsonConfig")
                 println("scheduleJsonConfig::"+ Gson().toJson(scheduleJsonConfig))
                 println("playlistConfig::"+ Gson().toJson(playlistConfig))
                 println("playlistConfig::$playlistConfig")

                 val storedConfig =getScheduleJsonConfig(scheduleJsonConfig,playlistConfig)

                 println("storedConfig::$storedConfig")
                 println("storedConfig::"+ Gson().toJson(storedConfig))

                 if (storedConfig != null && (downloadStatus || scheduleDownloadStatus)) {
                     Log.d("AppViewModel", "loadLocalStorageDataFromScheduleOrPlaylistFound stored Schedule Json with ${storedConfig!!.playlist.size} containers")


                     if (storedConfig.playlist.isNullOrEmpty()||storedConfig.playlist[0].playlist.isNullOrEmpty()){//each event have only playlist cant multiple playlist
                         _uiState.update { it.copy(
                             isPlaylistMode = false,
                             playerContainers = emptyList(),
                             playlistConfig = null,
                             playlistScheduleJsonConfig = null,
                             playlistId = "",
                             playlist_update_timestamp = "",
                             downloadCompleted = false,
                             isDownloading = false,
                             downloadProgress = null
                         ) }
                         return@launch
                     }
                     // Log playlist details for debugging
                     storedConfig.playlist.forEachIndexed { index, container ->
                         Log.d("AppViewModel", "loadLocalStorageDataFromScheduleOrPlaylistContainer $index: Schedule events size = ${container.playlist?.size ?: "null"}")
                         if (container.playlist.isNullOrEmpty()) {
                             Log.w("AppViewModel", "loadLocalStorageDataFromScheduleOrPlaylist Container $index has null or empty playlist!")
                         }
                     }

                     // Use stored playlist if available and download is completed
                     val validContainers = storedConfig.playlist.filterNotNull().filter { container ->
                         container.playlist?.isNotEmpty() == true
                     }

                     Log.d("AppViewModel", "loadLocalStorageDataFromScheduleOrPlaylist Filtered containers: ${validContainers.size} out of ${storedConfig.playlist.size}")

                     if (validContainers.isNotEmpty()) {
                         val currentState = _uiState.value

                         println("currentState.playlistConfig::"+ Gson().toJson(currentState.playlistConfig))

                         println("storedConfig::"+storedConfig)
                         if (currentState.playlistConfig==null){
                             _uiState.update {
                                 it.copy(
                                     playlistConfig = storedConfig,
                                     playerContainers = validContainers,
                                     isPlaylistMode = true,
                                     downloadCompleted = true
                                 )
                             }
                         }

                         // ✅ Only update if playlistConfig actually changed
                         if (currentState.playlistConfig!=null&&currentState.playlistConfig != storedConfig) {
                             _uiState.update {
                                 it.copy(
                                     playlistConfig = storedConfig,
                                     playerContainers = validContainers,
                                     isPlaylistMode = true,
                                     downloadCompleted = false,
                                     isDownloading = false,
                                 )
                             }
                             Log.d("AppViewModel", "Updated playlist in UI state with ${validContainers.size} containers")
                         } else {
                             Log.d("AppViewModel", "No playlist change detected → skip UI update")
                         }
                         updateScreenMode()
                     }

                 }
                 else {
                     Log.d("AppViewModel", "📱 No stored playlist Changes found or download not completed")
                     Log.d("AppViewModel", "   - Stored config: ${storedConfig != null}")
                     Log.d("AppViewModel", "   - Download status: $downloadStatus")
                     if (storedConfig!=null){
                         _uiState.update {
                             it.copy(
                                 playlistConfig = storedConfig,
                                 playerContainers = storedConfig?.playlist ?:emptyList() ,
                                 isPlaylistMode = true,
                                 downloadCompleted = false,
                                 isDownloading = false,
                             )
                         }
                     }
                     else{
                         _uiState.update { it.copy(
                             isPlaylistMode = false,
                             playerContainers = emptyList(),
                             playlistConfig = null,
                             playlistScheduleJsonConfig = null,
                             playlistId = "",
                             playlist_update_timestamp = "",
                             downloadCompleted = false,
                             isDownloading = false,
                             downloadProgress = null
                         ) }
                     }
/*
                     _uiState.update { it.copy(
                         isPlaylistMode = false,
                         playerContainers = emptyList(),
                         playlistConfig = null,
                         playlistScheduleJsonConfig = null,
                         playlistId = "",
                         playlist_update_timestamp = "",
                         downloadCompleted = false,
                         isDownloading = false,
                         downloadProgress = null
                     ) }
*/

                 }

             }
             catch (e: Exception){
                 e.printStackTrace()
             }
         }
     }



    fun startPlaylistDownload(context: Context?, playlistConfig: PlaylistConfig? = null) {
        val config = playlistConfig ?: _uiState.value.playlistConfig
        if (config == null || context == null || sharedPreferencesManager == null || fileDownloadManager == null) return
        updatePlaylistDownloadingStatus(context, DownloadingStatus.Start.toString())
        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isDownloading = true, downloadCompleted = false) }
                updatePlaylistDownloadingStatus(context, DownloadingStatus.Downloading.toString())
                // Download all files
                val success = fileDownloadManager.downloadPlaylistFiles(context, config) { progress ->
                    _uiState.update { it.copy(downloadProgress = progress) }

                }

                if (success) {
                    // Save playlist config to SharedPreferences
                    sharedPreferencesManager.savePlaylistConfig(context, config)
                    sharedPreferencesManager.saveDownloadStatus(context, true)
                    updatePlaylistDownloadingStatus(context, DownloadingStatus.Completed.toString())
                    // Update UI state
                    _uiState.update { it.copy(
                        isDownloading = false,
                        downloadCompleted = true,
                        downloadProgress = null
                    ) }

                    // Reload playlist with local file paths
                    reloadPlaylistWithLocalFiles(context, config)
                } else {
                    updatePlaylistDownloadingStatus(context, DownloadingStatus.Failed.toString())
                    _uiState.update { it.copy(
                        isDownloading = false,
                        error = "Failed to download playlist files"
                    ) }
                }

            } catch (e: Exception) {
                updatePlaylistDownloadingStatus(context, DownloadingStatus.Failed.toString())
                _uiState.update { it.copy(
                    isDownloading = false,
                    error = "Download error: ${e.message}"
                ) }
            }
        }
    }
    fun startScheduleJsonPlaylistDownload(context: Context?, playlistScheduleJsonConfig: ScheduleJsonConfig? = null) {
        val config = playlistScheduleJsonConfig ?: _uiState.value.playlistScheduleJsonConfig
        if (config == null || context == null || sharedPreferencesManager == null || fileDownloadManager == null) return
        updateScheduleDownloadingStatus(context, DownloadingStatus.Start.toString())
        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isDownloading = true, downloadCompleted = false) }
                updateScheduleDownloadingStatus(context, DownloadingStatus.Downloading.toString())
                // Download all files
                val success = fileDownloadManager.downloadScheduleJsonPlaylistFiles(context, config) { progress ->
                    _uiState.update { it.copy(downloadProgress = progress) }
                }
                
                if (success) {
                    // Save playlist config to SharedPreferences
                    println("Schedule Json Cofige file::$config")
                    sharedPreferencesManager.saveScheduleJsonConfig(context, config)
                    sharedPreferencesManager.saveScheduleDownloadStatus(context, true)
                    updateScheduleDownloadingStatus(context, DownloadingStatus.Completed.toString())
                    // Update UI state
                    _uiState.update { it.copy(
                        isDownloading = false,
                        downloadCompleted = true,
                        downloadProgress = null
                    ) }
                    
                    // Reload playlist with local file paths
                    reloadScheduleJsonPlaylistWithLocalFiles(context, config)
                } else {
                    updateScheduleDownloadingStatus(context, DownloadingStatus.Failed.toString())
                    _uiState.update { it.copy(
                        isDownloading = false,
                        error = "Failed to download Schedule Jsons files"
                    ) }
                }
                
            } catch (e: Exception) {
                e.printStackTrace()
                updateScheduleDownloadingStatus(context, DownloadingStatus.Failed.toString())
                _uiState.update { it.copy(
                    isDownloading = false,
                    error = "Download Schedule Jsons error: ${e.message}"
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

                // Log playlist details for debugging
                updatedConfig.playlist.forEachIndexed { index, container ->
                    Log.d("AppViewModel", "Updated Container $index: playlist size = ${container.playlist?.size ?: "null"}")
                    if (container.playlist.isNullOrEmpty()) {
                        Log.w("AppViewModel", "Updated Container $index has null or empty playlist!")
                    }
                }

                val validContainers = updatedConfig.playlist.filterNotNull().filter { container ->
                    container.playlist?.isNotEmpty() == true
                }
                Log.d("AppViewModel", "Updated filtered containers: ${validContainers.size} out of ${updatedConfig.playlist.size}")

                _uiState.update { it.copy(
                    playlistConfig = updatedConfig,
                    playerContainers = validContainers, // Filter out containers with null/empty playlists
                    isPlaylistMode = true
                ) }

                Log.d("AppViewModel", "🎬 DOWNLOAD COMPLETED! Ready to play content with ${validContainers.size} containers")

                // Update screen mode automatically
                updateScreenMode()

                // Save updated config to SharedPreferences
                sharedPreferencesManager.savePlaylistConfig(context, updatedConfig)

            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Error updating playlist paths: ${e.message}") }
            }
        }
    }
    private fun reloadScheduleJsonPlaylistWithLocalFiles(context: Context, config: ScheduleJsonConfig) {
        if (fileDownloadManager == null || sharedPreferencesManager == null) return
        
        viewModelScope.launch {
            try {
                val downloadDir = fileDownloadManager.getScheduleDownloadDirectory(context)
                val updatedConfig = updateScheduleJsonPlaylistWithLocalPaths(config, downloadDir)
                
                // Log playlist details for debugging
                updatedConfig.schedule_json!!.forEachIndexed { index, container ->
                    Log.d("AppViewModel", "Updated Container $index: Schedule Events size = ${container.events?.size ?: "null"}")
                    if (container.events.isNullOrEmpty()) {
                        Log.w("AppViewModel", "Updated Schedule Container $index has null or empty Schedule Jsons!")
                    }
                }
                
                val validEventContainers = updatedConfig.schedule_json.filterNotNull().filter { container ->
                    container.events?.isNotEmpty() == true
                }
                Log.d("AppViewModel", "Schedule Updated filtered containers: ${validEventContainers.size} out of ${updatedConfig.schedule_json.size}")
                
                _uiState.update { it.copy(
                    playlistScheduleJsonConfig = updatedConfig,
                  //  playerContainers = validContainers, // Filter out containers with null/empty playlists
                    isPlaylistMode = true
                ) }
                
                Log.d("AppViewModel", "🎬 Schedule DOWNLOAD COMPLETED! Ready to play content with ${validEventContainers.size} containers")
                
                // Update screen mode automatically
               // updateScreenMode()
                
                // Save updated config to SharedPreferences
                sharedPreferencesManager.saveScheduleJsonConfig(context, updatedConfig)

                
            } catch (e: Exception) {
                e.printStackTrace()
                _uiState.update { it.copy(error = "Schedule Error updating playlist paths: ${e.message}") }
            }
        }
    }
    private fun updateScheduleJsonPlaylistWithLocalPaths(
        config: ScheduleJsonConfig,
        downloadDir: File?
    ): ScheduleJsonConfig {
        if (downloadDir == null) return config
        println("ScheduleJsonConfig Data::$config")
        val updatedScheduleJsonPlaylist = config.schedule_json!!.map { scheduleJson ->
            val updatedEvents = scheduleJson.events.map { event ->
                val updatedSchedulePlaylist = event.playlist_content?.playlist?.map { item ->
                    when (item.type!!.lowercase()) {
                        "image", "video" -> {
                            val filename = getFilenameFromUrl(
                                item.url!!,
                                if (item.type!!.lowercase() == "image") "png" else "mp4"
                            )
                            val localFile = File(downloadDir, filename)
                            if (localFile.exists()) {
                                item.copy(url = localFile.absolutePath)
                            } else {
                                item
                            }
                        }
                        "webview", "webpage", "htmlpackage" -> {
                            // For webview/webpage/htmlpackage items, keep the original URL as they don't need local file replacement
                            item
                        }
                        else -> item
                    }
                } ?: emptyList()
                println("updatedSchedulePlaylist::$updatedSchedulePlaylist")
                // ✅ return updated Event with all required parameters
                event.copy(
                    playlist_content = event.playlist_content?.copy(
                        playlist = updatedSchedulePlaylist
                    ),
                    repeated = event.repeated ?: "" // Provide default value if null
                )
            }
            // ✅ return updated ScheduleJson with updated events
            scheduleJson.copy(events = updatedEvents)
        }
        return config.copy(schedule_json = updatedScheduleJsonPlaylist)
    }

    private fun updatePlaylistWithLocalPaths(config: PlaylistConfig, downloadDir: File?): PlaylistConfig {
        if (downloadDir == null) return config
        
        val updatedPlaylist = config.playlist.map { container ->
            val updatedContainerPlaylist = container.playlist.map { item ->
                when (item.type!!.lowercase()) {
                    "image", "video" -> {
                        val filename = getFilenameFromUrl(item.url!!, if (item.type.lowercase() == "image") "png" else "mp4")
                        val localFile = File(downloadDir, filename)
                        if (localFile.exists()) {
                            item.copy(url = localFile.absolutePath)
                        } else {
                            item
                        }
                    }
                    "webview", "webpage", "htmlpackage" -> {
                        // For webview/webpage/htmlpackage items, keep the original URL as they don't need local file replacement
                        item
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
    fun clearDownloadedDataStatus(context: Context) {

        viewModelScope.launch {
            try {

                _uiState.update { it.copy(
                    downloadCompleted = false,
                    downloadProgress = null,
                    isDownloading = false
                ) }


            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Error clearing data: ${e.message}") }
            }
        }
    }
    fun clearDownloadedData(context: Context) {
        if (fileDownloadManager == null || sharedPreferencesManager == null) return
        
        viewModelScope.launch {
            try {
                fileDownloadManager.clearDownloadedFiles(context)
                sharedPreferencesManager.clearPlaylistData(context)
                
                // Also clear the playlist timestamp
               // clearPlaylistTimestamp(context)
                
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
    fun clearDownloadedScheduleData(context: Context) {
        if (fileDownloadManager == null || sharedPreferencesManager == null) return

        viewModelScope.launch {
            try {
                fileDownloadManager.clearScheduleDownloadedFiles(context)
                sharedPreferencesManager.clearSchedulePlaylistData(context)

                // Also clear the playlist timestamp
              //  clearPlaylistTimestamp(context)

                _uiState.update { it.copy(
                    downloadCompleted = false,
                    downloadProgress = null,
                    isDownloading = false
                ) }

                // Reload playlist from repository
                startPeriodicLocalStorageCheck(context)

            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Error clearing data: ${e.message}") }
            }
        }
    }



    /**
     * Starts periodic telemetry data insertion every 60 seconds
     * This method collects device storage, memory, and timestamp data
     * and sends it to Supabase via the AuthUseCase
     */
    fun startTelemetryDataInsertion(context: Context, location: JsonObject?) {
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
            if (!isInternetConnected()) {
                Log.w("AppViewModel", "No internet connection available, skipping login attempt")
                _uiState.update { it.copy(error = "No internet connection. Please check your network and try again.") }
                return@launch
            }
            while (true) {
                try {
                    Log.d("AppViewModel", "Getting startTelemetryDataInsertion ensureValidSession: ${authUseCase.ensureValidSession()}")

                    if (!authUseCase.ensureValidSession()){
                        val email = sharedPreferencesManager?.getStringData(context, EMAIL)
                    val password = sharedPreferencesManager?.getStringData(context, PASSWORD)
                    if (!email.isNullOrBlank() && !password.isNullOrBlank()) {
                        getRefreshAccessToke(context, email, password)
                    } else {
                        Log.e("AppViewModel", "No stored credentials found for refresh")
                        _uiState.update { it.copy(error = "No stored credentials found. Please sign in again.") }
                    }
                    }
                    // Collect device telemetry data
                    val availableStorage = DeviceInfoUtils.getAvailableStorageGB()
                    val availableMemory = DeviceInfoUtils.getAvailableMemoryGB(context)
                    val currentTimestamp = DeviceInfoUtils.getCurrentTimestamp()
                    val screenResulution = DeviceInfoUtils.getScreenResolutionJson(context as Activity)


                     val organizationId=sharedPreferencesManager?.getOrganizationId(context)

                    println("current user info organizationId::$organizationId")
                    println("screenResulution::$screenResulution")
                    println("location::$location")
                    println("organizationId::$organizationId")
                    
                    println("Collected telemetry data - Storage: ${availableStorage}GB, Memory: ${availableMemory}GB, Time: $currentTimestamp")
                    if (organizationId!=null){
                        // Create DeviceTelemetry object with fallback for null location
                        val telemetryData = DeviceTelemetry(
                            device_id = deviceId,
                            last_connected = currentTimestamp,
                            memory = availableMemory,
                            storage = availableStorage,
                            location = location, // Use descriptive fallback if location is null
                            screen_resolution = screenResulution,
                            organisation_id = organizationId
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
                    }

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
     * Tries to parse playlist data using fallback methods when the standard parsing fails
     * This handles cases where the server response structure might be different
     */
    private fun tryFallbackPlaylistParsing(jsonString: String): PlaylistConfig? {
        return try {
            Log.d("AppViewModel", "🔄 Attempting fallback parsing...")
            
            // Try to parse as a simple list of items
            val gson = Gson()
            
            // First, try to parse as a simple object with a playlist array
            val jsonObject = org.json.JSONObject(jsonString)
            if (jsonObject.has("playlist")) {
                val playlistArray = jsonObject.getJSONArray("playlist")
                val items = mutableListOf<PlaylistItem>()
                
                for (i in 0 until playlistArray.length()) {
                    val itemObj = playlistArray.getJSONObject(i)
                    val item = PlaylistItem(
                        name = itemObj.optString("name", ""),
                        subTitle = itemObj.optString("subTitle", ""),
                        url = itemObj.optString("url", ""),
                        thumbnailImage = itemObj.optString("thumbnailImage", ""),
                        type = itemObj.optString("type", "image"),
                        duration = itemObj.optString("duration", "10"),
                        resize_mode = itemObj.optString("resize_mode", ""),
                        orientation = itemObj.optString("orientation", ""),
                        deviceId = itemObj.optString("deviceId", ""),
                        lastModified = itemObj.optString("lastModified", ""),
                        priority_order = itemObj.optInt("priority_order", 0)
                    )
                    items.add(item)
                }
                
                if (items.isNotEmpty()) {
                    Log.d("AppViewModel", "✅ Fallback parsing successful: ${items.size} items")
                    
                    // Create a full-screen container with the parsed items
                    val container = PlayerContainer(
                        pos_x = 0,
                        pos_y = 0,
                        pos_z = 0,
                        player_width = 1920, // Default width
                        player_height = 1080, // Default height
                        playlist = items,
                        id = 0
                    )
                    
                    return PlaylistConfig(
                        player_type = "fallback",
                        version = 1,
                        playlist = listOf(container)
                    )
                }
            }
            
            Log.w("AppViewModel", "❌ Fallback parsing failed")
            null
            
        } catch (e: Exception) {
            Log.e("AppViewModel", "❌ Error in fallback parsing: ${e.message}", e)
            null
        }
    }
    
    /**
     * Converts the server playlist response to the format our app expects
     * The server sends a flat list of items, but our app expects PlayerContainer objects with positioning
     */
    private fun convertServerResponseToAppFormat(serverConfig: ServerPlaylistConfig): PlaylistConfig {
        val screenWidth = serverConfig.playlist_width
        val screenHeight = serverConfig.playlist_height
        
        // Create a single container that covers the full screen
        val fullScreenContainer = PlayerContainer(
            pos_x = 0,
            pos_y = 0,
            pos_z = 0,
            player_width = screenWidth,
            player_height = screenHeight,
            playlist = serverConfig.playlist,
            id = 0
        )
        
        Log.d("AppViewModel", "🔄 Converted server response to app format:")
        Log.d("AppViewModel", "   - Screen dimensions: ${screenWidth}x${screenHeight}")
        Log.d("AppViewModel", "   - Items: ${serverConfig.playlist.size}")
        Log.d("AppViewModel", "   - Container: ${fullScreenContainer.pos_x},${fullScreenContainer.pos_y} ${fullScreenContainer.player_width}x${fullScreenContainer.player_height}")
        
        return PlaylistConfig(
            player_type = "fullscreen",
            version = 1,
            playlist = listOf(fullScreenContainer)
        )
    }
    
    /**
     * Safely compares two playlists to determine if they are different
     * This method avoids using hashCode() which can crash with null fields
     */
    private fun isPlaylistDifferent(current: List<PlayerContainer>?, new: List<PlayerContainer>?): Boolean {
        try {
            // If either playlist is null, consider them different
            if (current == null && new == null) return false
            if (current == null || new == null) return true
            
            // If sizes are different, they're definitely different
            if (current.size != new.size) return true
            
            // Compare each container's basic properties (avoiding null fields)
            for (i in current.indices) {
                val currentContainer = current.getOrNull(i)
                val newContainer = new.getOrNull(i)
                
                if (currentContainer == null || newContainer == null) return true
                
                // Compare basic properties that are less likely to be null
                if (currentContainer.pos_x != newContainer.pos_x ||
                    currentContainer.pos_y != newContainer.pos_y ||
                    currentContainer.pos_z != newContainer.pos_z ||
                    currentContainer.player_width != newContainer.player_width ||
                    currentContainer.player_height != newContainer.player_height ||
                    currentContainer.id != newContainer.id) {
                    return true
                }
                
                // Compare playlist sizes (avoiding null playlist fields)
                val currentPlaylistSize = currentContainer.playlist?.size ?: 0
                val newPlaylistSize = newContainer.playlist?.size ?: 0
                if (currentPlaylistSize != newPlaylistSize) return true
            }
            
            return false
        } catch (e: Exception) {
            Log.e("AppViewModel", "Error comparing playlists: ${e.message}", e)
            // If there's any error in comparison, assume they're different to be safe
            return true
        }
    }
    
    /**
     * Automatically determines and sets the appropriate screen mode based on current state
     * This method is called when the app state changes to ensure proper mode switching
     * Note: Does not override the current screen if user is in Settings
     */
    private fun updateScreenMode() {
        val currentState = _uiState.value
        
        // Don't override screen if user is currently in Settings
        if (currentState.screen == Screen.Settings) {
            Log.d("AppViewModel", "🔄 Skipping screen mode update - user is in Settings")
            return
        }
        
        when {
            // If we have a valid playlist and download is completed, use playlist mode
            currentState.isPlaylistMode && 
            currentState.playerContainers.isNotEmpty() && 
            currentState.downloadCompleted -> {
                Log.d("AppViewModel", "🔄 Auto-switching to PLAYLIST MODE (${currentState.playerContainers.size} containers ready)")
                _uiState.update { it.copy(screen = Screen.Player) }
            }
            
            // If no playlist or download not completed, use single player mode
            !currentState.isPlaylistMode || 
            currentState.playerContainers.isEmpty() || 
            !currentState.downloadCompleted -> {
                Log.d("AppViewModel", "🔄 Auto-switching to SINGLE PLAYER MODE")
                _uiState.update { it.copy(
                    screen = Screen.Player,
                    isPlaylistMode = false
                ) }
            }
        }
    }

    /**
     * Cleanup method to be called when the ViewModel is cleared
     */
    override fun onCleared() {
        super.onCleared()
        stopTelemetryDataInsertion()
        println("AppViewModel cleared, telemetry stopped")
        viewModelScope.launch{
            authUseCase.stopDeviceSubscription()
            supabaseRealTimeRepository.unsubscribeAll() // ✅ clean up channels when VM is destroyed
        }

    }

    /**
     * Navigates to the settings screen
     */
    fun navigateToSettings() {
        // Store current screen as previous before navigating to settings
        val currentScreen = _uiState.value.screen
        _previousScreen.value = currentScreen
        println("Navigating to Settings from: $currentScreen (stored as previous)")
        _uiState.update { it.copy(screen = Screen.Settings) }
        Log.d("AppViewModel", "Navigating to Settings screen")
    }
    
    /**
     * Triggers remote navigation event
     * This is called when remote navigation keys are pressed in MainActivity
     */
    fun triggerRemoteNavigation(keyType: String = "UNKNOWN") {
        Log.d("AppViewModel", "Remote navigation triggered - key: $keyType, setting to true")
        _remoteNavigationKeyType.value = keyType
        _remoteNavigationTriggered.value = true
        
        // Reset after a longer delay to ensure LaunchedEffect has time to process
        viewModelScope.launch {
            delay(500) // Increased from 100ms to 500ms
            Log.d("AppViewModel", "Remote navigation triggered - resetting to false")
            _remoteNavigationTriggered.value = false
            _remoteNavigationKeyType.value = null
        }
    }

    /**
     * Manually checks playlist update status and logs current state
     * Useful for debugging timestamp comparison issues
     */
    fun checkPlaylistUpdateStatus(context: Context) {
        val storedTimestamp = getStoredPlaylistTimestamp(context)
        val currentPlaylistId = _uiState.value.playlistId
        val currentTimestamp = _uiState.value.playlist_update_timestamp
        
        Log.d("AppViewModel", "🔍 Playlist Update Status Check:")
        Log.d("AppViewModel", "   - Stored Timestamp: '$storedTimestamp'")
        Log.d("AppViewModel", "   - Current Playlist ID: '$currentPlaylistId'")
        Log.d("AppViewModel", "   - Current Timestamp: '$currentTimestamp'")
        Log.d("AppViewModel", "   - Is Playlist Mode: ${_uiState.value.isPlaylistMode}")
        Log.d("AppViewModel", "   - Containers Count: ${_uiState.value.playerContainers.size}")
        Log.d("AppViewModel", "   - Download Completed: ${_uiState.value.downloadCompleted}")
    }
    
    /**
     * Gets the stored playlist update timestamp from SharedPreferences
     */
    fun getStoredPlaylistTimestamp(context: Context): String? {
        return sharedPreferencesManager?.getStringData(context, "playlist_update_timestamp")
    }
    
    /**
     * Saves the playlist update timestamp to SharedPreferences
     */
    fun savePlaylistTimestamp(context: Context, timestamp: String) {
        sharedPreferencesManager?.saveStringData(context, "playlist_update_timestamp", timestamp)
        Log.d("AppViewModel", "💾 Saved playlist timestamp: $timestamp")
    }
    
    /**
     * Clears the stored playlist timestamp from SharedPreferences
     */
    fun clearPlaylistTimestamp(context: Context) {
        sharedPreferencesManager?.clearStringData(context, "playlist_update_timestamp")
        Log.d("AppViewModel", "🧹 Cleared playlist timestamp")
    }
    
    /**
     * Checks if playlist needs to be updated by comparing timestamps
     */
    fun isPlaylistUpdateNeeded(context: Context, newTimestamp: String): Boolean {
        val storedTimestamp = getStoredPlaylistTimestamp(context) ?: ""
        val needsUpdate = newTimestamp.isNotEmpty() && newTimestamp != storedTimestamp
        
        Log.d("AppViewModel", "🕐 Playlist update check - New: '$newTimestamp', Stored: '$storedTimestamp', Needs Update: $needsUpdate")
        
        return needsUpdate
    }
    

}