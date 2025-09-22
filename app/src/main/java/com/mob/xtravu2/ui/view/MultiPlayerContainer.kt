package com.mob.xtravu2.ui.view

import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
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
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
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

    val sortedContainers = playerContainers
        .filter { !it.playlist.isNullOrEmpty() }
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
    var cycleCount by remember { mutableStateOf(0) }

    fun playNextItem() {
        if (container.playlist.isNullOrEmpty()) return

        if (currentIndex >= container.playlist.size) currentIndex = 0

        val item = container.playlist.getOrNull(currentIndex) ?: return
        println("🎬 Playing item: ${item.name} (${item.type}) at index $currentIndex")
    }

    // Common onPlayNext lambda
    val onPlayNext: () -> Unit = {
        if (container.playlist.size == 1) {
            println("🔄 Single item detected, repeating: ${container.playlist[0].name}")
            cycleCount++
            playNextItem()
        } else {
            currentIndex = if (currentIndex + 1 < container.playlist.size) currentIndex + 1 else 0
            println("🔄 Multiple items detected, advancing to index: $currentIndex")
            playNextItem()
        }
    }

    LaunchedEffect(container.playlist?.size ?: 0) {
        if (!container.playlist.isNullOrEmpty()) {
            currentIndex = 0
            playNextItem()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !container.playlist.isNullOrEmpty()) playNextItem()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    key(cycleCount) {
        // Composable content
        Box(modifier = modifier.background(Color.Black)) {
            if (!container.playlist.isNullOrEmpty() && currentIndex < container.playlist.size) {
                val currentItem = container.playlist[currentIndex]
                println("🖼️ Rendering item at index $currentIndex: ${currentItem.name} (${currentItem.type})")
                when (currentItem.type!!.toPlaylistItemType()) {
                    PlaylistItemType.IMAGE -> ImagePlayer(item = currentItem, onPlayNext = onPlayNext)
                    PlaylistItemType.VIDEO -> ExoVideoPlayer(
                        item = currentItem,
                        restartKey = currentIndex,
                        container = container,
                        currentIndex = currentIndex,
                        onIndexChange = { newIndex -> currentIndex = newIndex },
                        onRestartCycleChange = { newCycle -> },
                        onPlayNext = onPlayNext
                    )
                    PlaylistItemType.WEBPAGE -> WebPagePlayer(item = currentItem, onPlayNext = onPlayNext)
                    PlaylistItemType.HTMLPACKAGE -> HtmlPackagePlayer(item = currentItem, onPlayNext = onPlayNext)
                }
            }
        }
    }

}

