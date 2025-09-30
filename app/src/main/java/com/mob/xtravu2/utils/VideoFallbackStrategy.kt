package com.mob.xtravu2.utils

import android.content.Context
import android.util.Log
import androidx.media3.common.PlaybackException
import com.mob.xtravu2.data.model.PlaylistItem
import com.mob.xtravu2.ui.model.VideoErrorType

object VideoFallbackStrategy {
    
    /**
     * Determine the appropriate fallback strategy based on the error type
     */
    fun getFallbackStrategy(
        context: Context,
        item: PlaylistItem,
        error: PlaybackException
    ): FallbackStrategy {
        val errorType = mapErrorToType(error)
        
        return when (errorType) {
            VideoErrorType.CODEC_NOT_SUPPORTED -> {
                Log.w("VideoFallbackStrategy", "Codec not supported for ${item.name}, trying fallback strategies")
                FallbackStrategy(
                    shouldSkip = false,
                    shouldRetry = true,
                    retryDelay = 1000L,
                    fallbackActions = listOf(
                        FallbackAction.REDUCE_QUALITY,
                        FallbackAction.TRY_DIFFERENT_CODEC,
                        FallbackAction.SHOW_ERROR_AND_SKIP
                    ),
                    errorMessage = "Video format not supported. Trying alternative formats..."
                )
            }
            VideoErrorType.DECODER_INIT_FAILED -> {
                Log.w("VideoFallbackStrategy", "Decoder init failed for ${item.name}")
                FallbackStrategy(
                    shouldSkip = true,
                    shouldRetry = false,
                    retryDelay = 0L,
                    fallbackActions = listOf(FallbackAction.SHOW_ERROR_AND_SKIP),
                    errorMessage = "Video decoder initialization failed. Skipping video."
                )
            }
            VideoErrorType.NETWORK_ERROR -> {
                Log.w("VideoFallbackStrategy", "Network error for ${item.name}, will retry")
                FallbackStrategy(
                    shouldSkip = false,
                    shouldRetry = true,
                    retryDelay = 3000L,
                    fallbackActions = listOf(
                        FallbackAction.RETRY_WITH_BACKOFF,
                        FallbackAction.SHOW_ERROR_AND_SKIP
                    ),
                    errorMessage = "Network error. Retrying..."
                )
            }
            VideoErrorType.FILE_CORRUPTED -> {
                Log.w("VideoFallbackStrategy", "File corrupted for ${item.name}")
                FallbackStrategy(
                    shouldSkip = true,
                    shouldRetry = false,
                    retryDelay = 0L,
                    fallbackActions = listOf(FallbackAction.SHOW_ERROR_AND_SKIP),
                    errorMessage = "Video file appears to be corrupted. Skipping video."
                )
            }
            VideoErrorType.UNKNOWN_ERROR -> {
                Log.w("VideoFallbackStrategy", "Unknown error for ${item.name}")
                FallbackStrategy(
                    shouldSkip = false,
                    shouldRetry = true,
                    retryDelay = 2000L,
                    fallbackActions = listOf(
                        FallbackAction.RETRY_ONCE,
                        FallbackAction.SHOW_ERROR_AND_SKIP
                    ),
                    errorMessage = "Video playback error. Retrying once..."
                )
            }
        }
    }
    
    /**
     * Map ExoPlayer error codes to our error types
     */
    fun mapErrorToType(error: PlaybackException): VideoErrorType {
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED -> VideoErrorType.CODEC_NOT_SUPPORTED
            
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED -> VideoErrorType.DECODER_INIT_FAILED
            
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> VideoErrorType.NETWORK_ERROR
            
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED -> VideoErrorType.FILE_CORRUPTED
            
            else -> VideoErrorType.UNKNOWN_ERROR
        }
    }
    
    /**
     * Get alternative video URL or format if available
     */
    fun getAlternativeVideoUrl(item: PlaylistItem): String? {
        // This could be extended to check for alternative formats
        // For now, return the original URL
        return item.url
    }
    
    /**
     * Check if we should attempt a different video quality
     */
    fun shouldTryReducedQuality(error: PlaybackException): Boolean {
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED -> true
            else -> false
        }
    }
    
    /**
     * Get retry count based on error type
     */
    fun getMaxRetryCount(errorType: VideoErrorType): Int {
        return when (errorType) {
            VideoErrorType.NETWORK_ERROR -> 3
            VideoErrorType.UNKNOWN_ERROR -> 1
            VideoErrorType.CODEC_NOT_SUPPORTED -> 2
            else -> 0
        }
    }
}

data class FallbackStrategy(
    val shouldSkip: Boolean,
    val shouldRetry: Boolean,
    val retryDelay: Long,
    val fallbackActions: List<FallbackAction>,
    val errorMessage: String
)

enum class FallbackAction {
    REDUCE_QUALITY,
    TRY_DIFFERENT_CODEC,
    RETRY_WITH_BACKOFF,
    RETRY_ONCE,
    SHOW_ERROR_AND_SKIP
}
