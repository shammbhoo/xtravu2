package com.mob.xtravu2.data.model

import kotlinx.serialization.Serializable

@Serializable
data class PlaylistConfig(
    val container_height: Int,
    val container_width: Int,
    val player_type: String,
    val version: Int,
    val mqtt_username: String,
    val mqtt_password: String,
    val mqtt_host_url: String,
    val ftpp_url: String,
    val playlist: List<PlayerContainer>
)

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
    val id: Int
)

enum class PlaylistItemType {
    IMAGE, VIDEO, WEBPAGE, HTMLPACKAGE
}

fun String.toPlaylistItemType(): PlaylistItemType {
    return when (this.lowercase()) {
        "image" -> PlaylistItemType.IMAGE
        "video" -> PlaylistItemType.VIDEO
        "webpage" -> PlaylistItemType.WEBPAGE
        "htmlpackage" -> PlaylistItemType.HTMLPACKAGE
        else -> PlaylistItemType.IMAGE
    }
}
