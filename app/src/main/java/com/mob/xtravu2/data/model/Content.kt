package com.mob.xtravu2.data.model

import kotlinx.serialization.Serializable

@Serializable
data class Content(
    val id: String,
    val title: String,
    val type: ContentType,
    val url: String,
    val thumbnailUrl: String? = null,
    val duration: Long? = null, // in seconds, for videos
    val description: String? = null,
    val createdAt: String? = null
)

enum class ContentType {
    VIDEO,
    IMAGE,
    WEBVIEW
}
