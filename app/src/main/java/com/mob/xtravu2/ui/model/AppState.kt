package com.mob.xtravu2.ui.model

import com.mob.xtravu2.data.model.Content

data class AppState(
    val screen: Screen = Screen.Splash,
    val isActivated: Boolean = false,
    val activationCode: String = generateCode(),
    val serverUrl: String = "",
    val refreshInterval: Int = 30,
    val isAuthenticated: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
    val currentContent: Content? = null,
    val contentList: List<Content> = emptyList(),
    val isContentPlaying: Boolean = false,
    val deviceOtp: String = "",
    val isGeneratingOtp: Boolean = false,
    val isSubscriptionActive: Boolean = false
)

enum class Screen {
    Splash, OnBoarding,Activation, Player, Settings
}

class Constants{
    var deviceId=""

}

fun generateCode(): String = (100000..999999).random().toString()