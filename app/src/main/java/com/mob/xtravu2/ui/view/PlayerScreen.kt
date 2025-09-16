package com.mob.xtravu2.ui.view

/*
 * PlayerScreen - Handles both Playlist Mode and Single Player Mode
 * 
 * SETTINGS BUTTON BEHAVIOR:
 * The settings button is hidden by default and appears when triggered by user interaction.
 * When shown, the settings button appears in the top-right corner and automatically hides after 20 seconds.
 * 
 * TOUCH FUNCTIONALITY:
 * Touch anywhere on the screen to show the settings button.
 * The button will appear and auto-hide after 20 seconds.
 * 
 * REMOTE NAVIGATION SUPPORT:
 * Remote navigation is automatically handled through the AppViewModel.
 * When remote navigation keys (DPAD_UP, DPAD_DOWN, DPAD_LEFT, DPAD_RIGHT, DPAD_CENTER)
 * are pressed in MainActivity, the AppViewModel triggers a remote navigation event.
 * The PlayerScreen listens to this event and automatically shows the settings button.
 * 
 * MANUAL OVERRIDE (Optional):
 * Call showSettingsButtonOnActionBarVisible() to manually show the settings button
 * Call hideSettingsButtonOnActionBarHidden() to manually hide the settings button
 */

import android.Manifest
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mob.xtravu2.ui.viewmodel.AppViewModel
import com.mob.xtravu2.utils.DeviceInfoUtils.toGsonObject
import com.mob.xtravu2.utils.FileDownloadManager
import com.mob.xtravu2.utils.ImmersiveModeUtils
import com.mob.xtravu2.utils.LocationHelper
import com.mob.xtravu2.utils.NetworkMonitor
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import org.json.JSONObject

@Composable
fun PlayerScreen(viewModel: AppViewModel) {
    val state = viewModel.uiState.collectAsState().value
    println("state player content::"+state.playerContainers)
    PlaylistModeScreen(viewModel = viewModel)
    // Show playlist mode by default if available
    /*if (state.isPlaylistMode && state.playerContainers.isNotEmpty()) {
        PlaylistModeScreen(viewModel = viewModel)
    } else {
       // SinglePlayerModeScreen(viewModel = viewModel)
        PlaylistModeScreen(viewModel = viewModel)
    }*/
}

