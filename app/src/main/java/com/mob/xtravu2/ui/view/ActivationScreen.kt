package com.mob.xtravu2.ui.view

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.mob.xtravu2.ui.viewmodel.AppViewModel


@Composable
fun ActivationScreen(viewModel: AppViewModel) {
    val state = viewModel.uiState.collectAsState().value

    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Lock, contentDescription = "Lock", modifier = Modifier.size(40.dp))
        Text("Device Activation", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))
        Text("Your Activation Code:", fontSize = 18.sp)
        Text(state.activationCode, fontSize = 36.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))
        Button(onClick = { viewModel.activateDevice() }) {
            Text("Activate Device")
        }
        Spacer(Modifier.height(10.dp))
        Text("Code refreshes every 60 seconds")
    }
}