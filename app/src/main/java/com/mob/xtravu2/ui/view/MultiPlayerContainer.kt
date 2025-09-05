package com.mob.xtravu2.ui.view

import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import com.mob.xtravu2.data.model.PlayerContainer
import com.mob.xtravu2.data.model.PlaylistItem
import com.mob.xtravu2.data.model.PlaylistItemType
import com.mob.xtravu2.data.model.toPlaylistItemType
import com.mob.xtravu2.ui.viewmodel.AppViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MultiPlayerContainer(
    playerContainers: List<PlayerContainer>,
    viewModel: AppViewModel,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    
    // Sort containers by z-index for proper layering and filter out containers with null/empty playlists
    val sortedContainers = playerContainers
        .filter { !it.playlist.isNullOrEmpty() } // Only include containers with valid playlists
        .sortedBy { it.pos_z }
    
    Box(modifier = modifier.fillMaxSize()) {
        sortedContainers.forEach { container ->
            PlayerContainer(
                container = container,
                viewModel = viewModel,
                lifecycleOwner = lifecycleOwner,
                modifier = Modifier
                    .offset(
                        x = container.pos_x.dp,
                        y = container.pos_y.dp
                    )
                    .size(
                        width = container.player_width.dp,
                        height = container.player_height.dp
                    )
                    .zIndex(container.pos_z.toFloat())
            )
        }
    }
}

@Composable
fun PlayerContainer(
    container: PlayerContainer,
    viewModel: AppViewModel,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    modifier: Modifier = Modifier
) {
    var currentIndex by remember { mutableStateOf(0) }
    var playbackJob by remember { mutableStateOf<Job?>(null) }
    var restartCycle by remember { mutableStateOf(0) } // Track restart cycles
    val scope = rememberCoroutineScope()
    
    // Ensure currentIndex is always within bounds
    LaunchedEffect(container.playlist, currentIndex) {
        if (!container.playlist.isNullOrEmpty() && currentIndex >= container.playlist.size) {
            currentIndex = 0
        }
    }
    
    fun playNextItem() {
        playbackJob?.cancel()
        
        // Add null safety check for playlist
        if (container.playlist.isNullOrEmpty()) {
            println("❌ Playlist is null or empty, cannot play next item")
            return
        }
        
        // Ensure currentIndex is within bounds before proceeding
        if (currentIndex >= container.playlist.size) {
            println("⚠️ Current index $currentIndex is out of bounds, resetting to 0")
            currentIndex = 0
        }
        
        val item = container.playlist.getOrNull(currentIndex) ?: return
        
        // Debug logging
        println("🎬 Playing item: ${item.name} (${item.type}) at index $currentIndex, duration: ${item.duration}s, playlist size: ${container.playlist.size}")
        println("📋 Full playlist: ${container.playlist.mapIndexed { idx, it -> "$idx:${it.name}" }.joinToString(", ")}")
        
        playbackJob = scope.launch {
            val delayDuration = (item.duration.toDoubleOrNull() ?: 5.0) * 1000
            println("⏱️ Waiting ${delayDuration}ms for item: ${item.name}")
            delay(delayDuration.toLong())
            
            // For single item playlist, restart the same item (index 0)
            // For multiple items, move to next item or loop back to start
            if (container.playlist.size == 1) {
                // Single item playlist - restart the same item
                println("🔄 Single item playlist - restarting item: ${item.name}")
                currentIndex = 0
                restartCycle++ // Increment restart cycle to force video recreation
            } else {
                // Multiple items - move to next or loop back
                val nextIndex = if (currentIndex + 1 < container.playlist.size) {
                    currentIndex + 1
                } else {
                    0
                }
                println("➡️ Moving from index $currentIndex to $nextIndex (playlist size: ${container.playlist.size})")
                currentIndex = nextIndex
            }
            
            println("🔄 Calling playNextItem() again with new index: $currentIndex")
            playNextItem()
        }
    }
    
    // Start playback automatically - use a stable key to prevent unnecessary restarts
    LaunchedEffect(container.playlist?.size ?: 0) {
        println("🚀 LaunchedEffect triggered - playlist size: ${container.playlist?.size ?: 0}")
        if (!container.playlist.isNullOrEmpty()) {
            currentIndex = 0
            println("🎬 Starting playback with ${container.playlist.size} items")
            playNextItem()
        } else {
            currentIndex = 0
            println("❌ No playlist items available")
        }
    }
    
    // Handle lifecycle
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (container.playlist?.getOrNull(currentIndex)?.type == "video" && currentIndex < (container.playlist?.size ?: 0)) {
                        playbackJob?.cancel()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (!container.playlist.isNullOrEmpty() && currentIndex < container.playlist.size) {
                        playNextItem()
                    }
                }
                else -> {}
            }
        }
        
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            playbackJob?.cancel()
        }
    }
    
    Box(
        modifier = modifier
            .background(Color.Black)
    ) {
        if (!container.playlist.isNullOrEmpty() && currentIndex < container.playlist.size) {
            val currentItem = container.playlist.getOrNull(currentIndex)
            currentItem?.let { item ->
                when (item.type.toPlaylistItemType()) {
                    PlaylistItemType.IMAGE -> ImagePlayer(item = item)
                    PlaylistItemType.VIDEO -> VideoPlayer(
                        item = item, 
                        restartKey = restartCycle,
                        container = container,
                        currentIndex = currentIndex,
                        onIndexChange = { newIndex -> currentIndex = newIndex },
                        onRestartCycleChange = { newCycle -> restartCycle = newCycle },
                        onPlayNext = { playNextItem() }
                    )
                    PlaylistItemType.WEBPAGE -> WebPagePlayer(item = item)
                    PlaylistItemType.HTMLPACKAGE -> HtmlPackagePlayer(item = item)
                }
            }
        }
    }
}

