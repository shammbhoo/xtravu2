package com.mob.xtravu2.domain.usecase

import com.mob.xtravu2.data.model.DeviceTelemetry
import com.mob.xtravu2.data.model.Devices
import com.mob.xtravu2.data.model.Otp
import com.mob.xtravu2.data.model.User
import com.mob.xtravu2.data.repository.SupabaseRepository
import io.github.jan.supabase.gotrue.user.UserInfo
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthUseCase @Inject constructor(
    private val supabaseRepository: SupabaseRepository
) {
    suspend fun signIn(email: String?,password: String?): Result<UserInfo?>{
        return supabaseRepository.signIn(email,password)
    }
    suspend fun getDeviceInfo() : Result<Devices?>{
        return supabaseRepository.getDevice()
    }
    suspend fun getOtp(deviceId: String) : String?{
        return supabaseRepository.generateToOtp(deviceId)
    }
    suspend fun subscribeToDeviceChanges(deviceId: String): Flow<Otp>{
        return supabaseRepository.subscribeToDeviceChanges(deviceId)
    }
    suspend fun insertDeviceTelemetryData(deviceTelemetry: DeviceTelemetry) : Result<DeviceTelemetry>{
        return supabaseRepository.insertDeviceTelemetryData(deviceTelemetry)
    }
} 