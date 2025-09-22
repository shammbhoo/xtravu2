package com.mob.xtravu2.ui.view

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.mob.xtravu2.data.model.PlaylistItem
import com.mob.xtravu2.data.model.PlaylistItemType
import com.mob.xtravu2.data.model.toPlaylistItemType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
@Composable
fun UnifiedPlayer(
    playlist: List<PlaylistItem>,
    currentIndex: Int,
    playTrigger: Int,
    onPlayNext: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
            playWhenReady = true
        }
    }

    var currentItem by remember { mutableStateOf<PlaylistItem?>(null) }
    var isVideoPlaying by remember { mutableStateOf(false) }
    var isItemReady by remember { mutableStateOf(false) }
    var showContent by remember { mutableStateOf(false) }
    var previousItem by remember { mutableStateOf<PlaylistItem?>(null) }

    val imageLoader = remember { coil.ImageLoader(context) }
    val webViewCache = remember { mutableMapOf<Int, WebView>() }

    fun preloadNextItem(index: Int) {
        val nextIndex = (index + 1) % playlist.size
        val nextItem = playlist.getOrNull(nextIndex) ?: return

        when (nextItem.type?.toPlaylistItemType()) {
            PlaylistItemType.IMAGE -> {
                val request = coil.request.ImageRequest.Builder(context)
                    .data(nextItem.url)
                    .memoryCacheKey(nextItem.url)
                    .build()
                imageLoader.enqueue(request)
            }
            PlaylistItemType.WEBPAGE,
            PlaylistItemType.HTMLPACKAGE -> {
                // Skip preloading for WebViews since we create fresh instances
                println("🌐 Skipping WebView preload - will create fresh instance when needed")
            }
            else -> {}
        }
    }

    // Update current item and handle its playback
    LaunchedEffect(currentIndex, playlist, playTrigger) {
        if (playlist.isEmpty() || currentIndex >= playlist.size) return@LaunchedEffect
        val item = playlist[currentIndex]
        
        // Store previous item for smooth transition
        previousItem = currentItem
        currentItem = item
        isItemReady = false
        showContent = false
        println("🎯 Displaying item: ${item.name} (${item.type}) at index $currentIndex")
        
        // For WebViews, always create fresh instances to ensure content updates
        if (item.type?.toPlaylistItemType() == PlaylistItemType.WEBPAGE || 
            item.type?.toPlaylistItemType() == PlaylistItemType.HTMLPACKAGE) {
            // Clear WebView cache to force fresh loading
            webViewCache.values.forEach { it.destroy() }
            webViewCache.clear()
            println("🌐 Cleared WebView cache for fresh content loading")
        } else {
            // Clean up old WebViews to prevent conflicts
            webViewCache.keys.filter { it != currentIndex }.forEach { index ->
                webViewCache[index]?.destroy()
                webViewCache.remove(index)
            }
        }

        when (item.type?.toPlaylistItemType()) {
            PlaylistItemType.VIDEO -> {
                println("🎥 Starting video: ${item.name} with duration: ${item.duration}")
                isVideoPlaying = true
                
                // Always use the main exoPlayer for simplicity
                val mediaItem = MediaItem.Builder()
                    .setUri(item.url ?: "")
                    .setTag(item)
                    .build()
                exoPlayer.setMediaItem(mediaItem)
                exoPlayer.prepare()
                exoPlayer.play()
                // showContent will be set when video actually starts playing
                
                // Handle video duration - only if duration is specified and shorter than video length
                val durationMs = (item.duration?.toDoubleOrNull() ?: 0.0) * 1000
                if (durationMs > 0) {
                    println("🎥 Setting custom duration timer: ${durationMs}ms")
                    delay(durationMs.toLong())
                    if (isVideoPlaying) {
                        println("🎥 Custom duration reached, calling onPlayNext")
                        isVideoPlaying = false
                        onPlayNext()
                        println("🎥 onPlayNext called successfully")
                    } else {
                        println("🎥 Video is no longer playing, skipping onPlayNext")
                    }
                } else {
                    println("🎥 No custom duration, letting ExoPlayer handle natural end")
                }
            }
            PlaylistItemType.IMAGE -> {
                println("🖼️ Starting image: ${item.name} with duration: ${item.duration}")
                isVideoPlaying = false
                exoPlayer.pause()
                isItemReady = true
                showContent = true
                val durationMs = (item.duration?.toDoubleOrNull() ?: 5.0) * 1000
                delay(durationMs.toLong())
                onPlayNext()
            }
            PlaylistItemType.WEBPAGE,
            PlaylistItemType.HTMLPACKAGE -> {
                println("🌐 Starting webpage: ${item.name} with duration: ${item.duration}")
                isVideoPlaying = false
                exoPlayer.pause()
                isItemReady = true
                showContent = true
                val durationMs = (item.duration?.toDoubleOrNull() ?: 10.0) * 1000
                delay(durationMs.toLong())
                onPlayNext()
            }
            else -> {
                println("❓ Unknown type: ${item.type} for item: ${item.name}")
                isVideoPlaying = false
                exoPlayer.pause()
                isItemReady = true
                showContent = true
                delay(5000)
                onPlayNext()
            }
        }
    }

    // Handle video playback end and ready state
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                println("🎥 Playback state changed: $state, isVideoPlaying: $isVideoPlaying")
                if (state == Player.STATE_ENDED && isVideoPlaying) {
                    println("🎥 Video ended naturally, calling onPlayNext")
                    isVideoPlaying = false
                    onPlayNext()
                    println("🎥 onPlayNext called from ExoPlayer listener")
                }
            }
            
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && isVideoPlaying) {
                    isItemReady = true
                    showContent = true
                    println("🎥 Video is now playing and ready to show")
                }
            }
            
            override fun onPlayerStateChanged(playWhenReady: Boolean, playbackState: Int) {
                if (playbackState == Player.STATE_READY && playWhenReady && isVideoPlaying) {
                    isItemReady = true
                    showContent = true
                    println("🎥 Video is ready to play")
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()

            // Destroy all WebViews on dispose
            webViewCache.values.forEach { it.destroy() }
            webViewCache.clear()
        }
    }

    // Preload next item
    LaunchedEffect(currentIndex) { preloadNextItem(currentIndex) }

    // UI Layer
    Box(Modifier.fillMaxSize()) {
        // Show previous content while new content loads (for smooth transitions)
        if (!showContent && previousItem != null) {
            when (previousItem?.type?.toPlaylistItemType()) {
                PlaylistItemType.VIDEO -> {
                    // Keep showing the previous video until new one is ready
                    AndroidView(
                        factory = {
                            PlayerView(context).apply {
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                                player = exoPlayer
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                PlaylistItemType.IMAGE -> {
                    AsyncImage(
                        model = previousItem?.url,
                        contentDescription = previousItem?.name,
                        imageLoader = imageLoader,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds
                    )
                }
                PlaylistItemType.WEBPAGE,
                PlaylistItemType.HTMLPACKAGE -> {
                    val index = playlist.indexOf(previousItem!!)
                    val cachedWebView = webViewCache[index]
                    if (cachedWebView != null) {
                        AndroidView(factory = { cachedWebView }, modifier = Modifier.fillMaxSize())
                    }
                }
                else -> {}
            }
        }
        
        // Show new content when ready
        if (showContent) {
            // Video
            if (currentItem?.type?.toPlaylistItemType() == PlaylistItemType.VIDEO && isVideoPlaying) {
                AndroidView(
                    factory = {
                        PlayerView(context).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                            player = exoPlayer
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Image
            currentItem?.takeIf { it.type?.toPlaylistItemType() == PlaylistItemType.IMAGE }?.let { item ->
                AsyncImage(
                    model = item.url,
                    contentDescription = item.name,
                    imageLoader = imageLoader,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds
                )
            }

            // WebView
            currentItem?.takeIf {
                it.type?.toPlaylistItemType() == PlaylistItemType.WEBPAGE ||
                        it.type?.toPlaylistItemType() == PlaylistItemType.HTMLPACKAGE
            }?.let { item ->
                val index = playlist.indexOf(item)
                println("🌐 Rendering webpage: ${item.name} at index $index with URL: ${item.url}")
                
                // Always create fresh WebView to ensure content updates
                AndroidView(factory = { ctx ->
                    WebView(ctx).apply {
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            loadWithOverviewMode = true
                            useWideViewPort = true
                            builtInZoomControls = false
                            displayZoomControls = false
                            setSupportZoom(false)
                            allowFileAccess = true
                            allowContentAccess = true
                            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                println("🌐 WebView page loaded successfully: $url")
                                // Make sure WebView is visible after loading
                                view?.visibility = android.view.View.VISIBLE
                            }
                            override fun onReceivedError(view: WebView?, errorCode: Int, description: String?, failingUrl: String?) {
                                super.onReceivedError(view, errorCode, description, failingUrl)
                                println("🌐 WebView error: $description for URL: $failingUrl")
                            }
                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                println("🌐 WebView started loading: $url")
                            }
                        }
                        visibility = android.view.View.VISIBLE
                        loadUrl(item.url!!)
                        println("🌐 Created fresh WebView and loaded URL: ${item.url}")
                    }
                }, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

