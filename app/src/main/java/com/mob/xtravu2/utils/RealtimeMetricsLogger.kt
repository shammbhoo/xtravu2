package com.mob.xtravu2.utils

import android.content.Context
import android.os.Environment
import android.util.Log
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.*

/**
 * Utility class for logging real-time performance metrics to text files
 * Saves metrics data to assets folder for debugging purposes
 */
class RealtimeMetricsLogger(private val context: Context) {
    
    companion object {
        private const val TAG = "RealtimeMetricsLogger"
        private const val METRICS_DIR = "realtime_metrics"
        private const val MAX_LOG_FILES = 10 // Keep only last 10 log files
    }
    
    private val dateFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault())
    private val fileDateFormatter = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault())
    
    /**
     * Log real-time performance metrics to a text file
     */
    fun logMetrics(metrics: Map<String, Any>, additionalInfo: String = "") {
        try {
            val timestamp = System.currentTimeMillis()
            val formattedTime = dateFormatter.format(Date(timestamp))
            
            // Create metrics directory if it doesn't exist
            val metricsDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), METRICS_DIR)
            if (!metricsDir.exists()) {
                metricsDir.mkdirs()
                Log.d(TAG, "Created metrics directory: ${metricsDir.absolutePath}")
            }
            
            // Create log file with timestamp
            val logFileName = "realtime_metrics_${fileDateFormatter.format(Date(timestamp))}.txt"
            val logFile = File(metricsDir, logFileName)
            
            // Write metrics to file
            FileWriter(logFile, true).use { writer ->
                writer.appendLine("=".repeat(80))
                writer.appendLine("REALTIME PERFORMANCE METRICS")
                writer.appendLine("Timestamp: $formattedTime")
                writer.appendLine("=".repeat(80))
                
                if (additionalInfo.isNotEmpty()) {
                    writer.appendLine("Additional Info: $additionalInfo")
                    writer.appendLine("-".repeat(40))
                }
                
                // Write each metric
                metrics.forEach { (key, value) ->
                    writer.appendLine("$key: $value")
                }
                
                writer.appendLine("-".repeat(40))
                writer.appendLine("Connection Status Analysis:")
                
                // Analyze connection status
                val isConnected = metrics["isConnected"] as? Boolean ?: false
                val supabaseConfigConnected = metrics["supabaseConfigConnected"] as? Boolean ?: false
                val isOnline = metrics["isOnline"] as? Boolean ?: false
                val activeChannelsCount = metrics["activeChannelsCount"] as? Int ?: 0
                val channelConfigsCount = metrics["channelConfigsCount"] as? Int ?: 0
                
                writer.appendLine("• Repository Connected: $isConnected")
                writer.appendLine("• SupabaseConfig Connected: $supabaseConfigConnected")
                writer.appendLine("• StateFlow Online: $isOnline")
                writer.appendLine("• Active Channels: $activeChannelsCount")
                writer.appendLine("• Channel Configs: $channelConfigsCount")
                
                // Connection health analysis
                when {
                    isConnected && supabaseConfigConnected && isOnline -> {
                        writer.appendLine("✅ CONNECTION STATUS: HEALTHY")
                    }
                    !isConnected || !supabaseConfigConnected -> {
                        writer.appendLine("❌ CONNECTION STATUS: DISCONNECTED")
                        writer.appendLine("   - Repository: $isConnected")
                        writer.appendLine("   - SupabaseConfig: $supabaseConfigConnected")
                    }
                    isConnected && supabaseConfigConnected && !isOnline -> {
                        writer.appendLine("⚠️ CONNECTION STATUS: INCONSISTENT STATE")
                        writer.appendLine("   - Connected but StateFlow shows offline")
                    }
                    else -> {
                        writer.appendLine("❓ CONNECTION STATUS: UNKNOWN")
                    }
                }
                
                // Channel analysis
                if (activeChannelsCount > 0) {
                    writer.appendLine("📡 ACTIVE CHANNELS: $activeChannelsCount")
                    val activeChannels = metrics["activeChannels"] as? List<String> ?: emptyList()
                    activeChannels.forEach { channel ->
                        writer.appendLine("   - $channel")
                    }
                } else {
                    writer.appendLine("📡 ACTIVE CHANNELS: NONE")
                }
                
                writer.appendLine("=".repeat(80))
                writer.appendLine() // Empty line for readability
            }
            
            Log.d(TAG, "Metrics logged to: ${logFile.absolutePath}")
            
            // Clean up old log files
            cleanupOldLogFiles(metricsDir)
            
        } catch (e: Exception) {
            Log.e(TAG, "Error logging metrics: ${e.message}", e)
        }
    }
    
    /**
     * Log connection state changes with detailed analysis
     */
    fun logConnectionStateChange(
        previousState: Map<String, Any>?,
        currentState: Map<String, Any>,
        changeReason: String = ""
    ) {
        try {
            val timestamp = System.currentTimeMillis()
            val formattedTime = dateFormatter.format(Date(timestamp))
            
            val metricsDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), METRICS_DIR)
            if (!metricsDir.exists()) {
                metricsDir.mkdirs()
            }
            
            val logFileName = "connection_changes_${fileDateFormatter.format(Date(timestamp))}.txt"
            val logFile = File(metricsDir, logFileName)
            
            FileWriter(logFile, true).use { writer ->
                writer.appendLine("=".repeat(80))
                writer.appendLine("CONNECTION STATE CHANGE DETECTED")
                writer.appendLine("Timestamp: $formattedTime")
                writer.appendLine("Reason: $changeReason")
                writer.appendLine("=".repeat(80))
                
                if (previousState != null) {
                    writer.appendLine("PREVIOUS STATE:")
                    writer.appendLine("-".repeat(40))
                    previousState.forEach { (key, value) ->
                        writer.appendLine("$key: $value")
                    }
                    writer.appendLine()
                }
                
                writer.appendLine("CURRENT STATE:")
                writer.appendLine("-".repeat(40))
                currentState.forEach { (key, value) ->
                    val previousValue = previousState?.get(key)
                    if (previousValue != null && previousValue != value) {
                        writer.appendLine("$key: $previousValue → $value (CHANGED)")
                    } else {
                        writer.appendLine("$key: $value")
                    }
                }
                
                writer.appendLine("=".repeat(80))
                writer.appendLine()
            }
            
            Log.d(TAG, "Connection state change logged to: ${logFile.absolutePath}")
            
        } catch (e: Exception) {
            Log.e(TAG, "Error logging connection state change: ${e.message}", e)
        }
    }
    
    /**
     * Create a summary report of all metrics
     */
    fun createSummaryReport(): String {
        return try {
            val metricsDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), METRICS_DIR)
            if (!metricsDir.exists()) {
                return "No metrics directory found. Metrics logging not initialized."
            }
            
            val logFiles = metricsDir.listFiles()?.filter { it.name.endsWith(".txt") } ?: emptyList()
            
            if (logFiles.isEmpty()) {
                return "No metrics files found."
            }
            
            val summary = StringBuilder()
            summary.appendLine("REALTIME METRICS SUMMARY REPORT")
            summary.appendLine("Generated: ${dateFormatter.format(Date())}")
            summary.appendLine("Total log files: ${logFiles.size}")
            summary.appendLine("=".repeat(50))
            
            // Analyze recent files
            val recentFiles = logFiles.sortedByDescending { it.lastModified() }.take(5)
            recentFiles.forEach { file ->
                summary.appendLine("Recent file: ${file.name}")
                summary.appendLine("  Size: ${file.length()} bytes")
                summary.appendLine("  Modified: ${dateFormatter.format(Date(file.lastModified()))}")
            }
            
            summary.toString()
            
        } catch (e: Exception) {
            "Error creating summary report: ${e.message}"
        }
    }
    
    /**
     * Get the path to the metrics directory
     */
    fun getMetricsDirectoryPath(): String {
        return File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), METRICS_DIR).absolutePath
    }
    
    /**
     * List all available metrics files
     */
    fun getMetricsFiles(): List<String> {
        return try {
            val metricsDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), METRICS_DIR)
            if (!metricsDir.exists()) {
                emptyList()
            } else {
                metricsDir.listFiles()?.filter { it.name.endsWith(".txt") }?.map { it.name } ?: emptyList()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error listing metrics files: ${e.message}", e)
            emptyList()
        }
    }
    
    /**
     * Clean up old log files to prevent storage bloat
     */
    private fun cleanupOldLogFiles(metricsDir: File) {
        try {
            val logFiles = metricsDir.listFiles()?.filter { it.name.endsWith(".txt") } ?: emptyList()
            
            if (logFiles.size > MAX_LOG_FILES) {
                val sortedFiles = logFiles.sortedBy { it.lastModified() }
                val filesToDelete = sortedFiles.take(logFiles.size - MAX_LOG_FILES)
                
                filesToDelete.forEach { file ->
                    if (file.delete()) {
                        Log.d(TAG, "Deleted old metrics file: ${file.name}")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error cleaning up old log files: ${e.message}", e)
        }
    }
    
    /**
     * Clear all metrics files (for testing/debugging)
     */
    fun clearAllMetrics() {
        try {
            val metricsDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), METRICS_DIR)
            if (metricsDir.exists()) {
                metricsDir.listFiles()?.forEach { file ->
                    if (file.delete()) {
                        Log.d(TAG, "Deleted metrics file: ${file.name}")
                    }
                }
            }
            Log.d(TAG, "All metrics files cleared")
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing metrics files: ${e.message}", e)
        }
    }
}
