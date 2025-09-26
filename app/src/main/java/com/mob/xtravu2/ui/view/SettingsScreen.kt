package com.mob.xtravu2.ui.view

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image as FoundationImage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.res.stringResource
import com.mob.xtravu2.R
import com.mob.xtravu2.ui.viewmodel.AppViewModel

@Composable
fun SettingsScreenContent(
    onBackClick: () -> Unit = {},
    onPairDeviceClick: () -> Unit = {},
    onChangePasswordClick: () -> Unit = {},
    autolaunch: Boolean,
    showProgressBar: Boolean,
    onAutolaunchToggle: () -> Unit = {},
    onShowProgressBarToggle: () -> Unit = {},
    onTestRealtimeClick: () -> Unit = {},
    onTestRawRealtimeClick: () -> Unit = {},
    onForceStartUnifiedChannelClick: () -> Unit = {},
    deviceId: String = "",
    deviceOtp: String = "",
    isGeneratingOtp: Boolean = false,
    error: String? = null,
    qrCodeBitmap: android.graphics.Bitmap? = null,
    selectedButton: String = "",
    isPairedOtp: Boolean
) {

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F3F7)) // Light purple-grey background
    )
    {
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

            Spacer(modifier = Modifier.height(16.dp))

            // Main content row - dynamic based on selected button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            )
            {
                // Left section - Dynamic content based on selected button
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when (selectedButton) {
                        "changePassword" -> {
                            ChangePasswordIllustration()
                        }
                        "autolaunch" -> {
                            AutolaunchIllustration()
                        }
                        "showProgressBar" -> {
                            ShowProgressBarIllustration()
                        }
                        else -> {
                            // Default - Device Pairing content/*  */
                            if (isPairedOtp){
                                AlreadyDevicePairingContent(isPairedOtp,deviceId)
                            }
                            else{
                                DevicePairingContent(
                                    deviceId = deviceId,
                                    deviceOtp = deviceOtp,
                                    isGeneratingOtp = isGeneratingOtp,
                                    error = error,
                                    qrCodeBitmap = qrCodeBitmap
                                )
                            }

                        }
                    }
                }

                // Right section - Settings Options
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Pair Device button
                    if(isPairedOtp){
                        // Paired Device Button
                        Button(
                            onClick = onPairDeviceClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selectedButton == "pairDevice") Color(0xFF6B46C1) else Color(0xFF94A3B8)
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                        {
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
                                        "Device is already paired",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                    else{
                        Button(
                            onClick = onPairDeviceClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selectedButton == "pairDevice") Color(0xFF6B46C1) else Color(0xFF94A3B8)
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
                    }


                    // Change Password button
                    AnimatedVisibility(visible = false){
                        Button(
                            onClick = onChangePasswordClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selectedButton == "changePassword") Color(0xFF6B46C1) else Color(0xFF94A3B8)
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                        {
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
                    }


                    // Autolaunch button
                    Button(
                        onClick = onAutolaunchToggle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selectedButton == "autolaunch") Color(0xFF6B46C1) else Color(0xFF94A3B8)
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
                                if (autolaunch) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.checkbox_filled),
                                        contentDescription = "checkbox_filled",
                                        tint = Color.White
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(id = R.drawable.checkbox_empty),
                                        contentDescription = "checkbox_empty",
                                        tint = Color.White
                                    )
                                }
                                Text(
                                    "Autolaunch",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White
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
                            containerColor = if (selectedButton == "showProgressBar") Color(0xFF6B46C1) else Color(0xFF94A3B8)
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
                                if (showProgressBar) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.checkbox_filled),
                                        contentDescription = "checkbox_filled",
                                        tint = Color.White
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(id = R.drawable.checkbox_empty),
                                        contentDescription = "checkbox_empty",
                                        tint = Color.White
                                    )
                                }
                                Text(
                                    "Show Progress Bar",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White
                                )
                            }
                        }
                    }
                    
                    // Test Realtime Connection button
                    Button(
                        onClick = onTestRealtimeClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF10B981)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Test Realtime Connection",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White
                            )
                        }
                    }
                    
                    // Test Raw Realtime Connection button
                    Button(
                        onClick = onTestRawRealtimeClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFEF4444)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Test Raw Realtime (Debug)",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White
                            )
                        }
                    }
                    
                    // Force Start Unified Channel button
                    Button(
                        onClick = onForceStartUnifiedChannelClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF8B5CF6)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Force Start Unified Channel",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}


