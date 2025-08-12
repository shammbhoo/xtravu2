package com.mob.xtravu2.ui.view

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.mob.xtravu2.ui.viewmodel.AppViewModel


@Composable
fun SettingsScreen(viewModel: AppViewModel) {
    val state = viewModel.uiState.collectAsState().value
    var url by remember { mutableStateOf(state.serverUrl) }
    var interval by remember { mutableStateOf(state.refreshInterval.toString()) }

    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text("Settings", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("✅ Device Activated")

        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("Server URL") },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = interval,
            onValueChange = { interval = it },
            label = { Text("Refresh Interval (sec)") },
            keyboardOptions = KeyboardOptions.Default.copy(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )

        Button(onClick = { /* TODO */ }, modifier = Modifier.fillMaxWidth()) {
            Text("Download Playlist Now")
        }

        Button(onClick = { viewModel.logout() }, modifier = Modifier.fillMaxWidth()) {
            Text("Logout / Reset Device")
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { viewModel.saveSettings(url, interval.toIntOrNull() ?: 30) }) {
                Text("Save")
            }
            Button(onClick = { viewModel.goToSettings() }) {
                Text("Cancel")
            }
        }
    }
}