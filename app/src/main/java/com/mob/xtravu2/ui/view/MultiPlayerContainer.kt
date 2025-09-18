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
    var playbackJob by remember { mutableStateOf<Job?>(null) }
    var restartCycle by remember { mutableStateOf(0) }
    var shouldAdvance by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun playNextItem() {
        playbackJob?.cancel()

        if (container.playlist.isNullOrEmpty()) return
        if (currentIndex >= container.playlist.size) currentIndex = 0

        val item = container.playlist.getOrNull(currentIndex) ?: return
        println("🎬 Playing item: ${item.name} (${item.type}) at index $currentIndex")

        // Create coroutine job for ALL item types to respect duration
        playbackJob = scope.launch {
            val delayDuration = (item.duration!!.toDoubleOrNull() ?: 5.0) * 1000
            println("⏱️ Playing ${item.name} for ${delayDuration}ms (duration: ${item.duration})")
            delay(delayDuration.toLong())

            // Signal that we should advance to next item
            shouldAdvance = true
            println("🔄 Signaling to advance to next item")
        }
    }

    // Start playback when playlist changes
    LaunchedEffect(container.playlist?.size ?: 0) {
        if (!container.playlist.isNullOrEmpty()) {
            currentIndex = 0
            shouldAdvance = false
            playNextItem()
        }
    }

    // Watch for shouldAdvance changes and advance to next item
    LaunchedEffect(shouldAdvance) {
        if (shouldAdvance && !container.playlist.isNullOrEmpty()) {
            val nextIndex = if (currentIndex + 1 < container.playlist.size) currentIndex + 1 else 0
            currentIndex = nextIndex
            shouldAdvance = false
            println("🔄 Advanced to next item at index: $currentIndex")
            playNextItem()
        }
    }

    // Lifecycle handling
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> playbackJob?.cancel()
                Lifecycle.Event.ON_RESUME -> if (!container.playlist.isNullOrEmpty()) playNextItem()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            playbackJob?.cancel()
        }
    }

    Box(modifier = modifier.background(Color.Black)) {
        if (!container.playlist.isNullOrEmpty() && currentIndex < container.playlist.size) {
            val currentItem = container.playlist[currentIndex]
            println("🖼️ Rendering item at index $currentIndex: ${currentItem.name} (${currentItem.type})")
            when (currentItem.type!!.toPlaylistItemType()) {
                PlaylistItemType.IMAGE -> ImagePlayer(item = currentItem)
                PlaylistItemType.VIDEO -> VideoPlayer(
                    item = currentItem,
                    restartKey = currentIndex, // Use currentIndex as key to recreate VideoPlayer
                    container = container,
                    currentIndex = currentIndex,
                    onIndexChange = { newIndex -> currentIndex = newIndex },
                    onRestartCycleChange = { newCycle -> restartCycle = newCycle },
                    onPlayNext = {
                        // Advance index here
                        currentIndex =
                            if (currentIndex + 1 < container.playlist.size) currentIndex + 1 else 0
                        playNextItem()
                    }
                )
                PlaylistItemType.WEBPAGE -> WebPagePlayer(item = currentItem)
                PlaylistItemType.HTMLPACKAGE -> HtmlPackagePlayer(item = currentItem)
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

    key(restartKey) {
        println("🎬 Creating VideoPlayer with key: $restartKey for video: ${item.name}")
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
                        println("🎥 Video started: ${item.name}")
                    }

                    setOnCompletionListener {
                        println("🎥 Video completed: ${item.name}")
                        // If video ends before duration, restart it to fill the time
                        // But only if there are multiple items in the playlist
                        val videoDuration = item.duration!!.toDoubleOrNull() ?: 5.0
                        val videoLengthMs = duration

                        if (container.playlist.size==1){
                            println("🔄 Video is shorter than duration, restarting to fill time (multiple items)")
                            start()
                        }
                        else{
                            val hasMultipleItems = container.playlist?.size ?: 0 > 1

                            if (videoLengthMs > 0 && videoLengthMs < (videoDuration * 1000) && hasMultipleItems) {
                                println("🔄 Video is shorter than duration, restarting to fill time (multiple items)")
                                start()
                            } else {
                                println("🔄 Video completed, advancing to next item")
                                scope.launch {
                                    onPlayNext()
                                }
                            }
                        }

                    }

                    setOnErrorListener { _, what, extra ->
                        println("❌ Video error: ${item.name}, what=$what, extra=$extra")
                        scope.launch {
                            onPlayNext() // ✅ Skip to next if error
                        }
                        true
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun WebPagePlayer(item: PlaylistItem) {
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
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
fun HtmlPackagePlayer(item: PlaylistItem) {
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
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}




