package com.mob.xtravu2.ui.view

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mob.xtravu2.data.SupabaseConfig
import com.mob.xtravu2.data.model.ContentType
import com.mob.xtravu2.data.repository.ContentRepository
import com.mob.xtravu2.data.repository.PlaylistRepository
import com.mob.xtravu2.data.repository.SupabaseRepository
import com.mob.xtravu2.domain.usecase.AuthUseCase
import com.mob.xtravu2.ui.viewmodel.AppViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PlayerScreen(viewModel: AppViewModel) {
    val state = viewModel.uiState.collectAsState().value

    // Show playlist mode by default if available
    if (state.isPlaylistMode && state.playerContainers.isNotEmpty()) {
        PlaylistModeScreen(viewModel = viewModel)
    } else {
        SinglePlayerModeScreen(viewModel = viewModel)
    }
}

@Composable
fun PlaylistModeScreen(viewModel: AppViewModel) {
    val state = viewModel.uiState.collectAsState().value
    
    Box(modifier = Modifier.fillMaxSize()) {
        // Background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        )
        
        // Multi-player container - this is the only content we want to show
        if (state.playerContainers.isNotEmpty()) {
            MultiPlayerContainer(
                playerContainers = state.playerContainers,
                viewModel = viewModel,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun SinglePlayerModeScreen(viewModel: AppViewModel) {
    val state = viewModel.uiState.collectAsState().value
    val lifecycleOwner = LocalLifecycleOwner.current

    var currentIndex by remember { mutableStateOf(0) }
    var playbackJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()

    fun playNextItem() {
        playbackJob?.cancel()

        if (currentIndex >= state.contentList.size) {
            currentIndex = 0
        }

        val item = state.contentList.getOrNull(currentIndex) ?: return
        viewModel.playContent(item)

        playbackJob = scope.launch {
            val delayDuration = (item.duration!!.toDouble() * 1000).toLong()
            delay(delayDuration)
            currentIndex = (currentIndex + 1) % state.contentList.size
            playNextItem()
        }
    }

    // Start playback automatically if list has items
    LaunchedEffect(state.contentList) {
        if (state.contentList.isNotEmpty()) {
            currentIndex = 0
            playNextItem()
        }
    }

    // Handle lifecycle pause for videos
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (state.currentContent?.type == ContentType.VIDEO) {
                        viewModel.stopContent()
                        playbackJob?.cancel()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (state.contentList.isNotEmpty()) {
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

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        )

        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(16.dp)
            ) {
                when {
                    state.currentContent != null -> {
                        ContentPlayer(
                            content = state.currentContent!!,
                            onError = { /* Handle error */ },
                            onBack = { viewModel.goBackToContentSelection() }
                        )
                    }
                    else -> {
                        ContentSelection(
                            contentList = state.contentList,
                            onContentSelected = { content ->
                                currentIndex = state.contentList.indexOf(content)
                                playNextItem()
                            }
                        )
                    }
                }
            }

            if (state.currentContent != null) {
                ContentControls(
                    currentContent = state.currentContent!!,
                    onPrevious = {
                        currentIndex =
                            if (currentIndex - 1 < 0) state.contentList.lastIndex else currentIndex - 1
                        playNextItem()
                    },
                    onNext = {
                        currentIndex = (currentIndex + 1) % state.contentList.size
                        playNextItem()
                    },
                    onStop = {
                        viewModel.stopContent()
                        playbackJob?.cancel()
                    }
                )
            }

            UserInfoSection(
                viewModel = viewModel,
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Composable
fun PlayerScreen(viewModel: AppViewModel) {
    val state = viewModel.uiState.collectAsState().value

    // Show playlist mode by default if available
    if (state.isPlaylistMode && state.playerContainers.isNotEmpty()) {
        PlaylistModeScreen(viewModel = viewModel)
    } else {
        SinglePlayerModeScreen(viewModel = viewModel)
    }
}
@Preview
@Composable
fun PlayerScreenPreview() {
    val supabaseConfig = SupabaseConfig()
    val supabaseRepository = SupabaseRepository(supabaseConfig)
    val authUseCase = AuthUseCase(supabaseRepository)
    val contentRepository = ContentRepository()
    val playlistRepository = PlaylistRepository()
    val viewModel = AppViewModel(authUseCase, contentRepository, playlistRepository)
    PlayerScreen(viewModel)
}
@Composable
fun PlaylistModeScreen(viewModel: AppViewModel) {
    val state = viewModel.uiState.collectAsState().value

    Box(modifier = Modifier.fillMaxSize()) {
        // Background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        )

        // Multi-player container - this is the only content we want to show
        if (state.playerContainers.isNotEmpty()) {
            MultiPlayerContainer(
                playerContainers = state.playerContainers,
                viewModel = viewModel,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
@Preview
@Composable
fun PlaylistModeScreenPreview() {
    val supabaseConfig = SupabaseConfig()
    val supabaseRepository = SupabaseRepository(supabaseConfig)
    val authUseCase = AuthUseCase(supabaseRepository)
    val contentRepository = ContentRepository()
    val playlistRepository = PlaylistRepository()
    val viewModel = AppViewModel(authUseCase, contentRepository, playlistRepository)
    PlaylistModeScreen(viewModel)
}
@Composable
fun SinglePlayerModeScreen(viewModel: AppViewModel) {
    val state = viewModel.uiState.collectAsState().value
    val lifecycleOwner = LocalLifecycleOwner.current

    var currentIndex by remember { mutableStateOf(0) }
    var playbackJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()

    fun playNextItem() {
        playbackJob?.cancel()

        if (currentIndex >= state.contentList.size) {
            currentIndex = 0
        }

        val item = state.contentList.getOrNull(currentIndex) ?: return
        viewModel.playContent(item)

        playbackJob = scope.launch {
            val delayDuration = (item.duration!!.toDouble() * 1000).toLong()
            delay(delayDuration)
            currentIndex = (currentIndex + 1) % state.contentList.size
            playNextItem()
        }
    }

    // Start playback automatically if list has items
    LaunchedEffect(state.contentList) {
        if (state.contentList.isNotEmpty()) {
            currentIndex = 0
            playNextItem()
        }
    }

    // Handle lifecycle pause for videos
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (state.currentContent?.type == ContentType.VIDEO) {
                        viewModel.stopContent()
                        playbackJob?.cancel()
                    }
                }

                Lifecycle.Event.ON_RESUME -> {
                    if (state.contentList.isNotEmpty()) {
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

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        )

        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(16.dp)
            ) {
                when {
                    state.currentContent != null -> {
                        ContentPlayer(
                            content = state.currentContent!!,
                            onError = { /* Handle error */ },
                            onBack = { viewModel.goBackToContentSelection() }
                        )
                    }

                    else -> {
                        ContentSelection(
                            contentList = state.contentList,
                            onContentSelected = { content ->
                                currentIndex = state.contentList.indexOf(content)
                                playNextItem()
                            }
                        )
                    }
                }
            }

            if (state.currentContent != null) {
                ContentControls(
                    currentContent = state.currentContent!!,
                    onPrevious = {
                        currentIndex =
                            if (currentIndex - 1 < 0) state.contentList.lastIndex else currentIndex - 1
                        playNextItem()
                    },
                    onNext = {
                        currentIndex = (currentIndex + 1) % state.contentList.size
                        playNextItem()
                    },
                    onStop = {
                        viewModel.stopContent()
                        playbackJob?.cancel()
                    }
                )
            }

            UserInfoSection(
                viewModel = viewModel,
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
@Preview
@Composable
fun SinglePlayerModeScreenPreview() {
    val supabaseConfig = SupabaseConfig()
    val supabaseRepository = SupabaseRepository(supabaseConfig)
    val authUseCase = AuthUseCase(supabaseRepository)
    val contentRepository = ContentRepository()
    val playlistRepository = PlaylistRepository()
    val viewModel = AppViewModel(authUseCase, contentRepository, playlistRepository)
    SinglePlayerModeScreen(viewModel)
}