package com.mob.xtravu2.data.model
import android.annotation.SuppressLint
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class DeviceTelemetry(
    val device_id: String,
    val last_connected: String,
    val memory: Double,
    val storage: Double,
    val location: JsonObject?=null,
    val screen_resolution: JsonObject?=null,
    val organisation_id: String?=null,
)
