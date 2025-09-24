package com.mob.xtravu2.ui.model

import android.app.Activity
import android.graphics.Bitmap
import android.view.View
import com.mob.xtravu2.data.model.PlayerContainer
import com.mob.xtravu2.data.model.PlaylistConfig
import com.mob.xtravu2.data.model.ScheduleJsonConfig
import com.mob.xtravu2.data.model.ScreenCaptureInfo
import com.mob.xtravu2.data.model.UpdateInfo
import com.mob.xtravu2.utils.FileDownloadManager

data class AppState(
    val screen: Screen = Screen.Splash,
    val isActivated: Boolean = false,
    val serverUrl: String = "",
    val refreshInterval: Int = 30,
    val isAuthenticated: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
    val isContentPlaying: Boolean = false,
    val deviceOtp: String = "",
    val isGeneratingOtp: Boolean = false,
    val qrCodeBitmap: Bitmap? = null,
    // New playlist-related state
    val playlistConfig: PlaylistConfig? = null,
    val playlistScheduleJsonConfig: ScheduleJsonConfig? = null,
    val playerContainers: List<PlayerContainer> = emptyList(),
    val isPlaylistMode: Boolean = false,
    // Download progress tracking
    val isDownloading: Boolean = false,
    val downloadProgress: FileDownloadManager.DownloadProgress? = null,
    val downloadCompleted: Boolean = false,
    val playlistId: String = "",
    val playlist_update_timestamp: String="",
    val currentUser: String?=null,
    val isScheduleSubscriptionActive: Boolean = false,
    val isPlaylistSubscriptionActive: Boolean = false,
    val isOtpSubscriptionActive: Boolean = false,
    val isApkVersionSubscriptionActive: Boolean = false,
    val isConnected: Boolean=false,
    val updateInfo: UpdateInfo?=null,
    val screenCaptureInfo: ScreenCaptureInfo?=null,
    val isScreenCaptureSubscriptionActive: Boolean = false,
    var activity: Activity?=null,
    val actionReq:String?=null,
    val actionReqId: Long?=null,
    val actionSubscribeAllChannelReqId: Long?=null


)
enum class ScreenCapture{
    Capture,
    Captured
}

enum class Screen {
    Splash, OnBoarding, Player, Settings
}
enum class DownloadingStatus{
    Start,
    Downloading,
    Completed,
    Pause,
    Failed
}
// Constants
object Constants {
    const val VIDEO = "video"
    const val IMAGE = "image"
    const val WEBPAGE = "webpage"
    const val HTMLPACKAGE = "htmlpackage"
    const val ACCESS_TOKEN="access_token"
    const val DEVICE_ID="device_id"
    const val EMAIL = "email"
    const val PASSWORD ="password"
    const val bucketDeviceScreenshots="devicescreenshots"
}
