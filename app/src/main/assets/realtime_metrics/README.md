# Real-Time Metrics Logging System

This directory contains real-time performance metrics and debugging information for the Supabase real-time connection system.

## Overview

The real-time metrics logging system automatically captures and logs detailed information about the Supabase real-time connection status, helping you debug connection issues and monitor system health.

## Metrics Files Location

**Note**: The actual metrics files are stored in the app's internal storage at:
```
/data/data/com.mob.xtravu2/files/realtime_metrics/
```

This assets folder serves as documentation and reference for the metrics system.

## Metrics Files Types

### 1. Real-time Performance Metrics
- **Filename Pattern**: `realtime_metrics_YYYY-MM-DD_HH-mm-ss.txt`
- **Content**: Detailed connection status, channel information, and performance data
- **Generated**: Every 30 seconds during health checks, on connection changes, and manual triggers

### 2. Connection State Changes
- **Filename Pattern**: `connection_changes_YYYY-MM-DD_HH-mm-ss.txt`
- **Content**: Detailed logs of connection state transitions
- **Generated**: When significant connection state changes are detected

## Metrics Data Structure

Each metrics file contains:

```
================================================================================
REALTIME PERFORMANCE METRICS
Timestamp: 2024-01-15 14:30:25.123
================================================================================
Additional Info: Connection established and validated
----------------------------------------
isConnected: true
activeChannelsCount: 3
channelConfigsCount: 3
isOnline: true
supabaseConfigConnected: true
activeChannels: [otp_device_123, apk_version_123, device_screenshot_123]
lastUpdateTime: 1705324225123
----------------------------------------
Connection Status Analysis:
• Repository Connected: true
• SupabaseConfig Connected: true
• StateFlow Online: true
• Active Channels: 3
• Channel Configs: 3
✅ CONNECTION STATUS: HEALTHY
📡 ACTIVE CHANNELS: 3
   - otp_device_123
   - apk_version_123
   - device_screenshot_123
================================================================================
```

## Connection Status Indicators

- **✅ CONNECTION STATUS: HEALTHY** - All systems operational
- **❌ CONNECTION STATUS: DISCONNECTED** - Connection lost
- **⚠️ CONNECTION STATUS: INCONSISTENT STATE** - Connected but StateFlow shows offline
- **❓ CONNECTION STATUS: UNKNOWN** - Unable to determine status

## Automatic Logging Triggers

Metrics are automatically logged when:

1. **Periodic Health Checks** (every 30 seconds)
2. **Connection Establishment** - When real-time connection is successfully established
3. **Connection Failures** - When connection attempts fail
4. **Connection Recovery** - When connection is restored after failure
5. **State Changes** - When significant connection state changes occur
6. **Manual Triggers** - When manually requested for debugging

## Manual Debugging

You can manually trigger metrics logging using:

```kotlin
// In AppViewModel
viewModel.logRealtimeMetricsNow("Debug reason")

// Get metrics summary
val summary = viewModel.getRealtimeMetricsSummary()

// Get list of available metrics files
val files = viewModel.getAvailableMetricsFiles()

// Clear all metrics (for testing)
viewModel.clearAllRealtimeMetrics()
```

## File Management

- **Maximum Files**: System keeps only the last 10 metrics files to prevent storage bloat
- **Auto-Cleanup**: Old files are automatically deleted when the limit is reached
- **File Size**: Each file is typically 1-5KB in size

## Debugging Common Issues

### Connection Issues
1. Check for "CONNECTION STATUS: DISCONNECTED" entries
2. Look for error messages in the "Additional Info" field
3. Monitor "activeChannelsCount" - should be > 0 when connected

### Performance Issues
1. Check "lastUpdateTime" timestamps for delays
2. Monitor connection establishment time
3. Look for frequent reconnection attempts

### State Inconsistencies
1. Check for "INCONSISTENT STATE" entries
2. Compare "isConnected" vs "supabaseConfigConnected" vs "isOnline"
3. Monitor channel count vs connection status

## Accessing Metrics Files

### Method 1: Android Studio Device File Explorer
1. Open Android Studio
2. Go to View → Tool Windows → Device File Explorer
3. Navigate to `/data/data/com.mob.xtravu2/files/realtime_metrics/`
4. Download files for analysis

### Method 2: ADB Commands
```bash
# List metrics files
adb shell ls /data/data/com.mob.xtravu2/files/realtime_metrics/

# Copy specific file to computer
adb pull /data/data/com.mob.xtravu2/files/realtime_metrics/realtime_metrics_2024-01-15_14-30-25.txt

# Copy all metrics files
adb pull /data/data/com.mob.xtravu2/files/realtime_metrics/ ./metrics_backup/
```

### Method 3: App Code (Programmatic Access)
```kotlin
val context = this // Your activity context
val metricsDir = File(context.filesDir, "realtime_metrics")
val files = metricsDir.listFiles()?.filter { it.name.endsWith(".txt") }
```

## Troubleshooting

### No Metrics Files Generated
- Ensure `initializeNetworkMonitor()` is called in AppViewModel
- Check if real-time subscriptions are active
- Verify app has storage permissions

### Metrics Files Not Updating
- Check if health monitoring is running (every 30 seconds)
- Verify SupabaseRealTimeRepository is properly initialized
- Check for exceptions in the logs

### Storage Issues
- Metrics files are stored in app's internal storage
- Files are automatically cleaned up (keeps last 10)
- Each file is small (1-5KB typically)

## Integration with Development

This metrics system is designed to help developers:
1. **Debug real-time connection issues** in development
2. **Monitor connection health** in production
3. **Identify patterns** in connection failures
4. **Optimize reconnection strategies**
5. **Track performance metrics** over time

## Security Note

Metrics files contain debugging information and connection details. They are stored in the app's private internal storage and are not accessible to other apps or external users.
