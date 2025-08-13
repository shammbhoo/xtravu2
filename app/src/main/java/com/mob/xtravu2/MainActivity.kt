package com.mob.xtravu2

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.hilt.navigation.compose.hiltViewModel
import dagger.hilt.android.AndroidEntryPoint
import com.mob.xtravu2.ui.model.Screen
import com.mob.xtravu2.ui.view.ActivationScreen
import com.mob.xtravu2.ui.view.OnBoardingScreen
import com.mob.xtravu2.ui.view.PlayerScreen
import com.mob.xtravu2.ui.view.SettingsScreen
import com.mob.xtravu2.ui.view.SplashScreen
import com.mob.xtravu2.ui.viewmodel.AppViewModel


@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val viewModel: AppViewModel = hiltViewModel()
            val uiState = viewModel.uiState.collectAsState()

            when (uiState.value.screen) {
                Screen.Splash -> SplashScreen()
                Screen.OnBoarding -> OnBoardingScreen(viewModel)
                Screen.Activation -> ActivationScreen(viewModel)
                Screen.Player -> PlayerScreen(viewModel)
                Screen.Settings -> SettingsScreen(viewModel)
            }
        }
    }
}