package com.mob.xtravu2.data.model

import android.annotation.SuppressLint
import kotlinx.serialization.Serializable

@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class Devices(val p_device_id: String ?= null)
