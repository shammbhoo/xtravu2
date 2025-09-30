package com.mob.xtravu2.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.PlaybackException
import com.mob.xtravu2.data.model.PlaylistItem
import com.mob.xtravu2.ui.model.VideoErrorType
import com.mob.xtravu2.utils.VideoFallbackStrategy
import com.mob.xtravu2.utils.FallbackAction
import kotlinx.coroutines.delay

@Composable
fun VideoErrorHandler(
    item: PlaylistItem,
    error: PlaybackException?,
    onRetry: () -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showErrorDialog by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var errorType by remember { mutableStateOf<VideoErrorType?>(null) }
    var retryCount by remember { mutableStateOf(0) }
    var isRetrying by remember { mutableStateOf(false) }
    
    // Update error state when error changes
    LaunchedEffect(error) {
        if (error != null) {
            val strategy = VideoFallbackStrategy.getFallbackStrategy(context, item, error)
            errorMessage = strategy.errorMessage
            errorType = VideoFallbackStrategy.mapErrorToType(error)
            showErrorDialog = true
            retryCount = 0
        }
    }
    
    // Handle retry logic
    LaunchedEffect(isRetrying) {
        if (isRetrying && error != null) {
            val strategy = VideoFallbackStrategy.getFallbackStrategy(context, item, error)
            val maxRetries = VideoFallbackStrategy.getMaxRetryCount(strategy.fallbackActions.first().let { 
                when (it) {
                    FallbackAction.RETRY_WITH_BACKOFF -> VideoErrorType.NETWORK_ERROR
                    FallbackAction.RETRY_ONCE -> VideoErrorType.UNKNOWN_ERROR
                    else -> VideoErrorType.UNKNOWN_ERROR
                }
            })
            
            if (retryCount < maxRetries) {
                delay(strategy.retryDelay)
                retryCount++
                onRetry()
            } else {
                isRetrying = false
                showErrorDialog = true
            }
        }
    }
    
    // Error dialog
    if (showErrorDialog && error != null) {
        val strategy = VideoFallbackStrategy.getFallbackStrategy(context, item, error)
        
        VideoErrorDialog(
            errorMessage = errorMessage,
            errorType = errorType,
            onDismiss = {
                showErrorDialog = false
                onDismiss()
            },
            onRetry = {
                showErrorDialog = false
                isRetrying = true
            },
            onSkip = {
                showErrorDialog = false
                onSkip()
            }
        )
    }
}

@Composable
fun VideoErrorSnackbarHandler(
    item: PlaylistItem,
    error: PlaybackException?,
    onRetry: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showSnackbar by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var retryCount by remember { mutableStateOf(0) }
    
    // Update error state when error changes
    LaunchedEffect(error) {
        if (error != null) {
            val strategy = VideoFallbackStrategy.getFallbackStrategy(context, item, error)
            errorMessage = strategy.errorMessage
            showSnackbar = true
            retryCount = 0
            
            // Auto-dismiss after showing error
            delay(5000)
            showSnackbar = false
        }
    }
    
    if (showSnackbar && error != null) {
        val strategy = VideoFallbackStrategy.getFallbackStrategy(context, item, error)
        
        VideoErrorSnackbar(
            errorMessage = errorMessage,
            onDismiss = { showSnackbar = false },
            onRetry = if (strategy.shouldRetry) {
                {
                    retryCount++
                    onRetry()
                    showSnackbar = false
                }
            } else null,
            modifier = modifier
        )
    }
}

@Composable
fun VideoErrorOverlay(
    item: PlaylistItem,
    error: PlaybackException?,
    onRetry: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showOverlay by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    
    // Update error state when error changes
    LaunchedEffect(error) {
        if (error != null) {
            val strategy = VideoFallbackStrategy.getFallbackStrategy(context, item, error)
            errorMessage = strategy.errorMessage
            showOverlay = true
        }
    }
    
    if (showOverlay && error != null) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "⚠️ Video Error",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = onSkip) {
                            Text("Skip")
                        }
                        
                        Button(onClick = onRetry) {
                            Text("Retry")
                        }
                    }
                }
            }
        }
    }
}
