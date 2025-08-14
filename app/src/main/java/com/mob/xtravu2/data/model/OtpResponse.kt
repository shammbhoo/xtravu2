package com.mob.xtravu2.data.model

import kotlinx.serialization.Serializable

@Serializable
data class OtpResponse(
    val success: Boolean,
    val otp: Int,
    val message: String
)
