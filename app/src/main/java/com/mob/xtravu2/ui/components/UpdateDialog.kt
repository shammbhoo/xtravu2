package com.mob.xtravu2.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mob.xtravu2.data.manager.UpdateState
import com.mob.xtravu2.data.model.DownloadProgress

@Composable
fun UpdateDialog(
    updateState: UpdateState,
    downloadProgress: DownloadProgress,
    onUpdateClick: () -> Unit,
    onLaterClick: () -> Unit,
    onInstallClick: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (updateState) {
        is UpdateState.UpdateAvailable -> {
            UpdateAvailableDialog(
                updateInfo = updateState.updateInfo,
                onUpdateClick = onUpdateClick,
                onLaterClick = onLaterClick,
                onDismiss = onDismiss,
                modifier = modifier
            )
        }
        is UpdateState.Downloading -> {
            DownloadProgressDialog(
                downloadProgress = downloadProgress,
                onDismiss = onDismiss,
                modifier = modifier
            )
        }
        is UpdateState.Installing -> {
            InstallingDialog(
                onDismiss = onDismiss,
                modifier = modifier
            )
        }
        is UpdateState.Error -> {
            ErrorDialog(
                errorMessage = updateState.message,
                onDismiss = onDismiss,
                modifier = modifier
            )
        }
        else -> {
            // Don't show dialog for other states
        }
    }
}

@Composable
private fun UpdateAvailableDialog(
    updateInfo: com.mob.xtravu2.data.model.UpdateInfo,
    onUpdateClick: () -> Unit,
    onLaterClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Dialog(
        onDismissRequest = if (updateInfo.force_update) { {} } else { onDismiss },
        properties = DialogProperties(
            dismissOnBackPress = !updateInfo.force_update,
            dismissOnClickOutside = !updateInfo.force_update
        )
    ) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Update Available",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Text(
                    text = "Version ${updateInfo.version_name ?: "Unknown"} is available",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                Text(
                    text = updateInfo.release_notes ?: "Bug fixes and performance improvements",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
                
                Spacer(modifier = Modifier.height(24.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!updateInfo.force_update) {
                        OutlinedButton(
                            onClick = onLaterClick,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Later")
                        }
                    }
                    
                    Button(
                        onClick = onUpdateClick,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Update Now")
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadProgressDialog(
    downloadProgress: DownloadProgress,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Add logging to track progress changes
    LaunchedEffect(downloadProgress) {
        android.util.Log.d("UpdateDialog", "Download progress changed: $downloadProgress")
    }
    
    Dialog(
        onDismissRequest = { /* Don't allow dismissing during download */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Downloading Update",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                when (downloadProgress) {
                    is DownloadProgress.Progress -> {
                        Text(
                            text = "Downloading... ${downloadProgress.percentage}%",
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center
                        )
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        LinearProgressIndicator(
                            progress = downloadProgress.percentage / 100f,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    is DownloadProgress.Completed -> {
                        Text(
                            text = "Download Complete!",
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    is DownloadProgress.Error -> {
                        Text(
                            text = "Download Error: ${downloadProgress.message}",
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.error
                        )
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Button(onClick = onDismiss) {
                            Text("Close")
                        }
                    }
                    else -> {
                        Text(
                            text = "Preparing download...",
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InstallingDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Installing Update",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Text(
                    text = "The update is being installed. You can close this dialog.",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                CircularProgressIndicator()
                
                Spacer(modifier = Modifier.height(24.dp))
                
                Button(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    }
}

@Composable
private fun ErrorDialog(
    errorMessage: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Dialog(
        onDismissRequest = onDismiss
    ) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Update Error",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.error
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center
                )
                
                Spacer(modifier = Modifier.height(24.dp))
                
                Button(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    }
}
