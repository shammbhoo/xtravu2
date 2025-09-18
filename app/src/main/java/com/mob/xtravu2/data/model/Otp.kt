package com.mob.xtravu2.data.model

import android.annotation.SuppressLint
import kotlinx.serialization.Serializable


@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class Otp(
    val created_at: String?,
    val device_email: String?,
    val device_id: String,
    val device_metadata: String?,
    val device_password: String?,
    val id: Int,
    val is_pair: Boolean,
    val otp: Int?,
    val otp_created: String?,
    val otp_expiry: String?
)

@Serializable
data class PairedOtp(
    val id: Int,
    val device_id: String,
    val otp: Int,
    val is_pair: Boolean,
)

