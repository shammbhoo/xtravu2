# Device Telemetry Data Implementation

## Overview
This implementation adds automatic device telemetry data collection and insertion into the Supabase `telemetry_data` table every 60 seconds when a device is successfully paired.

## Features Implemented

### 1. Device Information Collection
- **Storage Information**: Available and total storage space in GB
- **Memory Information**: Available and total RAM in GB
- **Timestamp**: Current timestamp in ISO format when data is collected
- **Device ID**: Unique device identifier

### 2. Automatic Data Insertion
- **60-Second Intervals**: Telemetry data is automatically collected and sent every 60 seconds
- **Conditional Execution**: Only runs when `isSubscriptionActive` is true (device is paired)
- **Error Handling**: Graceful error handling with logging and continued operation
- **Background Operation**: Runs in the background using coroutines

### 3. Data Structure
The telemetry data follows the `DeviceTelemetry` model:
```kotlin
data class DeviceTelemetry(
    val device_id: String,        // Device identifier
    val last_connected: String,   // ISO timestamp
    val memory: Double,           // Available memory in GB
    val storage: Double,          // Available storage in GB
    val location: String          // Location (currently set to "Unknown")
)
```

## Implementation Details

### 1. DeviceInfoUtils.kt
**Location**: `app/src/main/java/com/mob/xtravu2/utils/DeviceInfoUtils.kt`

**Functions**:
- `getAvailableStorageGB()`: Gets available storage space
- `getTotalStorageGB()`: Gets total storage space
- `getAvailableMemoryGB(context)`: Gets available RAM
- `getTotalMemoryGB(context)`: Gets total RAM
- `getCurrentTimestamp()`: Gets current ISO timestamp

**Storage Calculation**:
- Uses `StatFs` to read file system statistics
- Converts bytes to GB with 2 decimal precision
- Handles exceptions gracefully

**Memory Calculation**:
- Uses `ActivityManager.MemoryInfo` to read memory statistics
- Converts bytes to GB with 2 decimal precision
- Requires Android Context for access

### 2. AppViewModel.kt Updates
**New Method**: `startTelemetryDataInsertion(context: Context)`

**Functionality**:
- Launches a coroutine for continuous operation
- Collects device telemetry data every 60 seconds
- Creates `DeviceTelemetry` object with collected data
- Calls `authUseCase.insertDeviceTelemetryData()` to insert into Supabase
- Handles success/failure with logging
- Continues operation even if errors occur

**Code Structure**:
```kotlin
fun startTelemetryDataInsertion(context: Context) {
    viewModelScope.launch {
        val deviceId = getDeviceId(context)
        
        while (true) {
            try {
                // Collect telemetry data
                val telemetryData = DeviceTelemetry(...)
                
                // Insert into Supabase
                val result = authUseCase.insertDeviceTelemetryData(telemetryData)
                
                // Wait 60 seconds
                delay(60000)
            } catch (e: Exception) {
                // Handle errors and continue
                delay(60000)
            }
        }
    }
}
```

### 3. PlayerScreen.kt Updates
**Trigger Mechanism**: Uses `LaunchedEffect(state.isSubscriptionActive)`

**Implementation**:
- Both `PlaylistModeScreen` and `SinglePlayerModeScreen` check for active subscription
- When `isSubscriptionActive` becomes true, telemetry collection starts
- Calls `viewModel.startTelemetryDataInsertion(context)`

**Code Structure**:
```kotlin
LaunchedEffect(state.isSubscriptionActive) {
    if (state.isSubscriptionActive) {
        startTelemetryDataInsertion(viewModel, context)
    }
}
```

### 4. AndroidManifest.xml Updates
**New Permission**: `android.permission.READ_EXTERNAL_STORAGE`

**Purpose**: Allows the app to read device storage information for telemetry data collection.

## Usage Flow

### 1. Device Pairing
1. User generates OTP for device
2. Device subscription becomes active (`isSubscriptionActive = true`)
3. Telemetry data collection automatically starts

### 2. Data Collection Cycle
1. **Every 60 seconds**:
   - Collect available storage space
   - Collect available memory
   - Generate current timestamp
   - Create `DeviceTelemetry` object
   - Insert into Supabase via `AuthUseCase`

2. **Error Handling**:
   - If insertion fails, log error and continue
   - If collection fails, log error and continue
   - Always wait 60 seconds before next attempt

### 3. Data Storage
- Data is stored in Supabase `telemetry_data` table
- Each record contains device ID, timestamp, memory, and storage information
- Historical data is preserved for analysis and monitoring

## Benefits

### 1. Real-time Monitoring
- Continuous device health monitoring
- Storage and memory usage tracking
- Device connectivity status

### 2. Automated Operation
- No manual intervention required
- Runs in background during app operation
- Efficient resource usage

### 3. Data Analytics
- Historical device performance data
- Storage and memory trend analysis
- Device reliability metrics

### 4. Proactive Maintenance
- Identify devices with low storage
- Monitor memory usage patterns
- Track device connectivity

## Technical Considerations

### 1. Performance
- Minimal impact on app performance
- Efficient data collection methods
- Background operation using coroutines

### 2. Battery Life
- 60-second intervals balance data freshness with battery efficiency
- Uses system APIs for minimal power consumption

### 3. Network Usage
- Small data payloads (JSON objects)
- Efficient Supabase integration
- Error handling prevents unnecessary retries

### 4. Privacy & Security
- Only collects device system information
- No personal user data
- Secure transmission via Supabase

## Future Enhancements

### 1. Location Services
- Implement GPS location detection
- Add location-based analytics
- Geographic device distribution

### 2. Additional Metrics
- CPU usage monitoring
- Battery level tracking
- Network connectivity status
- App performance metrics

### 3. Configurable Intervals
- User-adjustable collection frequency
- Different intervals for different metrics
- Adaptive collection based on device state

### 4. Data Visualization
- Real-time dashboard
- Historical trend charts
- Device comparison tools
- Alert system for critical metrics

## Troubleshooting

### Common Issues

1. **Permission Denied**
   - Ensure `READ_EXTERNAL_STORAGE` permission is granted
   - Check Android version compatibility

2. **Data Not Inserting**
   - Verify Supabase connection
   - Check network connectivity
   - Review error logs in console

3. **High Battery Usage**
   - Verify 60-second intervals are working
   - Check for multiple telemetry instances
   - Monitor coroutine lifecycle

### Debug Information
- Console logs show telemetry data insertion status
- Error messages provide detailed failure information
- Success logs confirm data insertion

## Conclusion

This implementation provides a robust, automated system for collecting and storing device telemetry data. It operates seamlessly in the background, providing valuable insights into device health and performance while maintaining minimal impact on app functionality and user experience.

The system is designed to be reliable, efficient, and scalable, making it suitable for production environments with multiple devices and users.

