package com.mob.xtravu2.ui.view

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mob.xtravu2.ui.viewmodel.AppViewModel

@Composable
fun PlaylistJsonLoader(
    viewModel: AppViewModel,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(false) }
    var jsonInput by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = Color.Black.copy(alpha = 0.8f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            // Header with expand/collapse
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Load Custom Playlist",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                
                IconButton(
                    onClick = { isExpanded = !isExpanded }
                ) {
                                    Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "Collapse" else "Expand",
                    tint = Color.White
                )
                }
            }
            
            if (isExpanded) {
                Spacer(modifier = Modifier.height(16.dp))
                
                // JSON input field
                Text(
                    text = "Paste your playlist JSON:",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                BasicTextField(
                    value = jsonInput,
                    onValueChange = { jsonInput = it },
                    textStyle = TextStyle(
                        color = Color.White,
                        fontSize = 12.sp
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .background(
                            color = Color.White.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(12.dp)
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            isLoading = true
                            errorMessage = null
                            
                            try {
                                viewModel.loadPlaylistFromJson(jsonInput)
                                isLoading = false
                            } catch (e: Exception) {
                                errorMessage = "Error loading playlist: ${e.message}"
                                isLoading = false
                            }
                        },
                        enabled = jsonInput.isNotEmpty() && !isLoading,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Green,
                            contentColor = Color.White
                        )
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("Load Playlist")
                    }
                    
                    Button(
                        onClick = { jsonInput = "" },
                        enabled = jsonInput.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Red,
                            contentColor = Color.White
                        )
                    ) {
                        Text("Clear")
                    }
                }
                
                // Error message
                errorMessage?.let { error ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = error,
                        color = Color.Red,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                
                // Sample JSON button
                Spacer(modifier = Modifier.height(16.dp))
                
                OutlinedButton(
                    onClick = {
                        jsonInput = getSamplePlaylistJson()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Load Sample"
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Load Sample JSON")
                }
            }
        }
    }
}

private fun getSamplePlaylistJson(): String {
    return """
    {
        "container_height": 1080,
        "container_width": 1920,
        "player_type": "mediaplayer",
        "version": 101,
        "mqtt_username": "admin",
        "mqtt_password": "public",
        "mqtt_host_url": "tcp://192.168.31.961:1883",
        "ftpp_url": "http:google.com",
        "playlist": [
            {
                "pos_x": 0,
                "pos_y": 0,
                "pos_z": 10,
                "player_width": 500,
                "player_height": 500,
                "playlist": [
                    {
                        "name": "menu_image",
                        "subTitle": "menu_image",
                        "url": "https://rurwpuzxhtfcrvnsayyt.supabase.co/storage/v1/object/public/test//menu_image.png",
                        "thumbnailImage": "",
                        "type": "image",
                        "duration": "5",
                        "resize_mode": "",
                        "orientation": "",
                        "deviceId": "",
                        "lastModified": "",
                        "id": 0
                    },
                    {
                        "name": "SampleVideo_1280x720_10mb",
                        "subTitle": "SampleVideo_1280x720_10mb",
                        "url": "https://rurwpuzxhtfcrvnsayyt.supabase.co/storage/v1/object/public/test//SampleVideo_1280x720_10mb%20(1).mp4",
                        "thumbnailImage": "",
                        "type": "video",
                        "duration": "10",
                        "resize_mode": "",
                        "orientation": "",
                        "deviceId": "",
                        "lastModified": "",
                        "id": 1
                    }
                ]
            },
            {
                "pos_x": 10,
                "pos_y": 10,
                "pos_z": 0,
                "player_width": 200,
                "player_height": 200,
                "playlist": [
                    {
                        "name": "webpage",
                        "subTitle": "webpage",
                        "url": "https://www.google.com/",
                        "thumbnailImage": "",
                        "type": "webpage",
                        "duration": "30",
                        "resize_mode": "",
                        "orientation": "",
                        "deviceId": "",
                        "lastModified": "",
                        "id": 0
                    }
                ]
            }
        ]
    }
    """.trimIndent()
}