@Composable
fun PlaylistModeScreen(viewModel: AppViewModel) {
    val state = viewModel.uiState.collectAsState().value
    val context = LocalContext.current
    val activity = LocalContext.current as ComponentActivity
    val locationHelper = remember { LocationHelper(activity) }
    val scope = rememberCoroutineScope()
    var showProgressbarSetting by remember { mutableStateOf(false) }


    // State to control download progress bar visibility - removed duplicate state
    
    // State to control settings button visibility
    var showSettingsButton by remember { mutableStateOf(false) }
    var settingsButtonTimeoutJob by remember { mutableStateOf<Job?>(null) }
    var shouldAutoClickSettings by remember { mutableStateOf(false) }





    
    // Function to show settings button temporarily
    fun showSettingsButtonTemporarily() {
        Log.d("PlaylistModeScreen", "showSettingsButtonTemporarily called, current state: $showSettingsButton")
        showSettingsButton = true
        settingsButtonTimeoutJob?.cancel()
        settingsButtonTimeoutJob = scope.launch {
            delay(20000) // Hide after 20 seconds
            showSettingsButton = false
            Log.d("PlaylistModeScreen", "Settings button hidden after timeout")
        }
        Log.d("PlaylistModeScreen", "Settings button shown, will hide in 20 seconds")
    }

    // Listen to remote navigation events from AppViewModel
    val remoteNavigationTriggered = viewModel.remoteNavigationTriggered.collectAsState().value
    val remoteNavigationKeyType = viewModel.remoteNavigationKeyType.collectAsState().value
    
    // Listen to connectivity state changes
    val isConnected = state.isConnected


    // Handle remote navigation events from AppViewModel
    LaunchedEffect(remoteNavigationTriggered, remoteNavigationKeyType) {
        Log.d("PlaylistModeScreen", "LaunchedEffect triggered - remoteNavigationTriggered: $remoteNavigationTriggered, keyType: $remoteNavigationKeyType")
        if (remoteNavigationTriggered) {
            Log.d("PlaylistModeScreen", "Remote navigation detected, showing settings button")
            
            // Only auto-click if OK button (DPAD_CENTER) was pressed
            if (remoteNavigationKeyType == "DPAD_CENTER") {
                Log.d("PlaylistModeScreen", "OK button pressed - will auto-click settings")
                shouldAutoClickSettings = true
            } else {
                Log.d("PlaylistModeScreen", "Navigation key pressed (${remoteNavigationKeyType}) - will only show settings button")
                shouldAutoClickSettings = false
            }
            
            showSettingsButtonTemporarily()
        }
    }
    
    // Monitor connectivity changes for UI updates
    LaunchedEffect(isConnected) {
        Log.d("PlaylistModeScreen", "Connectivity state changed: $isConnected")
        if (isConnected) {
            Log.d("PlaylistModeScreen", "Internet connectivity restored")
        } else {
            Log.d("PlaylistModeScreen", "Internet connectivity lost")
        }
    }

    
    // Auto-click settings button when it becomes visible and auto-click flag is set
    LaunchedEffect(showSettingsButton, shouldAutoClickSettings) {
        if (showSettingsButton && shouldAutoClickSettings) {
            Log.d("PlaylistModeScreen", "Auto-clicking settings button")
            delay(100) // Small delay to ensure button is fully rendered
            viewModel.navigateToSettings()
            shouldAutoClickSettings = false // Reset flag
        }
    }
    
    // Debug: Log settings button state changes
    LaunchedEffect(Unit) {
        showProgressbarSetting=viewModel.getShowProgressBarSetting(context)

    }
    
    // Progress bar visibility is now controlled directly by state.isDownloading
    
    // Enable immersive mode when playlist mode is active
    LaunchedEffect(Unit) {
        // Add a small delay to ensure activity is fully initialized
        kotlinx.coroutines.delay(100)
        try {
            ImmersiveModeUtils.enableStickyImmersiveMode(activity)
            // Ensure screen stays awake when player is active
            activity.window.addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
            android.util.Log.d("PlaylistModeScreen", "Screen awake flag set for player mode")
        } catch (e: Exception) {
            // Log error but don't crash
            android.util.Log.e("PlaylistModeScreen", "Error enabling immersive mode: ${e.message}")
        }
    }
    
    // Ensure immersive mode is maintained and cleaned up properly
    DisposableEffect(Unit) {
        onDispose {
            // Keep immersive mode active when leaving playlist mode
        }
    }
    
    // Re-enable immersive mode when system UI becomes visible
    LaunchedEffect(Unit) {
        // Set up a periodic check to ensure immersive mode stays active
        while (true) {
            kotlinx.coroutines.delay(2000) // Check every 2 seconds to reduce overhead
            try {
                ImmersiveModeUtils.enableStickyImmersiveMode(activity)
            } catch (e: Exception) {
                // Log error but continue
                android.util.Log.e("PlaylistModeScreen", "Error in periodic immersive mode check: ${e.message}")
            }
        }
    }
    

    var locationJson by remember { mutableStateOf<JSONObject?>(null) }
    var shouldStartTelemetryWithoutLocation by remember { mutableStateOf(false) }

    // Runtime permission launcher for location
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions.values.any { it }
        Log.d("PlaylistModeScreen", "Location permissions result: $permissions")
        if (granted) {
            Log.d("PlaylistModeScreen", "Permissions granted, requesting location...")
            // Force a small delay to ensure permissions are fully processed
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                kotlinx.coroutines.delay(500)
                locationHelper.getLocationJson { json ->
                    Log.d("PlaylistModeScreen", "Location after permission grant: $json")
                    locationJson = json
                    Log.d("PlaylistModeScreen", "locationJson updated to: $locationJson")
                    
                    // After getting location, ensure download process is triggered
                    if (state.playlistConfig != null && !state.downloadCompleted && !state.isDownloading) {
                        Log.d("PlaylistModeScreen", "Triggering download after location obtained")
                        viewModel.startPlaylistDownload(context, state.playlistConfig)
                    }
                }
            }
        } else {
            Log.w("PlaylistModeScreen", "Location permissions denied")
        }
    }

    // Request location when Composable is first shown
    LaunchedEffect(Unit) {
        Log.d("PlaylistModeScreen", "Requesting location...")
        locationHelper.getLocationJson { json ->
            Log.d("PlaylistModeScreen", "Location callback received: $json")
            if (json == null) {
                // Location is null, likely due to missing permissions
                Log.d("PlaylistModeScreen", "Location is null, requesting permissions...")
                locationPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
            locationJson = json
        }
    }
    LaunchedEffect(state.isAuthenticated) {
        viewModel.getUserInfo(context)
    }

    // Start telemetry data insertion when device is paired and location is available
   /* LaunchedEffect(locationJson,state.isAuthenticated) {
        if (locationJson != null) {
            Log.d("PlaylistModeScreen", "Starting telemetry with location: $locationJson")
            startTelemetryDataInsertion(viewModel, context, locationJson!!.toGsonObject())
        } else {
            Log.d("PlaylistModeScreen", "Device paired but location not available yet, waiting...")
        }
    }*/
    
    // Start telemetry without location after timeout if device is paired
    LaunchedEffect(Unit,state.isAuthenticated) {
        Log.d("PlaylistModeScreen", "Location timeout reached, starting telemetry without location")
        try {
            shouldStartTelemetryWithoutLocation = true
            if(locationJson==null){
                startTelemetryDataInsertion(viewModel, context, null)
            }
            else{
                startTelemetryDataInsertion(viewModel, context, locationJson!!.toGsonObject())
            }

        }
        catch (e: Exception){
            e.printStackTrace()
        }
        delay(60000)

    }
    
    // Start download process when entering playlist mode if not already completed
    LaunchedEffect(state.playlistConfig) {
        if (state.playlistConfig != null
            && !state.downloadCompleted
            && !state.isDownloading) {
            Log.d("PlaylistModeScreen", "Starting playlist download...")
            viewModel.startPlaylistDownload(context, state.playlistConfig)
        }
    }

    // Start download process when entering playlist mode if not already completed
    LaunchedEffect(state.playlistScheduleJsonConfig) {
        if (state.playlistScheduleJsonConfig != null
            && !state.downloadCompleted
            && !state.isDownloading) {
            Log.d("PlaylistModeScreen", "Starting playlist download...")
            viewModel.startScheduleJsonPlaylistDownload(context, state.playlistScheduleJsonConfig)
        }
    }
    // check every time 30 seconds user session
    LaunchedEffect(key1 = Unit) {
        try {
            Log.d("PlaylistModeScreen", "Starting login check...")
            viewModel.startPeriodicLoginSessionCheck(context)
        }
        catch (e: Exception){
            e.printStackTrace()
        }
    }
    val deviceId = viewModel.getDeviceId(context)
    Log.d("PlaylistModeScreen", "Device ID: $deviceId")

    // Subscribe to device changes only once when the screen is displayed
    LaunchedEffect(deviceId, state.isAuthenticated, isConnected) {
        Log.d("PlaylistModeScreen", "state.isAuthenticated: ${state.isAuthenticated}, isConnected: $isConnected")
        if (deviceId.isNotEmpty() && isConnected) {
          viewModel.subscribeToCheckDevicesForPlaylistUpdate(context,deviceId)
           // viewModel.getPlaylistData(context,"24fffcda-8c8e-46fe-8f1d-fe25ec3a2392")
        }
    }

    // Re-subscribe when device comes back from sleep mode
    LaunchedEffect(Unit, state.isAuthenticated) {
        // Monitor app lifecycle and re-establish subscriptions when needed
        var consecutiveFailures = 0
        val maxFailures = 3
        
        while (true) {
            try {
                delay(30000) // Check every 30 seconds
                if (deviceId.isNotEmpty() && state.isAuthenticated) {
                    Log.d("PlaylistModeScreen", "Checking subscription health... (attempt ${consecutiveFailures + 1})")
                    viewModel.checkAndReconnectSubscriptions(context, deviceId)
                    consecutiveFailures = 0 // Reset on successful check
                } else {
                    Log.d("PlaylistModeScreen", "Skipping subscription check - deviceId: ${deviceId.isNotEmpty()}, authenticated: ${state.isAuthenticated}")
                }
            } catch (e: Exception) {
                e.printStackTrace()
                consecutiveFailures++
                Log.e("PlaylistModeScreen", "Error in subscription health check (failure $consecutiveFailures): ${e.message}", e)
                
                // If we have too many consecutive failures, increase the delay
                if (consecutiveFailures >= maxFailures) {
                    Log.w("PlaylistModeScreen", "Too many consecutive failures, increasing check interval to 2 minutes")
                    delay(120000) // Wait 2 minutes before next check
                    consecutiveFailures = 0 // Reset after extended delay
                }
            }
        }
    }


    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopDeviceSubscription()
        }
    }
    
    LaunchedEffect(deviceId, state.isAuthenticated, isConnected) {
        if (deviceId.isNotEmpty() && isConnected) {
            viewModel.getScheduleJsonPlaylist(context,deviceId)
        }
    }

    LaunchedEffect(deviceId, state.isAuthenticated, isConnected) {
        if (deviceId.isNotEmpty() && state.isAuthenticated && isConnected) {
            Log.d("PlaylistModeScreen", "Starting subscription for Schedule Json: $deviceId")
            viewModel.subscribeToCheckScheduleJsonUpdate(context, deviceId)
        } else {
            println("deviceId deviceIddeviceIddeviceIddeviceId::$deviceId")
            println("state.isAuthenticated::${state.isAuthenticated}")
            println("isConnected::${isConnected}")
            Log.w("PlaylistModeScreen", "Device ID is empty, not authenticated, or no connectivity - cannot subscribe to schedule")
        }
    }
    
    DisposableEffect(deviceId) {
        onDispose {
            Log.d("PlaylistModeScreen", "Stopping schedule subscription on dispose")
            viewModel.stopDeviceSubscriptionSchedule()
        }
    }


    // Debug: Log download state changes
    LaunchedEffect(state.isDownloading, state.downloadCompleted, state.downloadProgress) {
              Log.d("PlaylistModeScreen", "Download state changed - isDownloading: " +
                "${state.isDownloading}, completed: " +
                "${state.downloadCompleted}, progress:" +
                " ${state.downloadProgress}")

    }
    
    // Watch for download completion and playerContainers changes to trigger immediate UI refresh
    // Combined LaunchedEffect to avoid multiple effects and prevent unnecessary recreations
    LaunchedEffect(state.downloadCompleted, state.playerContainers) {
        Log.d("PlaylistModeScreen", "Download completion or playerContainers changed - completed: ${state.downloadCompleted}, containers: ${state.playerContainers.size}")
        
        // Force UI refresh when download completes or containers change
        if (state.downloadCompleted && state.playerContainers.isNotEmpty()) {
            Log.d("PlaylistModeScreen", "🎬 Download completed with ${state.playerContainers.size} containers - UI should refresh immediately")
            // The UI will automatically recompose due to state change - no need for additional calls
        } else if (state.playerContainers.isNotEmpty()) {
            Log.d("PlaylistModeScreen", "🎬 PlayerContainers updated - triggering immediate UI refresh")
            // This will cause the UI to recompose and show the MultiPlayerContainer
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        
        // Connectivity status indicator (for debugging)
    /*    Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 16.dp, start = 16.dp)
                .zIndex(1000f)
        ) {
            Column {
                Text(
                    text = if (isConnected) "🟢 Connected" else "🔴 Disconnected",
                    color = if (isConnected) Color.Green else Color.Red,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .background(
                            Color.Black.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(4.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
                
                // Test button for status check
            *//*    Column(
               verticalArrangement = Arrangement.spacedBy(4.dp)
                )
                {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Button(
                            onClick = { 
                                Log.d("PlaylistModeScreen", "Status check button clicked")
                                viewModel.checkSubscriptionStatus(deviceId)
                            },
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .size(height = 32.dp, width = 60.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Green.copy(alpha = 0.8f),
                                contentColor = Color.White
                            )
                        ) {
                            Text(
                                text = "Status",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    
                    Button(
                        onClick = { 
                            Log.d("PlaylistModeScreen", "Force restart subscriptions button clicked")
                            viewModel.forceRestartSubscriptions(context)
                        },
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .size(height = 32.dp, width = 120.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Red.copy(alpha = 0.8f),
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = "Restart Subs",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }*//*
            }
        }*/
        
        // Settings button at top-right corner
        if (showSettingsButton) {
            Log.d("PlaylistModeScreen", "Rendering settings button - showSettingsButton: $showSettingsButton")
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 16.dp, end = 16.dp)
                    .zIndex(1000f) // Ensure it appears above other content
            ) {
                IconButton(
                    onClick = {
                        Log.d("PlaylistModeScreen", "Settings button clicked")
                        // Navigate to settings screen
                        viewModel.navigateToSettings()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .focusable() // Make button focusable for TV remote navigation
                        .background(
                            color = Color.White.copy(alpha = 0.8f), // Increased opacity
                            shape = CircleShape
                        )
                        .border(
                            width = 2.dp,
                            color = Color.White,
                            shape = CircleShape
                        ),
                    interactionSource = remember { MutableInteractionSource() }
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = Color.Black, // Changed to black for better contrast
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        } else {
            Log.d("PlaylistModeScreen", "Settings button not rendered - showSettingsButton: $showSettingsButton")
        }
        
        // Show download progress overlay only if downloading and progress bar setting is disabled
        if (state.isDownloading && !showProgressbarSetting) {
            Log.d("PlaylistModeScreen", "Showing download overlay")
            DownloadProgressOverlay(
                progress = state.downloadProgress,
                onRetry = { viewModel.retryDownload(context) }
            )
        }
        
        // Multi-player container - this is the only content we want to show
        if (state.playerContainers.isNotEmpty()) {
            Log.d("PlaylistModeScreen", "Rendering playlist view - containers: ${state.playerContainers.size}, completed: ${state.downloadCompleted}")
            // Use a comprehensive key that includes content changes, not just size
            // Create a unique key based on container content (positions, URLs, etc.)
            val containerKey = state.playerContainers.joinToString("|") { container ->
                "${container.id}_${container.pos_x}_${container.pos_y}_${container.pos_z}_${container.playlist.size}_${container.playlist.joinToString(",") { item -> item.url!! }}"
            }
            Log.d("PlaylistModeScreen", "Container key: $containerKey")
            key(containerKey) { // Force recomposition when containers or their content change
                MultiPlayerContainer(
                    playerContainers = state.playerContainers,
                    viewModel = viewModel,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        
        // Transparent overlay to capture touch events even when videos are playing
        // This ensures the settings button can be triggered even during video playback
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            // Re-enable immersive mode on any touch
                            try {
                                ImmersiveModeUtils.enableStickyImmersiveMode(activity)
                            } catch (e: Exception) {
                                // Log error but don't crash
                                android.util.Log.e("PlaylistModeScreen", "Error re-enabling immersive mode on touch: ${e.message}")
                            }
                            // Show settings button on touch
                            showSettingsButtonTemporarily()
                        }
                    )
                }
                .zIndex(999f) // High z-index to ensure it's above video players
        )
        if (state.playerContainers.isEmpty()) {
            Log.d("PlaylistModeScreen", "No player containers available yet")
            
            // Debug: Add a test button when no containers are available
            Column(
                modifier = Modifier
                    .fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "No playlist containers available",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge
                )
                
              //  Spacer(modifier = Modifier.height(16.dp))
                

                
              //  Spacer(modifier = Modifier.height(8.dp))
                
              /*  Button(
                    onClick = { 
                        Log.d("PlaylistModeScreen", "Checking subscription status")
                        viewModel.checkSubscriptionStatus(deviceId)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White.copy(alpha = 0.8f),
                        contentColor = Color.Black
                    )
                ) {
                    Text("Check Status")
                }*/
                // Show any errors
               /* state.error?.let { error ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Error: $error",
                        color = Color.Red,
                        style = MaterialTheme.typography.bodySmall
                    )
                }*/

            }
        }
        

        
        // Download progress bar at bottom - only show during active download and when progress bar setting is enabled
        if (state.isDownloading && showProgressbarSetting) {
            Log.d("PlaylistModeScreen", "Showing download progress bar")
            DownloadProgressBar(
                progress = state.downloadProgress,
                isDownloading = state.isDownloading,
                isCompleted = state.downloadCompleted,
                modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
            )
        }
    }
}
/*
*
For example three schedule have like A, B, C each schedule follow the condition 4 and more things order wise check which schedule or completed then play remaining schedule items
*
* */
@Composable
fun DownloadProgressOverlay(
    progress: FileDownloadManager.DownloadProgress?,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.9f)),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        Column(
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        )
        {
            // Main progress indicator
            CircularProgressIndicator(
                color = Color.Green,
                modifier = Modifier.size(64.dp),
                strokeWidth = 6.dp
            )
            
            // Progress details
            progress?.let { prog ->
                Text(
                    text = "Downloading Content",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )
                )
                
                Text(
                    text = prog.currentFileName,
                    color = Color.White.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                
                // Progress bar
                LinearProgressIndicator(
                    progress = prog.progress,
                    modifier = Modifier
                        .fillMaxWidth(0.8f)
                        .height(8.dp),
                    color = Color.Green,
                    trackColor = Color.White.copy(alpha = 0.3f)
                )
                
                // Progress text
                Text(
                    text = "File ${prog.currentFile} of ${prog.totalFiles}",
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodyMedium
                )
                
                Text(
                    text = "${(prog.progress * 100).toInt()}% Complete",
                    color = Color.Green,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                    )
                )
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Retry button
          /*  Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Green,
                    contentColor = Color.Black
                ),
                modifier = Modifier.padding(horizontal = 32.dp)
            ) {
                Text("Retry Download", style = MaterialTheme.typography.bodyMedium)
            }*/
            
            // Note about bottom progress bar
            Text(
                text = "Progress bar also shown at bottom of screen",
                color = Color.White.copy(alpha = 0.6f),
                style = MaterialTheme.typography.bodySmall,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
fun DownloadProgressBar(
    progress: FileDownloadManager.DownloadProgress?,
    isDownloading: Boolean,
    isCompleted: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.95f))
            .padding(16.dp)
    )
    {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isDownloading && progress != null) {
                // Download in progress
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Text(
                        text = "Downloading: ${progress.currentFileName}",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                        )
                    )
                    
                    Text(
                        text = "${progress.currentFile}/${progress.totalFiles}",
                        color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                
                // Progress bar with better styling
                LinearProgressIndicator(
                    progress = progress.progress,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = Color.Green,
                    trackColor = Color.White.copy(alpha = 0.2f)
                )
                
                // Progress percentage
                Text(
                    text = "${(progress.progress * 100).toInt()}%",
                    color = Color.Green,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.End)
                )
                
            } else if (isCompleted) {
                // Download completed
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Text(
                        text = "Download completed! Playing content...",
                        color = Color.Green,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                        )
                    )
                    
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Completed",
                        tint = Color.Green,
                        modifier = Modifier.size(20.dp)
                    )
                }
                
                // Auto-hide after completion
                LaunchedEffect(Unit) {
                    delay(2000) // Hide after 2 seconds
                }
                
            } else {
                // Preparing state
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Text(
                        text = "Preparing content...",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                }
            }
        }
    }
}


/**
 * Starts periodic telemetry data insertion every 60 seconds
 * This function runs when a device is successfully paired
 */
private fun startTelemetryDataInsertion(viewModel: AppViewModel, context: android.content.Context, location: JsonObject?) {
    viewModel.startTelemetryDataInsertion(context, location)
}
