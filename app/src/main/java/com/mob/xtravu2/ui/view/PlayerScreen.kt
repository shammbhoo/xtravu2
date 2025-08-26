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
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import org.json.JSONObject

@Composable
fun PlayerScreen(viewModel: AppViewModel) {
    val state = viewModel.uiState.collectAsState().value
    println("state player content::"+state.playerContainers)
    // Show playlist mode by default if available
    if (state.isPlaylistMode && state.playerContainers.isNotEmpty()) {
        PlaylistModeScreen(viewModel = viewModel)
    } else {
       // SinglePlayerModeScreen(viewModel = viewModel)
        PlaylistModeScreen(viewModel = viewModel)
    }
}

@Composable
fun PlaylistModeScreen(viewModel: AppViewModel) {
    val state = viewModel.uiState.collectAsState().value
    val context = LocalContext.current
    val activity = LocalContext.current as ComponentActivity
    val locationHelper = remember { LocationHelper(activity) }
    val scope = rememberCoroutineScope()
    
    // State to control download progress bar visibility
    var showDownloadProgress by remember { mutableStateOf(false) }
    
    // State to control settings button visibility
    var showSettingsButton by remember { mutableStateOf(false) }
    var settingsButtonTimeoutJob by remember { mutableStateOf<Job?>(null) }
    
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
    
    // Handle remote navigation events from AppViewModel
    LaunchedEffect(remoteNavigationTriggered) {
        if (remoteNavigationTriggered) {
            showSettingsButtonTemporarily()
        }
    }
    
    // Debug: Log settings button state changes
    LaunchedEffect(showSettingsButton) {
        Log.d("PlaylistModeScreen", "Settings button visibility changed to: $showSettingsButton")
    }
    
    // Show download progress bar when downloading starts
    LaunchedEffect(state.isDownloading) {
        if (state.isDownloading) {
            showDownloadProgress = true
        }
    }
    
    // Hide download progress bar after completion
    LaunchedEffect(state.downloadCompleted) {
        if (state.downloadCompleted && showDownloadProgress) {
            delay(3000) // Wait 3 seconds after completion
            showDownloadProgress = false
        }
    }
    
    // Enable immersive mode when playlist mode is active
    LaunchedEffect(Unit) {
        // Add a small delay to ensure activity is fully initialized
        kotlinx.coroutines.delay(100)
        try {
            ImmersiveModeUtils.enableStickyImmersiveMode(activity)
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


    // Start telemetry data insertion when device is paired and location is available
    LaunchedEffect(state.isSubscriptionActive, locationJson) {
        if (state.isSubscriptionActive && locationJson != null) {
            Log.d("PlaylistModeScreen", "Starting telemetry with location: $locationJson")
            startTelemetryDataInsertion(viewModel, context, locationJson!!.toGsonObject())
        } else if (state.isSubscriptionActive && locationJson == null) {
            Log.d("PlaylistModeScreen", "Device paired but location not available yet, waiting...")
        }
    }
    
    // Start telemetry without location after timeout if device is paired
    LaunchedEffect(state.isSubscriptionActive) {
        if (state.isSubscriptionActive && locationJson == null) {
            // Wait 10 seconds for location, then start telemetry without it
            delay(10000)
            if (locationJson != null) {
                Log.d("PlaylistModeScreen", "Location timeout reached, starting telemetry without location")
                try {
                    shouldStartTelemetryWithoutLocation = true
                    startTelemetryDataInsertion(viewModel, context, locationJson!!.toGsonObject())
                }
                catch (e: Exception){
                    e.printStackTrace()
                }

            }
        }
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
    val deviceId = viewModel.getDeviceId(context)
    Log.d("PlaylistModeScreen", "Device ID: $deviceId")
    // Subscribe to device changes only once when the screen is displayed
    LaunchedEffect(deviceId) {
        if (deviceId.isNotEmpty()) {
            viewModel.subscribeToCheckDevicesForPlaylistUpdate(context,deviceId)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopDeviceSubscription()
        }
    }
/*    // Subscribe to device changes only once when the screen is displayed
    LaunchedEffect(deviceId) {
        if (deviceId.isNotEmpty()) {
            Log.d("PlaylistModeScreen", "Starting subscription for device: $deviceId")
            // Add a longer delay to ensure the screen and realtime connection are fully initialized
            delay(1000)
            try {
                Log.d("PlaylistModeScreen", "Attempting to start subscription...")
                viewModel.subscribeToCheckDevicesForPlaylistUpdate(context, deviceId)
                Log.d("PlaylistModeScreen", "Subscription started successfully")
            }
            catch (e: Exception) {
                Log.e("PlaylistModeScreen", "Failed to start subscription: ${e.message}", e)
                // Retry after a longer delay
                delay(3000)
                try {
                    Log.d("PlaylistModeScreen", "Retrying subscription...")
                    viewModel.subscribeToCheckDevicesForPlaylistUpdate(context, deviceId)
                    Log.d("PlaylistModeScreen", "Retry successful")
                }
                catch (retryException: Exception) {
                    Log.e("PlaylistModeScreen", "Retry failed: ${retryException.message}", retryException)
                }
            }

        } else {
            Log.w("PlaylistModeScreen", "Device ID is empty, cannot subscribe")
        }
    }*/
    LaunchedEffect(deviceId) {
        if (deviceId.isNotEmpty()) {
            Log.d("SinglePlayerModeScreen", "Starting subscription for device: $deviceId")
            viewModel.getDeviceTableData(context, deviceId)
        } else {
            Log.w("SinglePlayerModeScreen", "Device ID is empty, cannot subscribe")
        }
    }
    // Debug: Log download state changes
    LaunchedEffect(state.isDownloading, state.downloadCompleted, state.downloadProgress) {
              Log.d("PlaylistModeScreen", "Download state changed - isDownloading: " +
                "${state.isDownloading}, completed: " +
                "${state.downloadCompleted}, progress:" +
                " ${state.downloadProgress}")
        if (state.downloadCompleted){
           /*
            viewModel.clearDownloadedDataStatus(context)
            context.startActivity(Intent(context, MainActivity::class.java))
            activity.finish()
            */

        }

    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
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
    ) {
        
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
                        .background(
                            color = Color.White.copy(alpha = 0.8f), // Increased opacity
                            shape = CircleShape
                        )
                        .border(
                            width = 2.dp,
                            color = Color.White,
                            shape = CircleShape
                        )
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
        
        // Show download progress if downloading
        if (state.isDownloading) {
            Log.d("PlaylistModeScreen", "Showing download overlay")
            DownloadProgressOverlay(
                progress = state.downloadProgress,
                onRetry = { viewModel.retryDownload(context) }
            )
        }
        
        // Multi-player container - this is the only content we want to show
        if (state.playerContainers.isNotEmpty()) {
            Log.d("PlaylistModeScreen", "Rendering playlist view - containers: ${state.playerContainers.size}, completed: ${state.downloadCompleted}")
            MultiPlayerContainer(
                playerContainers = state.playerContainers,
                viewModel = viewModel,
                modifier = Modifier.fillMaxSize()
            )
        } else {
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
                
                Spacer(modifier = Modifier.height(16.dp))
                

                
                Spacer(modifier = Modifier.height(8.dp))
                
                Button(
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
                }
                

                

                
                // Show any errors
                state.error?.let { error ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Error: $error",
                        color = Color.Red,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                



            }
        }
        
        // Playing indicator at top (only show when content is playing)
        if (state.playerContainers.isNotEmpty() && state.downloadCompleted && !state.isDownloading) {
          /*  Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Small green dot to indicate playing
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(Color.Green, CircleShape)
                    )
                    
                    Text(
                        text = "Playing Content",
                        color = Color.Green,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                        )
                    )
                }
            }*/
        }
        
        // Download progress bar at bottom - only show during active download
        if (state.isDownloading || (showDownloadProgress && state.downloadProgress != null)) {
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
        ) {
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
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Green,
                    contentColor = Color.Black
                ),
                modifier = Modifier.padding(horizontal = 32.dp)
            ) {
                Text("Retry Download", style = MaterialTheme.typography.bodyMedium)
            }
            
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
    ) {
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

@Composable
fun SinglePlayerModeScreen(viewModel: AppViewModel) {
    val state = viewModel.uiState.collectAsState().value
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    var currentIndex by remember { mutableStateOf(0) }
    var playbackJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current as ComponentActivity
    val locationHelper = remember { LocationHelper(activity) }
    
    // State to control download progress bar visibility
    var showDownloadProgress by remember { mutableStateOf(false) }
    
    // State to control settings button visibility
    var showSettingsButton by remember { mutableStateOf(false) }
    var settingsButtonTimeoutJob by remember { mutableStateOf<Job?>(null) }
    
    // Function to show settings button temporarily
    fun showSettingsButtonTemporarily() {
        Log.d("SinglePlayerModeScreen", "showSettingsButtonTemporarily called, current state: $showSettingsButton")
        showSettingsButton = true
        settingsButtonTimeoutJob?.cancel()
        settingsButtonTimeoutJob = scope.launch {
            delay(20000) // Hide after 20 seconds
            showSettingsButton = false
            Log.d("SinglePlayerModeScreen", "Settings button hidden after timeout")
        }
        Log.d("SinglePlayerModeScreen", "Settings button shown, will hide in 20 seconds")
    }

    // Listen to remote navigation events from AppViewModel
    val remoteNavigationTriggered = viewModel.remoteNavigationTriggered.collectAsState().value
    
    // Handle remote navigation events from AppViewModel
    LaunchedEffect(remoteNavigationTriggered) {
        if (remoteNavigationTriggered) {
            showSettingsButtonTemporarily()
        }
    }
    
    // Debug: Log settings button state changes
    LaunchedEffect(showSettingsButton) {
        Log.d("SinglePlayerModeScreen", "Settings button visibility changed to: $showSettingsButton")
    }
    
    // Show download progress bar when downloading starts
    LaunchedEffect(state.isDownloading) {
        if (state.isDownloading) {
            showDownloadProgress = true
        }
    }
    
    // Hide download progress bar after completion
    LaunchedEffect(state.downloadCompleted) {
        if (state.downloadCompleted && showDownloadProgress) {
            delay(3000) // Wait 3 seconds after completion
            showDownloadProgress = false
        }
    }
    
    // Enable immersive mode when single player mode is active
    LaunchedEffect(Unit) {
        // Add a small delay to ensure activity is fully initialized
        kotlinx.coroutines.delay(100)
        try {
            ImmersiveModeUtils.enableStickyImmersiveMode(activity)
        } catch (e: Exception) {
            // Log error but don't crash
            android.util.Log.e("SinglePlayerModeScreen", "Error enabling immersive mode: ${e.message}")
        }
    }
    
    // Ensure immersive mode is maintained and cleaned up properly
    DisposableEffect(Unit) {
        onDispose {
            // Keep immersive mode active when leaving single player mode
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
                android.util.Log.e("SinglePlayerModeScreen", "Error in periodic immersive mode check: ${e.message}")
            }
            if (!state.isSubscriptionActive) break // Stop if not in active state
        }
    }
    



    var locationJson by remember { mutableStateOf<JSONObject?>(null) }
    var shouldStartTelemetryWithoutLocation by remember { mutableStateOf(false) }

    // Runtime permission launcher for location
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions.values.any { it }
        Log.d("SinglePlayerModeScreen", "Location permissions result: $permissions")
        if (granted) {
            Log.d("SinglePlayerModeScreen", "Permissions granted, requesting location...")
            // Force a small delay to ensure permissions are fully processed
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                kotlinx.coroutines.delay(500)
                locationHelper.getLocationJson { json ->
                    Log.d("SinglePlayerModeScreen", "Location after permission grant: $json")
                    locationJson = json
                    Log.d("SinglePlayerModeScreen", "locationJson updated to: $locationJson")
                }
            }
        } else {
            Log.w("SinglePlayerModeScreen", "Location permissions denied")
        }
    }

    // Request location when Composable is first shown
    LaunchedEffect(Unit) {
        Log.d("SinglePlayerModeScreen", "Requesting location...")
        locationHelper.getLocationJson { json ->
            Log.d("SinglePlayerModeScreen", "Location callback received: $json")
            if (json == null) {
                // Location is null, likely due to missing permissions
                Log.d("SinglePlayerModeScreen", "Location is null, requesting permissions...")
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

    // Start telemetry data insertion when device is paired and location is available
    LaunchedEffect(state.isSubscriptionActive, locationJson) {
        if (state.isSubscriptionActive && locationJson != null) {
            Log.d("SinglePlayerModeScreen", "Starting telemetry with location: $locationJson")
            startTelemetryDataInsertion(viewModel, context, locationJson!!.toGsonObject())
        } else if (state.isSubscriptionActive && locationJson == null) {
            Log.d("SinglePlayerModeScreen", "Device paired but location not available yet, waiting...")
        }
    }
    
    // Start telemetry without location after timeout if device is paired
    LaunchedEffect(state.isSubscriptionActive) {
        if (state.isSubscriptionActive && locationJson == null) {
            // Wait 10 seconds for location, then start telemetry without it
            delay(10000)
            if (locationJson == null) {
                Log.d("SinglePlayerModeScreen", "Location timeout reached, starting telemetry without location")
                shouldStartTelemetryWithoutLocation = true
                startTelemetryDataInsertion(viewModel, context, locationJson!!.toGsonObject())
            }
        }
    }

    // Get device ID and subscribe to device changes for playlist updates
    val deviceId = viewModel.getDeviceId(context)
    Log.d("SinglePlayerModeScreen", "Device ID: $deviceId")
    
    // Subscribe to device changes only once when the screen is displayed
    LaunchedEffect(deviceId) {
        if (deviceId.isNotEmpty()) {
            Log.d("SinglePlayerModeScreen", "Starting subscription for device: $deviceId")
            // Add a longer delay to ensure the screen and realtime connection are fully initialized
            delay(1000)
            try {
                Log.d("SinglePlayerModeScreen", "Attempting to start subscription...")
                viewModel.subscribeToCheckDevicesForPlaylistUpdate(context, deviceId)
                Log.d("SinglePlayerModeScreen", "Subscription started successfully")
            } catch (e: Exception) {
                Log.e("SinglePlayerModeScreen", "Failed to start subscription: ${e.message}", e)
                // Retry after a longer delay
                delay(3000)
                try {
                    Log.d("SinglePlayerModeScreen", "Retrying subscription...")
                    viewModel.subscribeToCheckDevicesForPlaylistUpdate(context, deviceId)
                    Log.d("SinglePlayerModeScreen", "Retry successful")
                } catch (retryException: Exception) {
                    Log.e("SinglePlayerModeScreen", "Retry failed: ${retryException.message}", retryException)
                }
            }
        } else {
            Log.w("SinglePlayerModeScreen", "Device ID is empty, cannot subscribe")
        }
    }
    // Subscribe to device changes only once when the screen is displayed
    LaunchedEffect(deviceId) {
        if (deviceId.isNotEmpty()) {
            Log.d("SinglePlayerModeScreen", "Starting subscription for device: $deviceId")
            viewModel.getDeviceTableData(context, deviceId)
        } else {
            Log.w("SinglePlayerModeScreen", "Device ID is empty, cannot subscribe")
        }
    }
    
    // Debug: Log subscription status changes
    LaunchedEffect(state.isSubscriptionActive) {
        Log.d("SinglePlayerModeScreen", "Subscription status changed: ${state.isSubscriptionActive}")
    }

    fun playNextItem() {
        playbackJob?.cancel()

        if (currentIndex >= state.contentList.size) {
            currentIndex = 0
        }

        val item = state.contentList.getOrNull(currentIndex) ?: return
        viewModel.playContent(item)

        playbackJob = scope.launch {
            val delayDuration = (item.duration!!.toDouble() * 1000).toLong()
            delay(delayDuration)
            currentIndex = (currentIndex + 1) % state.contentList.size
            playNextItem()
        }
    }

    // Start playback automatically if list has items
    LaunchedEffect(state.contentList) {
        if (state.contentList.isNotEmpty()) {
            currentIndex = 0
            playNextItem()
        }
    }


    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        // Re-enable immersive mode on any touch
                        try {
                            ImmersiveModeUtils.enableStickyImmersiveMode(activity)
                        } catch (e: Exception) {
                            // Log error but don't crash
                            android.util.Log.e("SinglePlayerModeScreen", "Error re-enabling immersive mode on touch: ${e.message}")
                        }
                        // Show settings button on touch
                        showSettingsButtonTemporarily()
                    }
                )
            }
    ) {

        // Settings button at top-right corner
        if (showSettingsButton) {
            Log.d("SinglePlayerModeScreen", "Rendering settings button - showSettingsButton: $showSettingsButton")
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 16.dp, end = 16.dp)
                    .zIndex(1000f) // Ensure it appears above other content
            ) {
                IconButton(
                    onClick = {
                        Log.d("SinglePlayerModeScreen", "Settings button clicked")
                        // Navigate to settings screen
                        viewModel.navigateToSettings()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            color = Color.White.copy(alpha = 0.8f), // Increased opacity
                            shape = CircleShape
                        )
                        .border(
                            width = 2.dp,
                            color = Color.White,
                            shape = CircleShape
                        )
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
            Log.d("SinglePlayerModeScreen", "Settings button not rendered - showSettingsButton: $showSettingsButton")
        }

        // Content should fill the entire screen
        when {
            state.currentContent != null -> {
                ContentPlayer(
                    content = state.currentContent!!,
                    onError = { /* Handle error */ },
                    onBack = { viewModel.goBackToContentSelection() }
                )
            }
            else -> {

            }
        }
        
        // Playing indicator at top (only show when content is playing)
        if (state.currentContent != null) {
          /*  Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Small blue dot to indicate playing
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(Color.Blue, CircleShape)
                    )
                    
                    Text(
                        text = "Playing Single Content",
                        color = Color.Blue,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                        )
                    )
                }
            }*/
        }
        
        // Download progress bar at bottom - show during active download in both modes
        if (state.isDownloading || (showDownloadProgress && state.downloadProgress != null)) {
            Log.d("SinglePlayerModeScreen", "Showing download progress bar")
            DownloadProgressBar(
                progress = state.downloadProgress,
                isDownloading = state.isDownloading,
                isCompleted = state.downloadCompleted,
                modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
            )
        }
    }
}

/**
 * Starts periodic telemetry data insertion every 60 seconds
 * This function runs when a device is successfully paired
 */
private fun startTelemetryDataInsertion(viewModel: AppViewModel, context: android.content.Context, location: JsonObject?) {
    viewModel.startTelemetryDataInsertion(context, location!!)
}