@Composable
fun ImagePlayer(
    item: PlaylistItem,
    onPlayNext: () -> Unit
) {
    // Start duration timer for image using LaunchedEffect
    LaunchedEffect(item.url, item.duration) {
        val duration = (item.duration!!.toDoubleOrNull() ?: 5.0) * 1000
        println("🖼️ Image duration timer: ${item.name} for ${duration}ms")
        delay(duration.toLong())
        println("🖼️ Image duration timer completed, advancing to next item")
        onPlayNext()
    }
    
    // Only recreate AsyncImage when URL changes, not on every refresh
    key(item.url) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(item.url)
                .allowHardware(false) // ✅ force ARGB_8888 (software)
                .build(),
            contentDescription = item.name,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds
        )
    }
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
    var videoViewRef by remember { mutableStateOf<android.widget.VideoView?>(null) }

    key(restartKey) {
        AndroidView(
            factory = { ctx ->
                android.widget.VideoView(ctx).apply {
                    videoViewRef = this
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setVideoPath(item.url)

                    setOnPreparedListener { mediaPlayer ->
                        mediaPlayer.isLooping = false
                        mediaPlayer.start()
                        println("🎬 Video started: ${item.name}")

                        val durationMs = (item.duration?.toDoubleOrNull() ?: 5.0) * 1000
                        val hasMultipleItems = (container.playlist?.size ?: 0) > 1

                        // ✅ Force cutoff after item.duration
                        scope.launch {
                            delay(durationMs.toLong())
                            if (hasMultipleItems) {
                                println("⏹ Cut video at $durationMs ms → go next")
                                stopPlayback()
                                onPlayNext()
                            } else {
                                println("🔄 Single-item playlist: smooth restart at $durationMs ms")
                                seekTo(0)
                                start()
                                onRestartCycleChange(restartKey + 1)
                            }
                        }
                    }

                    setOnCompletionListener {
                        val hasMultipleItems = (container.playlist?.size ?: 0) > 1
                        println("🎥 Video ended before item.duration, restarting loop…")

                        // ✅ Always restart so video loops until timer decides
                        seekTo(0)
                        start()

                        // If single item, timer will trigger smooth restart forever
                        if (!hasMultipleItems) {
                            println("🔄 Single item: keep looping until cutoff restarts again")
                        }
                    }

                    setOnErrorListener { _, what, extra ->
                        println("❌ Error playing ${item.name}, what=$what, extra=$extra")
                        scope.launch { onPlayNext() }
                        true
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { videoViewRef = it }
        )
    }
}

@Composable
fun ExoVideoPlayer(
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

    // Keep player across recompositions
    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL // we handle looping manually
        }
    }

    // Prepare media
    LaunchedEffect(item.url, restartKey) {
        val mediaItem = MediaItem.fromUri(item.url!!)
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true

        val durationMs = (item.duration?.toDoubleOrNull() ?: 5.0) * 1000
        val hasMultipleItems = (container.playlist?.size ?: 0) > 1

        println("🎬 ExoPlayer started: ${item.name}")

        // ✅ Cutoff after item.duration
        scope.launch {
            delay(durationMs.toLong())
            if (hasMultipleItems) {
                println("⏹ Cut video at $durationMs ms → go next")
                exoPlayer.stop()
                onPlayNext()
            } else {
                println("🔄 Single-item playlist → smooth restart at $durationMs ms")
                exoPlayer.seekTo(0)
                exoPlayer.playWhenReady = true
                onRestartCycleChange(restartKey + 1)
            }
        }
    }

    // Restart loop if video ends before item.duration
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    val hasMultipleItems = (container.playlist?.size ?: 0) > 1
                    println("🎥 Video ended before item.duration")

                    if (!hasMultipleItems) {
                        // Single item → loop until cutoff
                        exoPlayer.seekTo(0)
                        exoPlayer.playWhenReady = true
                    }
                }
            }
        }
        exoPlayer.addListener(listener)

        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // ExoPlayer view
    AndroidView(
        factory = {
            PlayerView(context).apply {
                useController = false
                player = exoPlayer
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
fun WebPagePlayer(
    item: PlaylistItem,
    onPlayNext: () -> Unit
) {
    // Start duration timer for webpage using LaunchedEffect
    LaunchedEffect(item.url, item.duration) {
        val duration = (item.duration!!.toDoubleOrNull() ?: 5.0) * 1000
        println("🌐 Loading webpage: ${item.name} for ${duration}ms")
        delay(duration.toLong())
        println("🌐 Webpage duration completed, advancing to next item")
        onPlayNext()
    }
    
    // Only recreate WebView when URL changes, not on every refresh
    key(item.url) {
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
                    loadUrl(item.url!!)
                    println("🌐 WebView created and loading: ${item.url}")
                }
            },
            update = { webView ->
                // Update existing WebView instead of recreating
                if (webView.url != item.url) {
                    webView.loadUrl(item.url!!)
                    println("🌐 WebView updated with new URL: ${item.url}")
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun HtmlPackagePlayer(
    item: PlaylistItem,
    onPlayNext: () -> Unit
) {
    // Start duration timer for HTML package using LaunchedEffect
    LaunchedEffect(item.url, item.duration) {
        val duration = (item.duration!!.toDoubleOrNull() ?: 5.0) * 1000
        println("📦 Loading HTML package: ${item.name} for ${duration}ms")
        delay(duration.toLong())
        println("📦 HTML package duration completed, advancing to next item")
        onPlayNext()
    }
    
    // Only recreate WebView when URL changes, not on every refresh
    key(item.url) {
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
                    loadUrl(item.url!!)
                    println("📦 WebView created and loading: ${item.url}")
                }
            },
            update = { webView ->
                // Update existing WebView instead of recreating
                if (webView.url != item.url) {
                    webView.loadUrl(item.url!!)
                    println("📦 WebView updated with new URL: ${item.url}")
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}




