package com.mob.xtravu2.data.model

import android.annotation.SuppressLint
import com.google.gson.annotations.SerializedName

@SuppressLint("UnsafeOptInUsageError")
data class Devices(
    @SerializedName("created_at")
    val created_at: String? = null,
    @SerializedName("device_id")
    val device_id: String,
    @SerializedName("display_name")
    val display_name: String,
    @SerializedName("last_connected")
    val last_connected: String? = null,
    @SerializedName("organisation_id")
    val organisation_id: String? = null,
    @SerializedName("pair")
    val pair: Boolean,
    @SerializedName("password")
    val password: String? = null,
    @SerializedName("playlist_id")
    val playlist_id: String? = null,
    @SerializedName("playlist_update_timestamp")
    val playlist_update_timestamp: String? = null,
    @SerializedName("preview")
    val preview: String? = null,
    @SerializedName("schedule_state")
    val schedule_state: List<ScheduleState>? = null,
    @SerializedName("schedule_update_timestamp")
    val schedule_update_timestamp: String? = null,
    @SerializedName("screen_resolution")
    val screen_resolution: ScreenResolution? = null,
    @SerializedName("sno")
    val sno: Int,
    @SerializedName("tag")
    val tag: List<String>? = null,
    @SerializedName("user_id")
    val user_id: String? = null
)

@SuppressLint("UnsafeOptInUsageError")
data class ScreenResolution(
    @SerializedName("height")
    val height: Int,
    @SerializedName("width")
    val width: Int
)

@SuppressLint("UnsafeOptInUsageError")
data class ScheduleState(
    @SerializedName("priority_order")
    val priority_order: Int,
    @SerializedName("schedule_id")
    val schedule_id: String? = null,
    @SerializedName("schedule_name")
    val schedule_name: String? = null,
)
