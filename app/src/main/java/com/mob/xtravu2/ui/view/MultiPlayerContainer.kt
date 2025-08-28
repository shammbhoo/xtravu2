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
        if (container.playlist.isNullOrEmpty()) return
        
        // Ensure currentIndex is within bounds before proceeding
        if (currentIndex >= container.playlist.size) {
            currentIndex = 0
        }
        
        val item = container.playlist.getOrNull(currentIndex) ?: return
        
        playbackJob = scope.launch {
            val delayDuration = (item.duration.toDoubleOrNull() ?: 5.0) * 1000
            delay(delayDuration.toLong())
            
            // Safely increment index with bounds checking
            currentIndex = if (currentIndex + 1 < container.playlist.size) {
                currentIndex + 1
            } else {
                0
            }
            
            playNextItem()
        }
    }
    
    // Start playback automatically
    LaunchedEffect(container.playlist) {
        if (!container.playlist.isNullOrEmpty()) {
            currentIndex = 0
            playNextItem()
        } else {
            currentIndex = 0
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
                    PlaylistItemType.VIDEO -> VideoPlayer(item = item)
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
fun VideoPlayer(item: PlaylistItem) {
    val context = LocalContext.current
    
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
                }
                setOnCompletionListener {
                    // Video completed, will be handled by the timer
                }
            }
        },
        modifier = Modifier.fillMaxSize()
    )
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
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}
