package com.mob.xtravu2.data.model

import android.annotation.SuppressLint
import kotlinx.serialization.Serializable

@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class ScheduleJsonConfig(val id: Int = 0,
                              val created_at: String,
                              val device_id: String,
                              val schedule_json_timestamp: String,
                              val schedule_state_update_timestamp: String,
                              val schedule_json: List<ScheduleJson>)


@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class ScheduleJson(
                       val schedule_id: String,
                       val schedule_name:String,
                       val priority_order: Int,
                       val events : List<Event>,
                       val isPlaying : Boolean)

@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class Event(
    val end_time: String,
    val event_id: String,
    val start_time: String,
    val playlist_id: String,
    val playlist_name: String,
    val repeated: String,
    val priority_order: Int,
    val playlist_content: PlaylistContent,
    val isPlaying : Boolean
)

@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class PlaylistContent(
    val playlist: List<PlaylistItem>,
    val playlist_width: Int,
    val playlist_height: Int
)
