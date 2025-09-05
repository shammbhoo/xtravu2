package com.mob.xtravu2.data.model

import android.annotation.SuppressLint
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class PlaylistData(
    val id: Int = 0,
    val created_at: String? = null,
    val playlist_id: String? = null,
    val organisation_id: String? = null,
    val playlist_content: JsonObject? = null,
    val user_id: String? = null,
    val playlist_name: String? = null,
    val total_duration: String? = null,
    val date_modified: String? = null,
    val content_update_timestamp: String? = null,
    val screen_resolution: JsonObject? = null
)



data class PlaylistConfig(
    val player_type: String,
    val version: Int,
    val playlist: List<PlayerContainer>
)

// New data model that matches the actual server response
data class ServerPlaylistConfig(
    val playlist: List<PlaylistItem>,
    val playlist_width: Int,
    val playlist_height: Int
)

// Legacy data model for backward compatibility
data class LegacyPlaylistConfig(
    val player_type: String,
    val version: Int,
    val playlist: List<PlayerContainer>
)

@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class PlayerContainer(
    val pos_x: Int,
    val pos_y: Int,
    val pos_z: Int,
    val player_width: Int,
    val player_height: Int,
    val playlist: List<PlaylistItem>,
    val id: Int = 0
)

@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class PlaylistItem(
    val name: String,
    val subTitle: String,
    val url: String,
    val thumbnailImage: String,
    val type: String,
    val duration: String,
    val resize_mode: String,
    val orientation: String,
    val deviceId: String,
    val lastModified: String,
    val priority_order: Int
)

enum class PlaylistItemType {
    IMAGE, VIDEO, WEBPAGE, HTMLPACKAGE
}

fun String.toPlaylistItemType(): PlaylistItemType {
    return when (this.lowercase()) {
        "image" -> PlaylistItemType.IMAGE
        "video" -> PlaylistItemType.VIDEO
        "webpage" -> PlaylistItemType.WEBPAGE
        "webview" -> PlaylistItemType.WEBPAGE
        "htmlpackage" -> PlaylistItemType.HTMLPACKAGE
        else -> PlaylistItemType.IMAGE
    }
}