@Composable
fun AlreadyDevicePairingContent(isPaired: Boolean,deviceId: String){
    if (isPaired){
        Spacer(modifier = Modifier.height(50.dp))
        Text(
            stringResource(R.string.device_id, deviceId),
            fontSize = 12.sp,
            color = Color.Gray,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            stringResource(R.string.to_unpair_this_device_go_to_https_techworksworld_com_display_and_click_unpair_device_button),
            fontSize = 16.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))



    }
}
// Device Pairing Content Component
@Composable
fun DevicePairingContent(
    deviceId: String = "",
    deviceOtp: String = "",
    isGeneratingOtp: Boolean = false,
    error: String? = null,
    qrCodeBitmap: android.graphics.Bitmap? = null
) {
    // QR Code display
    Box(
        modifier = Modifier
            .size(180.dp)
            .background(Color.White, RoundedCornerShape(12.dp))
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {

        if (isGeneratingOtp) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    color = Color(0xFF6B46C1),
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    "Generating QR Code...",
                    fontSize = 12.sp,
                    color = Color(0xFF6B46C1),
                    textAlign = TextAlign.Center
                )
            }
        }
        else if (qrCodeBitmap != null) {
            androidx.compose.foundation.Image(
                bitmap = qrCodeBitmap.asImageBitmap(),
                contentDescription = "Generated QR Code",
                modifier = Modifier.size(100.dp)
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FoundationImage(
                    painter = painterResource(id = R.drawable.ip_qr),
                    contentDescription = "QR Code Placeholder",
                    modifier = Modifier.size(70.dp)
                )
                Text(
                    "QR Code will appear here",
                    fontSize = 12.sp,
                    color = Color.Gray,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    Text(
        "Scan QR to pair device",
        fontSize = 16.sp,
        textAlign = TextAlign.Center
    )

    Spacer(modifier = Modifier.height(8.dp))

    // Device ID display
    Text(
        "Device ID: $deviceId",
        fontSize = 12.sp,
        color = Color.Gray,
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

    Spacer(modifier = Modifier.height(16.dp))

    // Error message display
   /* if (error != null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFFEE2E2), RoundedCornerShape(8.dp))
                .padding(12.dp)
        ) {
            Text(
                text = error,
                color = Color(0xFFDC2626),
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
        }
    }*/
}

// Change Password Illustration
@Composable
fun ChangePasswordIllustration() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Security illustration - two people with a key
        Box(
            modifier = Modifier
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            // Simplified representation of the security illustration
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Key icon
                FoundationImage(
                    painter = painterResource(id = R.drawable.password),
                    contentDescription = "password"
                )

            }
        }

        Text(
            "Let's make this thing secure",
            fontSize = 18.sp,
            fontWeight = FontWeight.Normal,
            color = Color(0xFF4A5568),
            textAlign = TextAlign.Center
        )
    }
}

// Autolaunch Illustration
@Composable
fun AutolaunchIllustration() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Autolaunch illustration - laptop with rocket
        Box(
            modifier = Modifier
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            )
            {
                // Rocket representation
                FoundationImage(
                    painter = painterResource(id = R.drawable.launching_panal),
                    contentDescription = "Autolaunch"
                )
            }
        }

        Text(
            "Turning Auto-launch on will launch the app automatically after start-up",
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            color = Color(0xFF4A5568),
            textAlign = TextAlign.Center
        )
    }
}

// Show Progress Bar Illustration
@Composable
fun ShowProgressBarIllustration() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Progress bar illustration - laptop with progress indication
        Box(
            modifier = Modifier
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            )
            {
                // Rocket representation
                FoundationImage(
                    painter = painterResource(id = R.drawable.launching_panal),
                    contentDescription = "Show Progress Bar"
                )
            }
        }

        Text(
            "Add progress bar to indicate any downloading",
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = Color(0xFF4A5568),
            textAlign = TextAlign.Center
        )
    }
}


