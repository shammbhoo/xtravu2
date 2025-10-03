package com.mob.xtravu2.ui.model

/**
 * Enum representing different types of video playback errors
 */
enum class VideoErrorType {
    /**
     * Video codec is not supported by the device
     */
    CODEC_NOT_SUPPORTED,
    
    /**
     * Video decoder failed to initialize
     */
    DECODER_INIT_FAILED,
    
    /**
     * Network-related error (connection timeout, no internet, etc.)
     */
    NETWORK_ERROR,
    
    /**
     * Video file is corrupted or malformed
     */
    FILE_CORRUPTED,
    
    /**
     * Unknown or unexpected error
     */
    UNKNOWN_ERROR
}


