package com.mob.xtravu2.utils

import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.datasource.DefaultDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
object VideoCodecUtils {
    
    /**
     * Check if the device supports a specific video format
     */
    fun isVideoFormatSupported(context: Context, mimeType: String, width: Int, height: Int, frameRate: Float): Boolean {
        return try {
            val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
            val codecInfos = codecList.codecInfos
            
            for (codecInfo in codecInfos) {
                if (!codecInfo.isEncoder) {
                    val supportedTypes = codecInfo.supportedTypes
                    if (supportedTypes.contains(mimeType)) {
                        val capabilities = codecInfo.getCapabilitiesForType(mimeType)
                        val videoCapabilities = capabilities.videoCapabilities
                        
                        if (videoCapabilities != null) {
                            val isSizeSupported = videoCapabilities.isSizeSupported(width, height)
                            // Note: isFrameRateSupported is not available in all API levels
                            // We'll check size support and assume frame rate is supported if size is
                            val isFrameRateSupported = try {
                                // Use reflection to check if method exists
                                val method = videoCapabilities.javaClass.getMethod("isFrameRateSupported", Float::class.java)
                                method.invoke(videoCapabilities, frameRate) as Boolean
                            } catch (e: Exception) {
                                // Fallback: assume frame rate is supported if size is supported
                                isSizeSupported
                            }
                            
                            Log.d("VideoCodecUtils", "Codec: ${codecInfo.name}, Size: $isSizeSupported, FrameRate: $isFrameRateSupported")
                            
                            if (isSizeSupported && isFrameRateSupported) {
                                return true
                            }
                        }
                    }
                }
            }
            false
        } catch (e: Exception) {
            Log.e("VideoCodecUtils", "Error checking codec support: ${e.message}")
            false
        }
    }
    
    /**
     * Get the best supported video format for a given resolution
     */
    fun getBestSupportedFormat(context: Context, originalWidth: Int, originalHeight: Int, originalFrameRate: Float): VideoFormatInfo {
        val formats = listOf(
            VideoFormatInfo(MimeTypes.VIDEO_H264, originalWidth, originalHeight, originalFrameRate),
            VideoFormatInfo(MimeTypes.VIDEO_H264, originalWidth / 2, originalHeight / 2, originalFrameRate),
            VideoFormatInfo(MimeTypes.VIDEO_H264, 1920, 1080, 30f),
            VideoFormatInfo(MimeTypes.VIDEO_H264, 1280, 720, 30f),
            VideoFormatInfo(MimeTypes.VIDEO_H264, 854, 480, 30f),
            VideoFormatInfo(MimeTypes.VIDEO_H265, originalWidth, originalHeight, originalFrameRate),
            VideoFormatInfo(MimeTypes.VIDEO_H265, 1920, 1080, 30f),
            VideoFormatInfo(MimeTypes.VIDEO_H265, 1280, 720, 30f),
            VideoFormatInfo(MimeTypes.VIDEO_VP8, originalWidth, originalHeight, originalFrameRate),
            VideoFormatInfo(MimeTypes.VIDEO_VP8, 1920, 1080, 30f),
            VideoFormatInfo(MimeTypes.VIDEO_VP8, 1280, 720, 30f),
            VideoFormatInfo(MimeTypes.VIDEO_VP9, originalWidth, originalHeight, originalFrameRate),
            VideoFormatInfo(MimeTypes.VIDEO_VP9, 1920, 1080, 30f),
            VideoFormatInfo(MimeTypes.VIDEO_VP9, 1280, 720, 30f)
        )
        
        for (format in formats) {
            if (isVideoFormatSupported(context, format.mimeType, format.width, format.height, format.frameRate)) {
                Log.d("VideoCodecUtils", "Found supported format: ${format.mimeType} ${format.width}x${format.height}@${format.frameRate}fps")
                return format
            }
        }
        
        // Fallback to basic format
        return VideoFormatInfo(MimeTypes.VIDEO_H264, 1280, 720, 30f)
    }
    
    /**
     * Test video playback with ExoPlayer to detect actual playback issues
     */
    suspend fun testVideoPlayback(context: Context, videoUrl: String): VideoTestResult {
        return withContext(Dispatchers.Main) {
            try {
                val exoPlayer = ExoPlayer.Builder(context).build()
                val dataSourceFactory = DefaultDataSource.Factory(context)
                val mediaSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(videoUrl))
                
                var testResult = VideoTestResult(false, "Unknown error")
                
                val listener = object : androidx.media3.common.Player.Listener {
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        testResult = VideoTestResult(false, error.message ?: "Playback error")
                        Log.e("VideoCodecUtils", "Video test failed: ${error.message}")
                    }
                    
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == androidx.media3.common.Player.STATE_READY) {
                            testResult = VideoTestResult(true, "Video playback successful")
                            Log.d("VideoCodecUtils", "Video test successful")
                        }
                    }
                }
                
                exoPlayer.addListener(listener)
                exoPlayer.setMediaSource(mediaSource)
                exoPlayer.prepare()
                exoPlayer.play()
                
                // Wait for result or timeout
                var attempts = 0
                while (testResult.message == "Unknown error" && attempts < 50) {
                    kotlinx.coroutines.delay(100)
                    attempts++
                }
                
                exoPlayer.removeListener(listener)
                exoPlayer.release()
                
                testResult
            } catch (e: Exception) {
                Log.e("VideoCodecUtils", "Error testing video playback: ${e.message}")
                VideoTestResult(false, e.message ?: "Test failed")
            }
        }
    }
    
    /**
     * Get device codec information for debugging
     */
    fun getDeviceCodecInfo(): List<CodecInfo> {
        val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
        val codecInfos = codecList.codecInfos
        val result = mutableListOf<CodecInfo>()
        
        for (codecInfo in codecInfos) {
            if (!codecInfo.isEncoder) {
                val supportedTypes = codecInfo.supportedTypes
                val videoTypes = supportedTypes.filter { it.startsWith("video/") }
                
                if (videoTypes.isNotEmpty()) {
                    result.add(
                        CodecInfo(
                            name = codecInfo.name,
                            supportedTypes = videoTypes,
                            isHardwareAccelerated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                codecInfo.isHardwareAccelerated
                            } else {
                                false // Default to false for older API levels
                            },
                            isSoftwareOnly = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                codecInfo.isSoftwareOnly
                            } else {
                                false // Default to false for older API levels
                            }
                        )
                    )
                }
            }
        }
        
        return result
    }
}

data class VideoFormatInfo(
    val mimeType: String,
    val width: Int,
    val height: Int,
    val frameRate: Float
)

data class VideoTestResult(
    val isSupported: Boolean,
    val message: String
)

data class CodecInfo(
    val name: String,
    val supportedTypes: List<String>,
    val isHardwareAccelerated: Boolean,
    val isSoftwareOnly: Boolean
)
