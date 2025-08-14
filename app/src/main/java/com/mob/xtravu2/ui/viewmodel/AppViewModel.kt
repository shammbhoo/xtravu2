package com.mob.xtravu2.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mob.xtravu2.domain.usecase.AuthUseCase
import com.mob.xtravu2.ui.model.AppState
import com.mob.xtravu2.ui.model.Screen
import com.mob.xtravu2.data.model.Content
import com.mob.xtravu2.data.model.ContentType
import com.mob.xtravu2.data.model.OtpResponse
import com.mob.xtravu2.data.repository.ContentRepository
import com.mob.xtravu2.data.repository.PlaylistRepository
import com.mob.xtravu2.data.model.PlaylistConfig
import com.mob.xtravu2.data.model.PlayerContainer

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import dagger.hilt.android.lifecycle.HiltViewModel
import android.provider.Settings
import android.content.Context
import org.json.JSONObject

@HiltViewModel
class AppViewModel @Inject constructor(
    private val authUseCase: AuthUseCase,
    private val contentRepository: ContentRepository,
    private val playlistRepository: PlaylistRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(AppState())
    val uiState: StateFlow<AppState> = _uiState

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
                        goToPlayerScreen()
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

    fun signIn(email: String, password: String) {
      /*  viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            val result = authUseCase.signIn(email, password)
            result.fold(
                onSuccess = { user ->
                    _uiState.update { it.copy(
                        isLoading = false,
                        isAuthenticated = true,
                        currentUser = user,
                        screen = Screen.Player
                    ) }
                },
                onFailure = { exception ->
                    _uiState.update { it.copy(
                        isLoading = false,
                        error = exception.message ?: "Sign in failed"
                    ) }
                }
            )
        }*/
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
            playlistRepository.getPlaylistConfig().collect { config ->
                _uiState.update { it.copy(
                    playlistConfig = config,
                    playerContainers = config.playlist,
                    isPlaylistMode = true
                ) }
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
}