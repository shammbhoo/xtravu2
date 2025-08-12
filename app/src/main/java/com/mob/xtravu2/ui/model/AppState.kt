package com.mob.xtravu2.ui.model

data class AppState(
    val screen: Screen = Screen.Splash,
    val isActivated: Boolean = false,
    val activationCode: String = generateCode(),
    val serverUrl: String = "",
    val refreshInterval: Int = 30
)

enum class Screen {
    Splash, Activation, Player, Settings
}

fun generateCode(): String = (100000..999999).random().toString()