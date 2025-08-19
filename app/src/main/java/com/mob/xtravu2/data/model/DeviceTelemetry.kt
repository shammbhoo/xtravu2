package com.mob.xtravu2.data.model

import android.annotation.SuppressLint
import kotlinx.serialization.Serializable

@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class DeviceTelemetry(val device_id : String,
                           val last_connected : String,
                           val memory : Double,
                           val storage : Double,
                           val location : String,
                           val screen_resolution : String)