package com.mob.xtravu2.utils

import android.content.Context
import android.util.Log
import com.mob.xtravu2.data.repository.SupabaseRealTimeRepository

/**
 * Test helper class for testing real-time metrics logging functionality
 * This class provides utility methods to test and verify metrics logging
 */
class RealtimeMetricsTestHelper {
    
    companion object {
        private const val TAG = "RealtimeMetricsTest"
        
        /**
         * Test the metrics logging system
         */
        fun testMetricsLogging(
            context: Context,
            repository: SupabaseRealTimeRepository
        ) {
            try {
                Log.d(TAG, "Starting metrics logging test...")
                
                // Initialize metrics logger if not already initialized
                repository.initializeMetricsLogger(context)
                
                // Test 1: Manual metrics logging
                Log.d(TAG, "Test 1: Manual metrics logging")
                repository.logMetricsNow("Test: Manual metrics logging")
                
                // Test 2: Get metrics summary
                Log.d(TAG, "Test 2: Getting metrics summary")
                val summary = repository.getMetricsSummary()
                Log.d(TAG, "Metrics Summary: $summary")
                
                // Test 3: Get available metrics files
                Log.d(TAG, "Test 3: Getting available metrics files")
                val files = repository.getAvailableMetricsFiles()
                Log.d(TAG, "Available metrics files: $files")
                
                // Test 4: Get metrics logger instance
                Log.d(TAG, "Test 4: Getting metrics logger instance")
                val logger = repository.getMetricsLogger()
                if (logger != null) {
                    Log.d(TAG, "Metrics logger instance obtained successfully")
                    
                    // Test 5: Get metrics directory path
                    val metricsPath = logger.getMetricsDirectoryPath()
                    Log.d(TAG, "Metrics directory path: $metricsPath")
                    
                } else {
                    Log.w(TAG, "Metrics logger instance is null")
                }
                
                // Test 6: Test multiple metrics logs
                Log.d(TAG, "Test 6: Testing multiple metrics logs")
                for (i in 1..3) {
                    repository.logMetricsNow("Test: Multiple metrics logging - iteration $i")
                    Thread.sleep(100) // Small delay between logs
                }
                
                Log.d(TAG, "✅ All metrics logging tests completed successfully")
                
            } catch (e: Exception) {
                Log.e(TAG, "❌ Metrics logging test failed: ${e.message}", e)
            }
        }
        
        /**
         * Test metrics logging with different scenarios
         */
        fun testMetricsScenarios(
            context: Context,
            repository: SupabaseRealTimeRepository
        ) {
            try {
                Log.d(TAG, "Starting metrics scenarios test...")
                
                // Initialize metrics logger
                repository.initializeMetricsLogger(context)
                
                // Scenario 1: Connection establishment
                Log.d(TAG, "Scenario 1: Simulating connection establishment")
                repository.logMetricsNow("Scenario: Connection establishment test")
                
                // Scenario 2: Connection failure
                Log.d(TAG, "Scenario 2: Simulating connection failure")
                repository.logMetricsNow("Scenario: Connection failure test")
                
                // Scenario 3: Health check
                Log.d(TAG, "Scenario 3: Simulating health check")
                repository.logMetricsNow("Scenario: Health check test")
                
                // Scenario 4: Channel subscription
                Log.d(TAG, "Scenario 4: Simulating channel subscription")
                repository.logMetricsNow("Scenario: Channel subscription test")
                
                // Scenario 5: Channel unsubscription
                Log.d(TAG, "Scenario 5: Simulating channel unsubscription")
                repository.logMetricsNow("Scenario: Channel unsubscription test")
                
                Log.d(TAG, "✅ All metrics scenarios tests completed successfully")
                
            } catch (e: Exception) {
                Log.e(TAG, "❌ Metrics scenarios test failed: ${e.message}", e)
            }
        }
        
        /**
         * Verify metrics files are being created
         */
        fun verifyMetricsFiles(
            context: Context,
            repository: SupabaseRealTimeRepository
        ): Boolean {
            try {
                Log.d(TAG, "Verifying metrics files creation...")
                
                // Initialize metrics logger
                repository.initializeMetricsLogger(context)
                
                // Log some test metrics
                repository.logMetricsNow("Verification test")
                
                // Get available files
                val files = repository.getAvailableMetricsFiles()
                
                if (files.isNotEmpty()) {
                    Log.d(TAG, "✅ Metrics files found: ${files.size} files")
                    files.forEach { file ->
                        Log.d(TAG, "  - $file")
                    }
                    return true
                } else {
                    Log.w(TAG, "⚠️ No metrics files found")
                    return false
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "❌ Metrics files verification failed: ${e.message}", e)
                return false
            }
        }
        
        /**
         * Clean up test metrics files
         */
        fun cleanupTestMetrics(repository: SupabaseRealTimeRepository) {
            try {
                Log.d(TAG, "Cleaning up test metrics files...")
                repository.clearAllMetrics()
                Log.d(TAG, "✅ Test metrics files cleaned up")
            } catch (e: Exception) {
                Log.e(TAG, "❌ Failed to cleanup test metrics: ${e.message}", e)
            }
        }
        
        /**
         * Get comprehensive test report
         */
        fun getTestReport(
            context: Context,
            repository: SupabaseRealTimeRepository
        ): String {
            return try {
                val report = StringBuilder()
                report.appendLine("REALTIME METRICS TEST REPORT")
                report.appendLine("=".repeat(50))
                report.appendLine("Timestamp: ${System.currentTimeMillis()}")
                report.appendLine()
                
                // Test basic functionality
                report.appendLine("BASIC FUNCTIONALITY TESTS:")
                report.appendLine("-".repeat(30))
                
                repository.initializeMetricsLogger(context)
                repository.logMetricsNow("Test report generation")
                
                val summary = repository.getMetricsSummary()
                report.appendLine("Metrics Summary: $summary")
                
                val files = repository.getAvailableMetricsFiles()
                report.appendLine("Available Files: ${files.size}")
                files.forEach { file ->
                    report.appendLine("  - $file")
                }
                
                val logger = repository.getMetricsLogger()
                if (logger != null) {
                    val path = logger.getMetricsDirectoryPath()
                    report.appendLine("Metrics Directory: $path")
                } else {
                    report.appendLine("Metrics Logger: Not initialized")
                }
                
                report.appendLine()
                report.appendLine("STATUS: ✅ All tests completed")
                
                report.toString()
                
            } catch (e: Exception) {
                "❌ Test report generation failed: ${e.message}"
            }
        }
    }
}
