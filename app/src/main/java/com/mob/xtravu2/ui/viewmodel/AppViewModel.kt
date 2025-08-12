package com.mob.xtravu2.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mob.xtravu2.ui.model.AppState
import com.mob.xtravu2.ui.model.Screen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AppViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(AppState())
    val uiState: StateFlow<AppState> = _uiState

    init {
        showSplashThenNavigate()
    }

    private fun showSplashThenNavigate() {
        viewModelScope.launch {
            delay(3000)
            _uiState.update { it.copy(screen = Screen.Activation) }
        }
    }

    fun activateDevice() {
        _uiState.update { it.copy(isActivated = true, screen = Screen.Player) }
    }

    fun goToSettings() {
        _uiState.update { it.copy(screen = Screen.Settings) }
    }

    fun saveSettings(url: String, interval: Int) {
        _uiState.update { it.copy(serverUrl = url, refreshInterval = interval, screen = Screen.Player) }
    }

    fun logout() {
        _uiState.update { AppState(screen = Screen.Activation) }
    }
}