@Composable
fun ImagePlayer(item: PlaylistItem) {
    AsyncImage(
        model = item.url,
        contentDescription = item.name,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.FillBounds
    )
}

@Composable
fun VideoPlayer(
    item: PlaylistItem, 
    restartKey: Int = 0,
    container: PlayerContainer,
    currentIndex: Int,
    onIndexChange: (Int) -> Unit,
    onRestartCycleChange: (Int) -> Unit,
    onPlayNext: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    // Use key() modifier to force recomposition when restartKey changes
    key(restartKey) {
        AndroidView(
            factory = { context ->
                android.widget.VideoView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setVideoPath(item.url)
                    setOnPreparedListener { mediaPlayer ->
                        mediaPlayer.isLooping = false
                        mediaPlayer.start()
                        println("🎥 Video started: ${item.name} (restart key: $restartKey)")
                        println("🎥 Video duration: ${mediaPlayer.duration}ms, expected: ${item.duration}s")
                    }
                    setOnCompletionListener {
                        println("🎥 Video completed: ${item.name} - triggering immediate next item")
                        // Video completed, trigger next item immediately
                        scope.launch {
                            // Move to next item immediately
                            if (container.playlist.size == 1) {
                                // Single item playlist - restart the same item
                                println("🔄 Single item playlist - restarting item: ${item.name}")
                                onIndexChange(0)
                                onRestartCycleChange(restartKey + 1)
                            } else {
                                // Multiple items - move to next or loop back
                                val nextIndex = if (currentIndex + 1 < container.playlist.size) {
                                    currentIndex + 1
                                } else {
                                    0
                                }
                                println("➡️ Video completed - moving from index $currentIndex to $nextIndex (playlist size: ${container.playlist.size})")
                                onIndexChange(nextIndex)
                                println("🔄 Video completion - calling playNextItem() with new index: $nextIndex")
                            }
                            onPlayNext()
                        }
                    }
                    setOnErrorListener { _, what, extra ->
                        println("🎥 Video error: ${item.name}, what: $what, extra: $extra")
                        false
                    }
                    
                    // Override key handling to allow remote navigation to work
                    setOnKeyListener { view, keyCode, event ->
                        android.util.Log.d("VideoPlayer", "🎥 VideoView key event: $keyCode, action: ${event.action}")
                        when (keyCode) {
                            android.view.KeyEvent.KEYCODE_DPAD_UP,
                            android.view.KeyEvent.KEYCODE_DPAD_DOWN,
                            android.view.KeyEvent.KEYCODE_DPAD_LEFT,
                            android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
                            android.view.KeyEvent.KEYCODE_DPAD_CENTER -> {
                                // Don't consume these keys - let them bubble up to MainActivity
                                android.util.Log.d("VideoPlayer", "🎯 Not consuming DPAD key: $keyCode")
                                false
                            }
                            else -> {
                                // Let VideoView handle other keys (like media controls)
                                android.util.Log.d("VideoPlayer", "🎮 Handling other key: $keyCode")
                                onKeyDown(keyCode, event)
                            }
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun WebPagePlayer(item: PlaylistItem) {
    val context = LocalContext.current
    
    AndroidView(
            factory = { context ->
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    webViewClient = WebViewClient()
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        loadWithOverviewMode = true
                        useWideViewPort = true
                    }
                    loadUrl(item.url)
                    
                    // Override key handling to allow remote navigation to work
                    setOnKeyListener { view, keyCode, event ->
                        android.util.Log.d("WebPagePlayer", "🌐 WebView key event: $keyCode, action: ${event.action}")
                        when (keyCode) {
                            android.view.KeyEvent.KEYCODE_DPAD_UP,
                            android.view.KeyEvent.KEYCODE_DPAD_DOWN,
                            android.view.KeyEvent.KEYCODE_DPAD_LEFT,
                            android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
                            android.view.KeyEvent.KEYCODE_DPAD_CENTER -> {
                                // Don't consume these keys - let them bubble up to MainActivity
                                android.util.Log.d("WebPagePlayer", "🎯 Not consuming DPAD key: $keyCode")
                                false
                            }
                            else -> {
                                // Let WebView handle other keys
                                android.util.Log.d("WebPagePlayer", "🎮 Handling other key: $keyCode")
                                onKeyDown(keyCode, event)
                            }
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )
}

@Composable
fun HtmlPackagePlayer(item: PlaylistItem) {
    val context = LocalContext.current
    
    AndroidView(
            factory = { context ->
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    webViewClient = WebViewClient()
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowFileAccess = true
                        allowContentAccess = true
                    }
                    loadUrl(item.url)
                    
                    // Override key handling to allow remote navigation to work
                    setOnKeyListener { view, keyCode, event ->
                        android.util.Log.d("WebPagePlayer", "🌐 WebView key event: $keyCode, action: ${event.action}")
                        when (keyCode) {
                            android.view.KeyEvent.KEYCODE_DPAD_UP,
                            android.view.KeyEvent.KEYCODE_DPAD_DOWN,
                            android.view.KeyEvent.KEYCODE_DPAD_LEFT,
                            android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
                            android.view.KeyEvent.KEYCODE_DPAD_CENTER -> {
                                // Don't consume these keys - let them bubble up to MainActivity
                                android.util.Log.d("WebPagePlayer", "🎯 Not consuming DPAD key: $keyCode")
                                false
                            }
                            else -> {
                                // Let WebView handle other keys
                                android.util.Log.d("WebPagePlayer", "🎮 Handling other key: $keyCode")
                                onKeyDown(keyCode, event)
                            }
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )
}
