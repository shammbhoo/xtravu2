package com.mob.xtravu2.ui.view

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mob.xtravu2.R
import com.mob.xtravu2.ui.viewmodel.AppViewModel

@Composable
fun OnBoardingScreenContent(
    onSettingsClick: () -> Unit = {}
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    )
    {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.Start
        ) {
            // Header with logo and app name
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_xtravu_logo),
                    contentDescription = "Xtravu Logo",
                    modifier = Modifier.size(200.dp, height = 80.dp)
                )
            }
            

            
            // Main content area
            Column(
                horizontalAlignment = Alignment.Start,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center
            )
            {
                Text(
                    text = stringResource(R.string.onboarding_title),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF374151), // Dark gray
                    textAlign = TextAlign.Start
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Text(
                    text = stringResource(R.string.onboarding_subtitle),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color(0xFF374151), // Dark gray
                    textAlign = TextAlign.Start,
                    lineHeight = 24.sp
                   )
                
                Spacer(modifier = Modifier.height(32.dp))
                
                // Settings button
                Button(
                    onClick = onSettingsClick,
                    modifier = Modifier
                        .width(200.dp)
                        .height(56.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF94A3B8)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_settings),
                            contentDescription = "Settings Icon",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.settings_button),
                            color = Color.White,
                            fontSize = 16.sp,
                            modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
            

        }
    }
}

@Composable
fun OnBoardingScreen(viewModel: AppViewModel) {
    OnBoardingScreenContent(
        onSettingsClick = { viewModel.goToSettings() }
    )
}

@Preview(showBackground = true, widthDp = 640, heightDp = 360)
@Composable
fun OnBoardingScreenPreview() {
    OnBoardingScreenContent(
        onSettingsClick = { /* Preview only - no action */ }
    )
}