package com.mob.xtravu2.utils

import android.content.Context
import android.os.Environment
import android.util.Log
import com.mob.xtravu2.data.model.ScheduleJsonConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FileDownloadManager @Inject constructor() {
    
    companion object {
        private const val TAG = "FileDownloadManager"
        private const val DOWNLOAD_DIR = "XtravuPlaylist"
        private const val DOWNLOAD_SCHEDULE_DIR = "XtravuSchedulePlaylist"
    }
    
    data class DownloadProgress(
        val currentFile: Int,
        val totalFiles: Int,
        val currentFileName: String,
        val progress: Float // 0.0 to 1.0
    )
    
    suspend fun downloadPlaylistFiles(
        context: Context,
        playlistConfig: com.mob.xtravu2.data.model.PlaylistConfig,
        onProgress: (DownloadProgress) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            // Create download directory
            val downloadDir = createDownloadDirectory(context)
            if (!downloadDir.exists()) {
                Log.e(TAG, "Failed to create download directory")
                return@withContext false
            }
            
            // Collect all files to download
            val filesToDownload = mutableListOf<Pair<String, String>>() // URL to filename mapping
            
            playlistConfig.playlist.forEach { container ->
                container.playlist.forEach { item ->
                    when (item.type!!.lowercase()) {
                        "image" -> {
                            if (item.url!!.isNotEmpty()) {
                                val filename = getFilenameFromUrl(item.url, "png")
                                filesToDownload.add(item.url to filename)
                            }
                        }
                        "video" -> {
                            if (item.url!!.isNotEmpty()) {
                                val filename = getFilenameFromUrl(item.url, "mp4")
                                filesToDownload.add(item.url to filename)
                            }
                        }
                    }
                }
            }
            
            if (filesToDownload.isEmpty()) {
                Log.w(TAG, "No files to download")
                return@withContext true
            }
            
            Log.d(TAG, "Starting download of ${filesToDownload.size} files")
            
            // Download each file
            var successCount = 0
            filesToDownload.forEachIndexed { index, (url, filename) ->
                try {
                    val file = File(downloadDir, filename)
                    
                    // Update progress
                    onProgress(
                        DownloadProgress(
                            currentFile = index + 1,
                            totalFiles = filesToDownload.size,
                            currentFileName = filename,
                            progress = (index.toFloat() / filesToDownload.size)
                        )
                    )
                    
                    // Download file
                    if (downloadFile(url, file)) {
                        successCount++
                        Log.d(TAG, "Successfully downloaded: $filename")
                    } else {
                        Log.e(TAG, "Failed to download: $filename")
                    }
                    
                } catch (e: Exception) {
                    Log.e(TAG, "Error downloading file: ${e.message}")
                }
            }
            
            Log.d(TAG, "Download completed. Success: $successCount/${filesToDownload.size}")
            return@withContext successCount == filesToDownload.size
            
        } catch (e: Exception) {
            Log.e(TAG, "Error in downloadPlaylistFiles: ${e.message}")
            return@withContext false
        }
    }


    suspend fun downloadScheduleJsonPlaylistFiles(
        context: Context,
        playlistConfig: ScheduleJsonConfig,
        onProgress: (DownloadProgress) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            // Create download directory
            val downloadDir = createScheduleDownloadDirectory(context)
            if (!downloadDir.exists()) {
                Log.e(TAG, "Failed to create download directory")
                return@withContext false
            }

            // Collect all files to download
            val filesToDownload = mutableListOf<Pair<String, String>>() // URL to filename mapping

            playlistConfig.schedule_json!!.forEach { container ->
                container.events.forEach { container->
                    container.playlist_content?.playlist?.forEach{item ->
                        when (item.type!!.lowercase()) {
                            "image" -> {
                                if (item.url!!.isNotEmpty()) {
                                    val filename = getFilenameFromUrl(item.url, "png")
                                    filesToDownload.add(item.url to filename)
                                }
                            }
                            "video" -> {
                                if (item.url!!.isNotEmpty()) {
                                    val filename = getFilenameFromUrl(item.url, "mp4")
                                    filesToDownload.add(item.url to filename)
                                }
                            }
                        }
                    }
                }
            }

            if (filesToDownload.isEmpty()) {
                Log.w(TAG, "No files to download")
                return@withContext true
            }

            Log.d(TAG, "Starting download of ${filesToDownload.size} files")

            // Download each file
            var successCount = 0
            filesToDownload.forEachIndexed { index, (url, filename) ->
                try {
                    val file = File(downloadDir, filename)

                    // Update progress
                    onProgress(
                        DownloadProgress(
                            currentFile = index + 1,
                            totalFiles = filesToDownload.size,
                            currentFileName = filename,
                            progress = (index.toFloat() / filesToDownload.size)
                        )
                    )

                    // Download file
                    if (downloadFile(url, file)) {
                        successCount++
                        Log.d(TAG, "Successfully downloaded: $filename")
                    } else {
                        Log.e(TAG, "Failed to download: $filename")
                    }

                } catch (e: Exception) {
                    Log.e(TAG, "Error downloading file: ${e.message}")
                }
            }

            Log.d(TAG, "Download completed. Success: $successCount/${filesToDownload.size}")
            return@withContext successCount == filesToDownload.size

        } catch (e: Exception) {
            Log.e(TAG, "Error in downloadPlaylistFiles: ${e.message}")
            return@withContext false
        }
    }
    
    private fun createDownloadDirectory(context: Context): File {
        // Use app-specific external storage instead of public downloads folder
        // This ensures files are deleted when app is uninstalled
        val appSpecificDir = context.getExternalFilesDir(null)
        val downloadDir = File(appSpecificDir, DOWNLOAD_DIR)
        
        if (!downloadDir.exists()) {
            if (!downloadDir.mkdirs()) {
                Log.e(TAG, "Failed to create download directory: ${downloadDir.absolutePath}")
            }
        }
        
        return downloadDir
    }
    private fun createScheduleDownloadDirectory(context: Context): File {
        // Use app-specific external storage instead of public downloads folder
        // This ensures files are deleted when app is uninstalled
        val appSpecificDir = context.getExternalFilesDir(null)
        val downloadDir = File(appSpecificDir, DOWNLOAD_SCHEDULE_DIR)

        if (!downloadDir.exists()) {
            if (!downloadDir.mkdirs()) {
                Log.e(TAG, "Failed to create schedule download directory: ${downloadDir.absolutePath}")
            }
        }

        return downloadDir
    }
    
    private fun getFilenameFromUrl(url: String, defaultExtension: String): String {
        return try {
            val urlObj = URL(url)
            val path = urlObj.path
            val filename = path.substringAfterLast("/")
            
            if (filename.isNotEmpty() && filename.contains(".")) {
                filename
            } else {
                "file_${System.currentTimeMillis()}.$defaultExtension"
            }
        } catch (e: Exception) {
            "file_${System.currentTimeMillis()}.$defaultExtension"
        }
    }
    
    private suspend fun downloadFile(url: String, file: File): Boolean = withContext(Dispatchers.IO) {
        try {
            val connection = URL(url).openConnection()
            connection.connectTimeout = 30000 // 30 seconds
            connection.readTimeout = 60000 // 60 seconds
            
            val inputStream = connection.getInputStream()
            val outputStream = FileOutputStream(file)
            
            val buffer = ByteArray(8192)
            var bytesRead: Int
            var totalBytesRead = 0L
            
            while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                outputStream.write(buffer, 0, bytesRead)
                totalBytesRead += bytesRead
            }
            
            inputStream.close()
            outputStream.close()
            
            Log.d(TAG, "Downloaded ${file.name}: ${totalBytesRead} bytes")
            true
            
        } catch (e: Exception) {
            Log.e(TAG, "Error downloading file from $url: ${e.message}")
            // Delete partial file if it exists
            if (file.exists()) {
                file.delete()
            }
            false
        }
    }
    
    fun getDownloadDirectory(context: Context): File {
        return createDownloadDirectory(context)
    }
    fun getScheduleDownloadDirectory(context: Context): File {
        return createScheduleDownloadDirectory(context)
    }
    fun clearScheduleDownloadedFiles(context: Context) {
        try {
            val downloadDir = getScheduleDownloadDirectory(context)
            if (downloadDir.exists()) {
                downloadDir.listFiles()?.forEach { file ->
                    if (file.isFile) {
                        file.delete()
                    }
                }
                Log.d(TAG, "Cleared Schedule downloaded files")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing Schedule downloaded files: ${e.message}")
        }
    }
    fun clearDownloadedFiles(context: Context) {
        try {
            val downloadDir = getDownloadDirectory(context)
            if (downloadDir.exists()) {
                downloadDir.listFiles()?.forEach { file ->
                    if (file.isFile) {
                        file.delete()
                    }
                }
                Log.d(TAG, "Cleared downloaded files")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing downloaded files: ${e.message}")
        }
    }
}
