package com.mob.xtravu2.ui.view

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight

@Composable
fun SplashScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("XTRAVU", fontSize = 40.sp, fontWeight = FontWeight.Bold)
            Text("2.0 VERSION", fontSize = 20.sp)
            Spacer(Modifier.height(20.dp))
            CircularProgressIndicator()
        }
    }
}