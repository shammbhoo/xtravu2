# Multi-Playlist Player System

This Android application now supports multiple playlists with individual player containers, positioning, and playback functionality according to your JSON playlist structure.

## Features

### 🎯 Multi-Player Support
- **Multiple Player Containers**: Support for multiple independent player instances
- **Positioning System**: Each container can be positioned at specific X, Y coordinates
- **Z-Index Layering**: Containers can be layered with different Z-index values
- **Individual Sizing**: Each container can have different width and height

### 📱 Content Types
- **Images**: PNG, JPG, GIF, etc. with configurable duration
- **Videos**: MP4, AVI, MOV, etc. with automatic playback
- **Web Pages**: HTML content loaded in WebView
- **HTML Packages**: Local HTML content with full web capabilities

### 🎮 Playback Features
- **Automatic Rotation**: Content automatically rotates based on duration
- **Lifecycle Management**: Proper pause/resume handling for videos
- **Error Handling**: Graceful fallbacks for failed content loading
- **Timing Control**: Precise duration control for each content item

## JSON Playlist Structure

### Root Configuration
```json
{
    "container_height": 1080,
    "container_width": 1920,
    "player_type": "mediaplayer",
    "version": 101,
    "mqtt_username": "admin",
    "mqtt_password": "public",
    "mqtt_host_url": "tcp://192.168.31.961:1883",
    "ftpp_url": "http:google.com",
    "playlist": [...]
}
```

### Player Container
```json
{
    "pos_x": 0,           // X position (pixels)
    "pos_y": 0,           // Y position (pixels)
    "pos_z": 10,          // Z-index for layering
    "player_width": 500,  // Container width (pixels)
    "player_height": 500, // Container height (pixels)
    "playlist": [...]     // Array of content items
}
```

### Content Item
```json
{
    "name": "menu_image",
    "subTitle": "menu_image",
    "url": "https://example.com/image.png",
    "thumbnailImage": "",
    "type": "image",      // "image", "video", "webpage", "htmlpackage"
    "duration": "5",      // Duration in seconds
    "resize_mode": "",
    "orientation": "",
    "deviceId": "",
    "lastModified": "",
    "id": 0
}
```

## Usage Instructions

### 1. Default Playlist Mode
The app automatically loads with the sample playlist configuration when launched. You'll see:
- **Main Player Container**: 500x500 pixels at position (0,0) with Z-index 10
- **Secondary Container**: 200x200 pixels at position (10,10) with Z-index 0

### 2. Loading Custom Playlists
1. **Expand the JSON Loader**: Click the "Load Custom Playlist" section at bottom-left
2. **Paste Your JSON**: Copy and paste your playlist JSON configuration
3. **Load Playlist**: Click "Load Playlist" to apply the configuration
4. **Sample JSON**: Use "Load Sample JSON" to see the default configuration

### 3. Debug Information
- **Top-Left**: Playlist configuration overview
- **Top-Right**: Detailed debug information for each container
- **Bottom-Center**: Playlist controls and mode switching

### 4. Mode Switching
- **Playlist Mode**: Shows multiple player containers (default)
- **Single Player Mode**: Traditional single content player
- **Toggle Button**: Switch between modes using the control overlay

## Content Type Support

### Images
- **Formats**: PNG, JPG, GIF, WebP, etc.
- **Features**: Automatic scaling, duration-based rotation
- **Example**: `"type": "image", "duration": "5"`

### Videos
- **Formats**: MP4, AVI, MOV, WebM, etc.
- **Features**: Auto-play, lifecycle management, duration tracking
- **Example**: `"type": "video", "duration": "10"`

### Web Pages
- **Features**: Full web browser support, JavaScript enabled
- **Use Cases**: Live dashboards, web applications, social media
- **Example**: `"type": "webpage", "duration": "30"`

### HTML Packages
- **Features**: Local HTML content, file access, offline support
- **Use Cases**: Interactive presentations, offline content
- **Example**: `"type": "htmlpackage", "duration": "15"`

## Positioning System

### Coordinate System
- **Origin**: Top-left corner (0,0)
- **X-axis**: Left to right (increasing values)
- **Y-axis**: Top to bottom (increasing values)
- **Units**: Pixels

### Z-Index Layering
- **Higher Z-values**: Appear on top
- **Lower Z-values**: Appear behind
- **Example**: Z=10 appears above Z=0

### Container Sizing
- **Width**: Horizontal dimension in pixels
- **Height**: Vertical dimension in pixels
- **Responsive**: Containers maintain aspect ratios

## Advanced Features

### Automatic Playback
- **Sequential Rotation**: Content automatically advances based on duration
- **Looping**: Playlists loop continuously
- **Synchronization**: Multiple containers can play simultaneously

### Lifecycle Management
- **Pause/Resume**: Videos pause when app goes to background
- **Memory Management**: Efficient resource handling
- **Error Recovery**: Graceful fallbacks for failed content

### Performance Optimization
- **Lazy Loading**: Content loads only when needed
- **Memory Efficient**: Proper cleanup of resources
- **Smooth Playback**: Optimized for 60fps performance

## Troubleshooting

### Common Issues

#### Content Not Loading
- Check URL accessibility
- Verify content format support
- Check network permissions

#### Positioning Problems
- Ensure coordinates are within container bounds
- Check Z-index values for proper layering
- Verify pixel values are positive integers

#### Playback Issues
- Check content duration values
- Verify content type compatibility
- Ensure proper file formats

### Debug Tools
- **Debug Overlay**: Shows detailed container information
- **JSON Loader**: Test custom configurations
- **Error Messages**: Clear feedback for issues

## Development Notes

### Architecture
- **MVVM Pattern**: Clean separation of concerns
- **Repository Pattern**: Centralized data management
- **Composable UI**: Modern Jetpack Compose architecture

### Dependencies
- **Coil**: Image loading and caching
- **VideoView**: Native video playback
- **WebView**: Web content rendering
- **Hilt**: Dependency injection

### Customization
- **Content Types**: Easy to add new content types
- **Player Containers**: Flexible positioning system
- **Playlist Items**: Extensible content structure

## Example Use Cases

### Digital Signage
- **Multiple Screens**: Different content on different displays
- **Scheduled Content**: Time-based content rotation
- **Interactive Elements**: Touch-enabled content areas

### Kiosk Systems
- **Information Displays**: Multiple information panels
- **Wayfinding**: Interactive maps and directions
- **Advertising**: Dynamic content rotation

### Control Rooms
- **Monitoring Dashboards**: Real-time data visualization
- **Alert Systems**: Status and notification displays
- **Control Panels**: Interactive control interfaces

## Support

For technical support or feature requests:
- Check the debug overlays for detailed information
- Use the JSON loader to test configurations
- Review the console logs for error details
- Ensure all dependencies are properly configured

---

**Version**: 1.0.0  
**Last Updated**: December 2024  
**Compatibility**: Android API 24+ (Android 7.0+)
