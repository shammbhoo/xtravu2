package com.mob.xtravu2

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.navigation.compose.hiltViewModel
import dagger.hilt.android.AndroidEntryPoint
import com.mob.xtravu2.ui.model.Screen

import com.mob.xtravu2.ui.view.OnBoardingScreen
import com.mob.xtravu2.ui.view.PlayerScreen
import com.mob.xtravu2.ui.view.SettingsScreen
import com.mob.xtravu2.ui.view.SplashScreen
import com.mob.xtravu2.ui.viewmodel.AppViewModel
import com.mob.xtravu2.utils.WakeLockManager
import android.util.Log
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.mob.xtravu2.utils.NetworkMonitor
import kotlinx.coroutines.delay
import com.mob.xtravu2.data.manager.UpdateManager
import com.mob.xtravu2.data.manager.UpdateState
import com.mob.xtravu2.data.model.DownloadProgress
import com.mob.xtravu2.ui.components.UpdateDialog
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject


@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    
    // Store reference to the ViewModel for remote navigation
    private lateinit var appViewModel: AppViewModel
    
    // Update manager for auto-update functionality
    @Inject
    lateinit var updateManager: UpdateManager
    
    // Track if install permission has been requested to avoid repeated requests
    private var installPermissionRequested = false

    
    // Overlay permission request launcher
    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            Log.d("MainActivity", "✅ Overlay permission granted")
            // Permission granted, you can now use overlay features
            onOverlayPermissionGranted()
        } else {
            Log.w("MainActivity", "❌ Overlay permission denied")
            // Permission denied, handle accordingly
            onOverlayPermissionDenied()
        }
    }
    
    // Install permission request launcher
    private val installPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            Log.d("MainActivity", "✅ Install permission granted")
            onInstallPermissionGranted()
        } else {
            Log.w("MainActivity", "❌ Install permission denied")
            onInstallPermissionDenied()
        }
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Initialize wake lock manager to prevent device sleep
        WakeLockManager.initialize(this)
        
        // Keep screen awake while app is running
        keepScreenAwake()
        
        // Check and request overlay permission on app start
        checkAndRequestOverlayPermission()
        
        setContent {
            val viewModel: AppViewModel = hiltViewModel()
            appViewModel = viewModel // Store reference for remote navigation
            val uiState = viewModel.uiState.collectAsState()
            
            // Update state and download progress
            val updateState by updateManager.updateState.collectAsState()
            val downloadProgress by updateManager.downloadProgress.collectAsState()
            val coroutineScope = rememberCoroutineScope()
            
            // Get update info from ViewModel
            val updateInfo = uiState.value.updateInfo



            // Subscribe to all channels once when app starts
            // This will persist across all screens, even when unpaired (isAuthenticated = false)
            LaunchedEffect(key1 = Unit) {
                // Initialize network monitoring first
                viewModel.initializeNetworkMonitor(this@MainActivity)
                
                // Wait for network monitor to be ready
                delay(500)

                Log.d("MainActivity", "Internet connection available, retrying login222")
                viewModel.startToLoginAgain(this@MainActivity)

                // Subscribe to all channels (works even when unpaired)
                delay(1000) // Wait for network to stabilize
                val deviceId = viewModel.getDeviceId(this@MainActivity)
                Log.d("MainActivity", "subscribeAllChannels for deviceId: $deviceId")
                viewModel.subcribeAllChannels(this@MainActivity, deviceId)

                delay(1000)
                Log.d("MainActivity", "Getting the APK version changes...")
                viewModel.getApkUpdateVersionData()
            }



            // Automatically cleanup when Composable leaves composition
            DisposableEffect(Unit) {
                onDispose {
                    viewModel.unsubscribeChannelId()
                }
            }


            // Handle update info changes from ViewModel
            LaunchedEffect(updateInfo) {
                if (updateInfo != null) {
                    Log.d("MainActivity", "Update info received from ViewModel: ${updateInfo.version_name}")
                    // Check if update is needed
                    val currentVersion = updateManager.getCurrentAppVersion(this@MainActivity)
                    if (updateManager.isUpdateNeeded(currentVersion, updateInfo)) {
                        Log.d("MainActivity", "Update needed: ${updateInfo.version_name}")
                        // Trigger update available state
                        updateManager.setUpdateAvailable(updateInfo)
                    } else {
                        Log.d("MainActivity", "No update needed, app is up to date")
                    }
                }
            }
            // Monitor internet connectivity changes and retry login when connection is restored
            LaunchedEffect(Unit) {
                while (true) {
                    // Check if internet is connected and we're on splash screen (waiting for login)
                    if (viewModel.isInternetConnected() && uiState.value.screen == Screen.Splash) {
                        Log.d("MainActivity", "Internet connection available, retrying login")
                        viewModel.startToLoginAgain(this@MainActivity)
                    }
                    // Check every 3 seconds
                    delay(3000)
                }
            }





            // Enable immersive mode when entering player screen
            LaunchedEffect(uiState.value.screen) {
                when (uiState.value.screen) {
                    Screen.Player -> enableImmersiveMode()
                    else -> disableImmersiveMode()
                }
            }

            when (uiState.value.screen) {
                Screen.Splash -> SplashScreen()
                Screen.OnBoarding -> OnBoardingScreen(viewModel)
                Screen.Player -> PlayerScreen(viewModel)
                Screen.Settings -> SettingsScreen(viewModel)
            }
            
            // Update dialog
            UpdateDialog(
                updateState = updateState,
                downloadProgress = downloadProgress,
                onUpdateClick = {
                    val currentUpdateState = updateState
                    when (currentUpdateState) {
                        is UpdateState.UpdateAvailable -> {
                            coroutineScope.launch {
                                updateManager.startDownload(this@MainActivity, currentUpdateState.updateInfo.apk_url)
                            }
                        }
                        else -> { /* Do nothing */ }
                    }
                },
                onLaterClick = {
                    updateManager.resetState(this@MainActivity)
                },
                onInstallClick = { apkPath ->
                    updateManager.installApk(this@MainActivity, apkPath)
                },
                onDismiss = {
                    updateManager.resetState(this@MainActivity)
                }
            )
            
            // Collect download progress from UpdateDownloadService and forward to UpdateManager
            LaunchedEffect(Unit) {
                updateManager.updateDownloadService.downloadProgress.collect { progress ->
                    updateManager.updateDownloadProgress(progress)
                }
            }
            
            // Check for pending installation when app resumes
            LaunchedEffect(Unit) {
                // Check immediately when composable starts
                updateManager.checkPendingInstallation(this@MainActivity)
            }
            
            // Cleanup when composable is disposed
            DisposableEffect(Unit) {
                onDispose {
                    // Clean up any pending downloads and receivers
                    updateManager.cleanup(this@MainActivity)
                }
            }
            
            // Handle download completion
            LaunchedEffect(downloadProgress) {
                val currentDownloadProgress = downloadProgress
                Log.d("MainActivity", "Download progress changed: $currentDownloadProgress")
                if (currentDownloadProgress is DownloadProgress.Completed) {
                    Log.d("MainActivity", "Download completed, starting installation...")
                    // Update state to installing
                    updateManager.setUpdateState(com.mob.xtravu2.data.manager.UpdateState.Installing)
                    
                    // Check if we have permission to install packages
                    if (updateManager.canInstallPackages(this@MainActivity)) {
                        updateManager.installApk(this@MainActivity, currentDownloadProgress.filePath)
                        // Dismiss dialog after installation starts
                        delay(3000) // Give user time to see the installing dialog
                        updateManager.resetState(this@MainActivity)
                    } else {
                        // Request permission to install packages
                        updateManager.requestInstallPermission(this@MainActivity, currentDownloadProgress.filePath)
                    }
                }
            }
            
            // Handle installing state timeout
            LaunchedEffect(updateState) {
                if (updateState is UpdateState.Installing) {
                    // Auto-dismiss installing dialog after 5 seconds
                    delay(5000)
                    if (updateState is UpdateState.Installing) {
                        Log.d("MainActivity", "Installing dialog timeout, dismissing...")
                        updateManager.resetState(this@MainActivity)
                    }
                }
            }
            
            // Periodic progress checking during download
            LaunchedEffect(Unit) {
                while (true) {
                    if (updateState is UpdateState.Downloading) {
                        Log.d("MainActivity", "Checking download progress...")
                        updateManager.checkDownloadProgress(this@MainActivity)
                    }
                    delay(1000) // Check every second
                }
            }
        }
        
        // Set up global key listener for better remote control support
        setupGlobalKeyListener()
    }
    
    private fun setupGlobalKeyListener() {
        // This ensures we can capture key events even when VideoView has focus
        window.decorView.setOnKeyListener { _, keyCode, event ->
            Log.d("MainActivity", "🌍 Global key listener: $keyCode, action: ${event.action}")
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_CENTER -> {
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        val keyName = getKeyName(keyCode)
                        Log.d("MainActivity", "🌍 Global DPAD key down: $keyCode ($keyName)")
                        if (::appViewModel.isInitialized) {
                            Log.d("MainActivity", "🌍 Global: AppViewModel initialized, triggering remote navigation with key: $keyName")
                            appViewModel.triggerRemoteNavigation(keyName)
                        }
                        return@setOnKeyListener true
                    }
                }
            }
            false
        }
    }
    
    private fun enableImmersiveMode() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                // Android 11+ (API 30+)
                window.setDecorFitsSystemWindows(false)
                window.insetsController?.let { controller ->
                    controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                    controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            } else {
                // Android 10 and below
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                )
            }
        } catch (e: Exception) {
            // Log error but don't crash
            android.util.Log.e("MainActivity", "Error enabling immersive mode: ${e.message}")
        }
    }
    
    private fun disableImmersiveMode() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                // Android 11+ (API 30+)
                window.setDecorFitsSystemWindows(true)
                window.insetsController?.let { controller ->
                    controller.show(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                }
            } else {
                // Android 10 and below
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
            }
        } catch (e: Exception) {
            // Log error but don't crash
            android.util.Log.e("MainActivity", "Error disabling immersive mode: ${e.message}")
        }
    }
    
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            // Re-enable immersive mode when window gains focus with a small delay
            window.decorView.post {
                enableImmersiveMode()
            }
        }
    }
    
    /**
     * Get human-readable key name for debugging
     */
    private fun getKeyName(keyCode: Int): String {
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> "DPAD_UP"
            KeyEvent.KEYCODE_DPAD_DOWN -> "DPAD_DOWN"
            KeyEvent.KEYCODE_DPAD_LEFT -> "DPAD_LEFT"
            KeyEvent.KEYCODE_DPAD_RIGHT -> "DPAD_RIGHT"
            KeyEvent.KEYCODE_DPAD_CENTER -> "DPAD_CENTER"
            KeyEvent.KEYCODE_BACK -> "BACK"
            else -> "UNKNOWN($keyCode)"
        }
    }
    
    /**
     * Handle remote navigation events for TV remotes
     * This will show the settings button in PlayerScreen when remote navigation keys are pressed
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        Log.d("MainActivity", "🔑 Key pressed: $keyCode, action: ${event?.action}, repeat: ${event?.repeatCount}")
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER -> {
                // Remote navigation detected - trigger the AppViewModel
                val keyName = getKeyName(keyCode)
                Log.d("MainActivity", "🎯 DPAD key pressed: $keyCode ($keyName)")
                if (::appViewModel.isInitialized) {
                    Log.d("MainActivity", "✅ AppViewModel initialized, triggering remote navigation with key: $keyName")
                    appViewModel.triggerRemoteNavigation(keyName)
                } else {
                    Log.w("MainActivity", "❌ AppViewModel not initialized, cannot trigger remote navigation")
                }
                return true
            }
            KeyEvent.KEYCODE_BACK -> {
                // Handle back button press
                if (::appViewModel.isInitialized) {
                    val currentScreen = appViewModel.uiState.value.screen
                    Log.d("MainActivity", "Back button pressed, current screen: $currentScreen")
                    
                    when (currentScreen) {
                        Screen.Settings -> {
                            // Navigate back from Settings to previous screen
                            appViewModel.goBackFromSettings()
                            Log.d("MainActivity", "Navigating back from Settings")
                            return true
                        }
                        Screen.Player -> {
                            // In Player screen, back button should close the app
                            Log.d("MainActivity", "Back button in Player - closing app")
                            finish()
                            return true
                        }
                        Screen.OnBoarding -> {
                            // In OnBoarding, back button should close the app
                            Log.d("MainActivity", "Back button in OnBoarding - closing app")
                            finish()
                            return true
                        }
                        else -> {
                            // For other screens, use default behavior
                            return super.onKeyDown(keyCode, event)
                        }
                    }
                }
                return super.onKeyDown(keyCode, event)
            }
        }
        return super.onKeyDown(keyCode, event)
    }
    
    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        Log.d("MainActivity", "🔑 Key released: $keyCode, action: ${event?.action}")
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER -> {
                // Also handle key up events for remote navigation
                val keyName = getKeyName(keyCode)
                Log.d("MainActivity", "🎯 DPAD key released: $keyCode ($keyName)")
                if (::appViewModel.isInitialized) {
                    Log.d("MainActivity", "✅ AppViewModel initialized, triggering remote navigation on key up with key: $keyName")
                    appViewModel.triggerRemoteNavigation(keyName)
                } else {
                    Log.w("MainActivity", "❌ AppViewModel not initialized, cannot trigger remote navigation on key up")
                }
                return true
            }
        }
        return super.onKeyUp(keyCode, event)
    }
    
    override fun onResume() {
        super.onResume()
        // Acquire wake lock when activity resumes
        WakeLockManager.acquireWakeLock()
        // Re-enable immersive mode when activity resumes with a small delay
        window.decorView.post {
            enableImmersiveMode()
        }
        
        // Check for pending installation when activity resumes
        if (::updateManager.isInitialized) {
            Log.d("MainActivity", "onResume: Checking for pending installation...")
            updateManager.checkPendingInstallation(this)
        } else {
            Log.d("MainActivity", "onResume: UpdateManager not initialized yet")
        }
    }
    
    override fun onPause() {
        super.onPause()
        // Keep immersive mode active even when paused
        // Note: We don't release wake lock on pause to keep screen awake
    }
    
    override fun onDestroy() {
        super.onDestroy()
        // Release wake lock when activity is destroyed
        WakeLockManager.cleanup()
        // Stop network monitoring
        if (::appViewModel.isInitialized) {
            appViewModel.stopNetworkMonitoring()
        }
        // Cleanup update manager
        updateManager.cleanup(this)
    }
    
    /**
     * Check if overlay permission is granted
     */
    private fun isOverlayPermissionGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else {
            true // For older versions, overlay permission is not required
        }
    }
    
    /**
     * Check and request overlay permission if needed
     */
    private fun checkAndRequestOverlayPermission() {
        if (!isOverlayPermissionGranted()) {
            Log.d("MainActivity", "🔒 Overlay permission not granted, requesting...")
            requestOverlayPermission()
        } else {
            Log.d("MainActivity", "✅ Overlay permission already granted")
            onOverlayPermissionGranted()
        }
    }
    
    /**
     * Request overlay permission by opening system settings
     */
    private fun requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            overlayPermissionLauncher.launch(intent)
        }
    }
    
    /**
     * Called when overlay permission is granted
     */
    private fun onOverlayPermissionGranted() {
        Log.d("MainActivity", "🎉 Overlay permission granted - auto-launch features can now work")
        // You can add any initialization code for overlay features here
        // For example, start overlay services, enable auto-launch features, etc.
        
        // Notify the ViewModel that overlay permission is available
        if (::appViewModel.isInitialized) {
            // You might want to add a method in AppViewModel to handle this
            // appViewModel.onOverlayPermissionGranted()
        }
        
        // Request install unknown apps permission after overlay permission is completed
        Log.d("MainActivity", "🔧 Requesting install unknown apps permission after overlay permission granted")
        requestInstallPermissionIfNeeded()
    }
    
    /**
     * Called when overlay permission is denied
     */
    private fun onOverlayPermissionDenied() {
        Log.w("MainActivity", "⚠️ Overlay permission denied - auto-launch features will not work")
        // You can show a dialog or notification to inform the user
        // about the importance of this permission for auto-launch features
        
        // You might want to show a dialog explaining why this permission is needed
        showOverlayPermissionDeniedDialog()
    }
    
    /**
     * Called when install permission is granted
     */
    private fun onInstallPermissionGranted() {
        Log.d("MainActivity", "🎉 Install permission granted - app updates can now be installed automatically")
        // All required permissions are now granted
        Log.d("MainActivity", "✅ Both overlay and install permissions are now granted")
        
        // Check for any pending installations
        if (::updateManager.isInitialized) {
            updateManager.checkPendingInstallation(this)
        }
    }
    
    /**
     * Called when install permission is denied
     */
    private fun onInstallPermissionDenied() {
        Log.w("MainActivity", "⚠️ Install permission denied - app updates will need manual installation")
        // You can show a dialog or notification to inform the user
        // about the consequences of not having install permission
        android.widget.Toast.makeText(
            this,
            "Install permission is required for automatic app updates. Please enable it in settings.",
            android.widget.Toast.LENGTH_LONG
        ).show()
    }
    
    /**
     * Show dialog explaining why overlay permission is needed
     */
    private fun showOverlayPermissionDeniedDialog() {
        // You can implement a custom dialog here or use a simple toast
        android.widget.Toast.makeText(
            this,
            "Overlay permission is required for auto-launch features. Please enable it in settings.",
            android.widget.Toast.LENGTH_LONG
        ).show()
    }
    
    /**
     * Public method to check overlay permission status
     * Can be called from other parts of the app
     */
    fun hasOverlayPermission(): Boolean {
        return isOverlayPermissionGranted()
    }
    
    /**
     * Public method to request overlay permission
     * Can be called from other parts of the app (e.g., settings screen)
     */
    fun requestOverlayPermissionFromSettings() {
        requestOverlayPermission()
    }
    
    /**
     * Request install unknown apps permission if needed
     */
    private fun requestInstallPermissionIfNeeded() {
        // Avoid repeated permission requests
        if (installPermissionRequested) {
            Log.d("MainActivity", "🔧 Install permission already requested in this session, skipping...")
            return
        }
        
        if (::updateManager.isInitialized) {
            if (!updateManager.canInstallPackages(this)) {
                Log.d("MainActivity", "🔧 Requesting install unknown apps permission...")
                installPermissionRequested = true
                requestInstallPermission()
            } else {
                Log.d("MainActivity", "✅ Install unknown apps permission already granted")
                // If already granted, we can proceed
                onInstallPermissionGranted()
            }
        } else {
            Log.w("MainActivity", "❌ UpdateManager not initialized, cannot check install permission")
        }
    }
    
    /**
     * Request install permission by opening system settings
     */
    private fun requestInstallPermission() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val intent = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
            intent.data = Uri.parse("package:${packageName}")
            installPermissionLauncher.launch(intent)
        }
    }
    
    /**
     * Keep screen awake using window flags
     */
    private fun keepScreenAwake() {
        try {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
            Log.d("MainActivity", "Screen awake flags set - screen will stay on")
        } catch (e: Exception) {
            Log.e("MainActivity", "Error setting screen awake flags: ${e.message}", e)
        }
    }
}