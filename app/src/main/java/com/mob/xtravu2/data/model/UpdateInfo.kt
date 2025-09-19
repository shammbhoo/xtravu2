package com.mob.xtravu2.data.model

import android.annotation.SuppressLint
import kotlinx.serialization.Serializable

/**
 * Data class representing update information from the server
 */
@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class UpdateInfo(
    val apk_url: String,
    val version_code: Int,
    val version_name: String? = null,
    val release_notes: String? = null,
    val force_update: Boolean
)

/**
 * Data class representing the current app version
 */
data class AppVersion(
    val versionCode: Int,
    val versionName: String
)

/**
 * Sealed class representing update check result
 */
sealed class UpdateCheckResult {
    object NoUpdate : UpdateCheckResult()
    data class UpdateAvailable(val updateInfo: UpdateInfo) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

/**
 * Sealed class representing download progress
 */
sealed class DownloadProgress {
    object Idle : DownloadProgress()
    data class Progress(val percentage: Int) : DownloadProgress()
    data class Completed(val filePath: String) : DownloadProgress()
    data class Error(val message: String) : DownloadProgress()
}