@Composable
fun SettingsScreen(viewModel: AppViewModel) {
    val state = viewModel.uiState.collectAsState().value
    var showProgressBar by remember { mutableStateOf(true) }
    var autolaunch by remember { mutableStateOf(true) }
    var useSimpleQRFormat by remember { mutableStateOf(true) }
    var selectedButton by remember { mutableStateOf("pairDevice") }
    val context = LocalContext.current


    val deviceId = viewModel.getDeviceId(context)

    // Initialize settings from SharedPreferences
    LaunchedEffect(context) {
        autolaunch = viewModel.getAutoLaunchSetting(context)
        showProgressBar = viewModel.getShowProgressBarSetting(context)
    }

    // Generate OTP only once when the screen is displayed
    LaunchedEffect(deviceId) {
        if (deviceId.isNotEmpty() && !state.isAuthenticated) {
            viewModel.generateDeviceOtp(context,deviceId, useSimpleQRFormat)
        }
    }

    // Subscribe to device changes only once when the screen is displayed
    LaunchedEffect(deviceId) {
        if (deviceId.isNotEmpty() && !state.isAuthenticated) {
            viewModel.subscribeToAllDeviceTables(context, deviceId)
        }
    }
    // Automatically cleanup when Composable leaves composition
  DisposableEffect(Unit) {
        onDispose {
            viewModel.unsubscribeChannelId()
        }
    }
    // Handle QR format toggle
    val handleToggleQRFormat = {
        useSimpleQRFormat = !useSimpleQRFormat
        // Regenerate QR code with new format
        if (deviceId.isNotEmpty()) {
            viewModel.generateDeviceOtp(context,deviceId, useSimpleQRFormat)
        }
    }
    
    // Handle test realtime connection
    val handleTestRealtimeClick = {
        if (deviceId.isNotEmpty()) {
            viewModel.testRealtimeConnection(context, deviceId)
        }
    }
    
    // Handle test raw realtime connection
    val handleTestRawRealtimeClick = {
        viewModel.testRawRealtimeConnection()
    }
    
    // Handle force start unified channel
    val handleForceStartUnifiedChannelClick = {
        viewModel.forceStartUnifiedChannel(context, deviceId)
    }

    SettingsScreenContent(
        onBackClick = {
            viewModel.goBackFromSettings() // Exit settings
        },
                        onPairDeviceClick = {
                    selectedButton = "pairDevice"
                },
                onChangePasswordClick = {
                    selectedButton = "changePassword"
                },
        autolaunch = autolaunch,
        showProgressBar = showProgressBar,
        onAutolaunchToggle = {
            selectedButton = "autolaunch"
            autolaunch = !autolaunch
            viewModel.saveAutoLaunchSetting(context, autolaunch)
        },
        onShowProgressBarToggle = {
            selectedButton = "showProgressBar"
            showProgressBar = !showProgressBar
            viewModel.saveShowProgressBarSetting(context, showProgressBar)
        },
        onTestRealtimeClick = handleTestRealtimeClick,
        onTestRawRealtimeClick = handleTestRawRealtimeClick,
        onForceStartUnifiedChannelClick = handleForceStartUnifiedChannelClick,
        deviceId = deviceId,
        deviceOtp = state.deviceOtp,
        isGeneratingOtp = state.isGeneratingOtp,
        error = state.error, // Pass the error state
        qrCodeBitmap = state.qrCodeBitmap,
        selectedButton = selectedButton,
        isPairedOtp = viewModel.uiState.value.isAuthenticated
    )
}


@Preview(showBackground = true, widthDp = 660, heightDp = 340)
@Composable
fun SettingsScreenPreview() {
    var autolaunch by remember { mutableStateOf(true) }
    var showProgressBar by remember { mutableStateOf(true) }
    var selectedButton by remember { mutableStateOf("pairDevice") }
    var isPairedOtp by remember { mutableStateOf(true) }

    MaterialTheme {
        SettingsScreenContent(
            autolaunch = autolaunch,
            showProgressBar = showProgressBar,
            onAutolaunchToggle = {
                selectedButton = "autolaunch"
                autolaunch = !autolaunch
            },
            onShowProgressBarToggle = {
                selectedButton = "showProgressBar"
                showProgressBar = !showProgressBar
            },
            deviceOtp = "xxxxxx",
            isGeneratingOtp = false,
            error = null,
            qrCodeBitmap = null,
            selectedButton = selectedButton,
            isPairedOtp = isPairedOtp
        )
    }
}