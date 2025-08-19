package com.mob.xtravu2.ui.model

import com.mob.xtravu2.data.model.Content
import com.mob.xtravu2.data.model.PlaylistConfig
import com.mob.xtravu2.data.model.PlayerContainer
import com.mob.xtravu2.utils.FileDownloadManager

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
    val isSubscriptionActive: Boolean = false,
    // New playlist-related state
    val playlistConfig: PlaylistConfig? = null,
    val playerContainers: List<PlayerContainer> = emptyList(),
    val isPlaylistMode: Boolean = false,
    // Download progress tracking
    val isDownloading: Boolean = false,
    val downloadProgress: FileDownloadManager.DownloadProgress? = null,
    val downloadCompleted: Boolean = false
)

enum class Screen {
    Splash, OnBoarding,Activation, Player, Settings
}

// Constants
object Constants {
    const val VIDEO = "video"
    const val IMAGE = "image"
    const val WEBPAGE = "webpage"
    const val HTMLPACKAGE = "htmlpackage"
}
// Fake PlayerType Enum
enum class PlayerType { EXOPLAYER, MEDIAPLAYER }

fun generateCode(): String = (100000..999999).random().toString()