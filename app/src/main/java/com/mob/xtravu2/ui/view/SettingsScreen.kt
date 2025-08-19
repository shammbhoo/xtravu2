package com.mob.xtravu2.ui.view

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mob.xtravu2.R
import com.mob.xtravu2.ui.viewmodel.AppViewModel

@Composable
fun SettingsScreenContent(
    onBackClick: () -> Unit = {},
    onPairDeviceClick: () -> Unit = {},
    onChangePasswordClick: () -> Unit = {},
    onNavigateToPlayer: () -> Unit = {},
    onTestSubscription: () -> Unit = {},
    onCheckTableStatus: () -> Unit = {},
    autolaunch: Boolean,
    showProgressBar: Boolean,
    onAutolaunchToggle: () -> Unit = {},
    onShowProgressBarToggle: () -> Unit = {},
    deviceId: String = "",
    deviceOtp: String = "",
    isGeneratingOtp: Boolean = false,
    isSubscriptionActive: Boolean = false,
    error: String? = null
) {
    // 30-second timer effect
  /*  LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(30000) // 30 seconds
        onNavigateToPlayer()
    }*/

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F3F7)) // Light purple-grey background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp)
        ) {
            // Top section with title and back button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Settings",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF6B46C1) // Purple color
                )
                
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Press", fontSize = 16.sp, color = Color.Gray)
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier
                            .size(40.dp)
                            .background(Color(0xFFE2E8F0), RoundedCornerShape(20.dp))
                    ) {
                        Icon(
                            Icons.Default.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                    Text("to go back", fontSize = 16.sp, color = Color.Gray)
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Main content row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(32.dp)
            ) {
                // Left section - Device Pairing
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // QR Code placeholder
                    Box(
                        modifier = Modifier
                            .size(200.dp)
                            .background(Color.White, RoundedCornerShape(12.dp))
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ip_qr),
                            contentDescription = "QR Code",
                            modifier = Modifier.size(120.dp)
                        )

                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text(
                        "Scan QR to pair device",
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))

                    
                    Divider(color = Color.Gray, thickness = 1.dp)
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text(
                        "OR",
                        fontSize = 16.sp,
                        color = Color.Gray
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text(
                        "Enter this code into your dashboard",
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    // Pairing code
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .background(Color(0xFF4A5568), RoundedCornerShape(12.dp))
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isGeneratingOtp) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        } else {
                            Text(
                                if (deviceOtp.isNotEmpty()) deviceOtp else "No OTP",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }


                }

                // Right section - Settings Options
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Pair Device button
                    Button(
                        onClick = onPairDeviceClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF6B46C1)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_mobile),
                                    contentDescription = "Phone",
                                    tint = Color.White
                                )
                                Text(
                                    "Pair Device",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    // Change Password button
                    Button(
                        onClick = onChangePasswordClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF94A3B8)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_lock),
                                    contentDescription = "Lock",
                                    tint = Color.White
                                )
                                Text(
                                    "Change Password",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    // Autolaunch button
                    Button(
                        onClick = onAutolaunchToggle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF94A3B8)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.checkbox_filled),
                                    contentDescription = "checkbox_filled",
                                    tint = Color.White
                                )
                                Text(
                                    "Autolaunch",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White
                                )
                            }
                            
                            if (autolaunch) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Enabled",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    // Show Progress Bar button
                    Button(
                        onClick = onShowProgressBarToggle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF94A3B8)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.checkbox_empty),
                                    contentDescription = "checkbox_empty",
                                    tint = Color.White
                                )
                                Text(
                                    "Show Progress Bar",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White
                                )
                            }
                            
                            if (showProgressBar) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Enabled",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                }
            }
        }
    }
}

@Composable
fun SettingsScreen(viewModel: AppViewModel) {
    val state = viewModel.uiState.collectAsState().value
    var showProgressBar by remember { mutableStateOf(false) }
    var autolaunch by remember { mutableStateOf(true) }
    val context = LocalContext.current

    val deviceId = viewModel.getDeviceId(context)
    
    // Generate OTP only once when the screen is displayed
    LaunchedEffect(deviceId) {
        if (deviceId.isNotEmpty()) {
            viewModel.generateDeviceOtp(deviceId)
        }
    }
    
    // Subscribe to device changes only once when the screen is displayed
    LaunchedEffect(deviceId) {
        if (deviceId.isNotEmpty()) {
            viewModel.subscribeToDeviceChanges(deviceId)
        }
    }
    
    SettingsScreenContent(
        onBackClick = { viewModel.goToOnBoarding() },
        onPairDeviceClick = { /* TODO: Pair device */ },
        onChangePasswordClick = { /* TODO: Change password */ },
        onNavigateToPlayer = { viewModel.goToPlayerScreen() },
        autolaunch = autolaunch,
        showProgressBar = showProgressBar,
        onAutolaunchToggle = { autolaunch = !autolaunch },
        onShowProgressBarToggle = { showProgressBar = !showProgressBar },
        deviceId = deviceId,
        deviceOtp = state.deviceOtp,
        isGeneratingOtp = state.isGeneratingOtp,
        isSubscriptionActive = state.isSubscriptionActive,
        error = state.error, // Pass the error state
    )
}

@Preview(showBackground = true)
@Composable
fun SettingsScreenPreview() {
    var autolaunch by remember { mutableStateOf(true) }
    var showProgressBar by remember { mutableStateOf(false) }
    
    MaterialTheme {
        SettingsScreenContent(
            autolaunch = autolaunch,
            showProgressBar = showProgressBar,
            onAutolaunchToggle = { autolaunch = !autolaunch },
            onShowProgressBarToggle = { showProgressBar = !showProgressBar },
            onNavigateToPlayer = {},
            onTestSubscription = {},
            onCheckTableStatus = {},
            deviceOtp = "xxxxxx",
            isGeneratingOtp = false,
            isSubscriptionActive = true,
            error = null
        )
    }
}