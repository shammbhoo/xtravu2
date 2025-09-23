package com.mob.xtravu2.data.model

import android.annotation.SuppressLint
import kotlinx.serialization.Serializable

@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class Devices(
    val created_at: String? = null,
    val device_id: String?=null,
    val display_name: String?=null,
    val last_connected: String? = null,
    val organisation_id: String? = null,
    val pair: Boolean?=false,
    val password: String? = null,
    val playlist_id: String? = null,
    val playlist_update_timestamp: String? = null,
    val preview: String? = null,
    val schedule_state: List<ScheduleState>? = null,
    val schedule_update_timestamp: String? = null,
    val screen_resolution: ScreenResolution? = null,
    val sno: Int?=0,
    val tag: List<String>? = null,
    val user_id: String? = null
)

@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class ScreenResolution(
    val height: Int?,
    val width: Int?
)

@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class ScheduleState(
    val priority_order: Int?,
    val schedule_id: String? = null,
    val schedule_name: String? = null,
)
