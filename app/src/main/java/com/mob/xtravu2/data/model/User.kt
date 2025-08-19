package com.mob.xtravu2.data.model

import android.annotation.SuppressLint
import kotlinx.serialization.Serializable
import java.util.UUID

@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class User(
    val id: String = UUID.randomUUID().toString(),
    val email: String,
    val username: String? = null,
    val fullName: String? = null,
    val avatarUrl: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

