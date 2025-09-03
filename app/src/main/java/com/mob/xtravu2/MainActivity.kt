package com.mob.xtravu2

import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import android.util.Log
import android.view.KeyEvent


@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    
    // Store reference to the ViewModel for remote navigation
    private lateinit var appViewModel: AppViewModel
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        setContent {
            val viewModel: AppViewModel = hiltViewModel()
            appViewModel = viewModel // Store reference for remote navigation
            val uiState = viewModel.uiState.collectAsState()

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
     * Handle remote navigation events for TV remotes
     * This will show the settings button in PlayerScreen when remote navigation keys are pressed
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER -> {
                // Remote navigation detected - trigger the AppViewModel
                if (::appViewModel.isInitialized) {
                    appViewModel.triggerRemoteNavigation()
                    Log.d("MainActivity", "Remote navigation key pressed: $keyCode")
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
    
    override fun onResume() {
        super.onResume()
        // Re-enable immersive mode when activity resumes with a small delay
        window.decorView.post {
            enableImmersiveMode()
        }
    }
    
    override fun onPause() {
        super.onPause()
        // Keep immersive mode active even when paused
    }
}