package com.mob.xtravu2.ui.view

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mob.xtravu2.data.SupabaseConfig
import com.mob.xtravu2.data.model.ContentType
import com.mob.xtravu2.data.model.DeviceTelemetry
import com.mob.xtravu2.data.repository.ContentRepository
import com.mob.xtravu2.data.repository.PlaylistRepository
import com.mob.xtravu2.data.repository.SupabaseRepository
import com.mob.xtravu2.domain.usecase.AuthUseCase
import com.mob.xtravu2.ui.viewmodel.AppViewModel
import com.mob.xtravu2.utils.DeviceInfoUtils
import com.mob.xtravu2.utils.FileDownloadManager
import com.mob.xtravu2.utils.LocationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest

import com.mob.xtravu2.utils.DeviceInfoUtils.toGsonObject
import com.mob.xtravu2.utils.ImmersiveModeUtils
import kotlinx.serialization.json.JsonObject

@Composable
fun PlayerScreen(viewModel: AppViewModel) {
    val state = viewModel.uiState.collectAsState().value

    // Show playlist mode by default if available
    if (state.isPlaylistMode && state.playerContainers.isNotEmpty()) {
        PlaylistModeScreen(viewModel = viewModel)
    } else {
        SinglePlayerModeScreen(viewModel = viewModel)
    }
}

@Composable
fun PlaylistModeScreen(viewModel: AppViewModel) {
    val state = viewModel.uiState.collectAsState().value
    val context = LocalContext.current
    val activity = LocalContext.current as ComponentActivity
    val locationHelper = remember { LocationHelper(activity) }
    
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
            if (locationJson == null) {
                Log.d("PlaylistModeScreen", "Location timeout reached, starting telemetry without location")
                shouldStartTelemetryWithoutLocation = true
                startTelemetryDataInsertion(viewModel, context, locationJson!!.toGsonObject())
            }
        }
    }
    
    // Start download process when entering playlist mode if not already completed
    LaunchedEffect(state.playlistConfig) {
        if (state.playlistConfig != null && !state.downloadCompleted && !state.isDownloading) {
            Log.d("PlaylistModeScreen", "Starting playlist download...")
            viewModel.startPlaylistDownload(context, state.playlistConfig)
        }
    }
    val deviceId = viewModel.getDeviceId(context)
    Log.d("PlaylistModeScreen", "Device ID: $deviceId")
    
    // Subscribe to device changes only once when the screen is displayed
    LaunchedEffect(deviceId) {
        if (deviceId.isNotEmpty()) {
            Log.d("PlaylistModeScreen", "Starting subscription for device: $deviceId")
            viewModel.subscribeToCheckDevicesForPlaylistUpdate(context, deviceId)
        } else {
            Log.w("PlaylistModeScreen", "Device ID is empty, cannot subscribe")
        }
    }
    // Debug: Log download state changes
    LaunchedEffect(state.isDownloading, state.downloadCompleted, state.downloadProgress) {
        Log.d("PlaylistModeScreen", "Download state changed - isDownloading: ${state.isDownloading}, completed: ${state.downloadCompleted}, progress: ${state.downloadProgress}")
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
                    }
                )
            }
    ) {
        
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
        
        // Download progress bar at bottom - only show during active download
        if (state.isDownloading) {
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
            .background(Color.Black.copy(alpha = 0.8f)),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        Column(
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.size(48.dp)
            )
            
            progress?.let { prog ->
                Text(
                    text = "Downloading ${prog.currentFileName}",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge
                )
                
                Text(
                    text = "File ${prog.currentFile} of ${prog.totalFiles}",
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black
                )
            ) {
                Text("Retry Download")
            }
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
            .background(Color.Black.copy(alpha = 0.9f))
            .padding(8.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isDownloading && progress != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Text(
                        text = "Downloading: ${progress.currentFileName}",
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall
                    )
                    
                    Text(
                        text = "${progress.currentFile}/${progress.totalFiles}",
                        color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                
                LinearProgressIndicator(
                    progress = progress.progress,
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.3f)
                )
            } else if (isCompleted) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Text(
                        text = "Download completed! Playing playlist...",
                        color = Color.Green,
                        style = MaterialTheme.typography.bodySmall
                    )
                    
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Completed",
                        tint = Color.Green,
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else {
                Text(
                    text = "Preparing playlist...",
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall
                )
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

/*    // Handle lifecycle pause for videos
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (state.currentContent?.type == ContentType.VIDEO) {
                        viewModel.stopContent()
                        playbackJob?.cancel()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (state.contentList.isNotEmpty()) {
                        playNextItem()
                    }
                }
                else -> {}
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            playbackJob?.cancel()
        }
    }*/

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
                    }
                )
            }
    ) {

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
                // Empty state - could add a placeholder here if needed
            }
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
