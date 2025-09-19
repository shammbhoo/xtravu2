package com.mob.xtravu2.data.model

import android.annotation.SuppressLint
import com.google.gson.annotations.SerializedName
import kotlinx.serialization.Serializable

@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class ScreenCaptureInfo(
    @SerializedName("action")
    val action: String? = null,

    @SerializedName("created_at")
    val created_at: String? = null,

    @SerializedName("device_id")
    val device_id: String,

    @SerializedName("url")
    val url: String,
)
