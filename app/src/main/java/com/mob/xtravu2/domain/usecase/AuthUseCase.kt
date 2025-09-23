package com.mob.xtravu2.domain.usecase

import com.mob.xtravu2.data.model.DeviceTelemetry
import com.mob.xtravu2.data.model.Devices
import com.mob.xtravu2.data.model.GenerateDeviceOtp
import com.mob.xtravu2.data.model.Otp
import com.mob.xtravu2.data.model.PlaylistData
import com.mob.xtravu2.data.model.ScheduleJsonConfig
import com.mob.xtravu2.data.model.ScreenCaptureInfo
import com.mob.xtravu2.data.model.UpdateInfo
import com.mob.xtravu2.data.repository.SupabaseRepository
import io.github.jan.supabase.gotrue.user.UserInfo
import io.github.jan.supabase.realtime.PostgresAction
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthUseCase @Inject constructor(
    private val supabaseRepository: SupabaseRepository
) {
    suspend fun signIn(email: String?,password: String?):Result<String?>{
        return supabaseRepository.signIn(email,password)
    }
    suspend fun getUserInfo(): UserInfo?{
        return supabaseRepository.getAuthenticatedUser()
    }
    suspend fun ensureValidSession(): Boolean{
        return supabaseRepository.ensureValidSession()
    }
    suspend fun getDeviceInfo() : Result<GenerateDeviceOtp?>{
        return supabaseRepository.getDevice()
    }
    suspend fun generateToOtp(deviceId: String) : String?{
        return supabaseRepository.generateToOtp(deviceId)
    }

    suspend fun uploadFile(bucket: String, path: String, data: ByteArray) : Result<String?>{
        return supabaseRepository.uploadFile(bucket,path,data)
    }


    suspend fun getOtpData(deviceId: String) : Result<Otp?>{
        return supabaseRepository.getOtpData(deviceId)
    }

    suspend fun subscribeToDeviceChanges(deviceId: String): Flow<Otp>{
        return supabaseRepository.subscribeToDeviceChanges(deviceId)
    }
    suspend fun subscribeToScreenShotCaptured(deviceId: String) : Flow<ScreenCaptureInfo>{
        return supabaseRepository.subscribeToScreenShotCaptured(deviceId)
    }
    suspend fun subscribeToApkVersionChanges() : Flow<UpdateInfo>{
        return supabaseRepository.subscribeToApkVersionChanges()
    }
    suspend fun getDeviceById(deviceId: String): Result<Devices?>{
        return supabaseRepository.getDeviceById(deviceId)
    }

    suspend fun insertDeviceTelemetryData(deviceTelemetry: DeviceTelemetry) : Result<DeviceTelemetry>{
        return supabaseRepository.insertDeviceTelemetryData(deviceTelemetry)
    }

    suspend fun subscribeToCheckDevicesForPlaylistUpdate(deviceId: String): Flow<Devices>{
        return supabaseRepository.subscribeToCheckDevicesForPlaylistUpdate(deviceId)
    }

    suspend fun getApkUpdateVersionData() : Result<UpdateInfo?>{
        return supabaseRepository.getApkUpdateVersionData()
    }


    suspend fun getPlaylistData(playlist_id: String) : Result<PlaylistData?>{
        return supabaseRepository.getPlaylistChangeData(playlist_id)
    }


    suspend fun stopDeviceSubscription() {
      supabaseRepository.stopDeviceSubscription()
    }

    suspend fun stopDeviceSubscriptionSchedule() {
        supabaseRepository.stopDeviceSubscriptionForSchedule()
    }
    suspend fun stopApkVersionSubscription() {
        supabaseRepository.stopAPKVersionSubscription()
    }
    suspend fun stopScreenCapturedSubscription() {
        supabaseRepository.stopScreenCapturedSubscription()
    }
    suspend fun subscribeToCheckScheduleJsonUpdate(deviceId: String) : Flow<SupabaseRepository.ScheduleChange?>{
        return supabaseRepository.subscribeToCheckScheduleJsonUpdated(deviceId)
    }

    suspend fun getScheduleJsonTable(deviceId: String): Result<ScheduleJsonConfig?>{
        return supabaseRepository.getScheduleJsonTable(deviceId)
    }

    suspend fun forceReconnect() {
        supabaseRepository.forceReconnect()
    }
    
    suspend fun testRealtimeConnection(): Boolean {
        return supabaseRepository.testRealtimeConnection()
    }


    suspend fun updatePlaylistDownloadingStatus(status:String, deviceId: String) : Result<Unit?>{
        return supabaseRepository.updatePlaylistDownloadingStatus(status, deviceId)
    }

    suspend fun updateScheduleDownloadingStatus(status:String, deviceId: String) : Result<Unit?>{
        return supabaseRepository.updateScheduleDownloadingStatus(status, deviceId)
    }


} 