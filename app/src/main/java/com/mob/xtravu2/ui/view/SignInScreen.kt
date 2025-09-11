package com.mob.xtravu2.ui.view

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
fun SignInScreenContent(onSignInClick: () -> Unit={}){
    var password by remember { mutableStateOf("") }
    Box(modifier = Modifier.fillMaxSize().background(color = Color.White))
        {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                horizontalAlignment = Alignment.Start
            )
            {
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
                        modifier = Modifier.size(180.dp, height = 80.dp)
                    )
                }

                // Main content area
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center
                )
                {
                    Text(
                        text = stringResource(R.string.enter_a_password),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF374151), // Dark gray
                        textAlign = TextAlign.Start
                    )

                    Spacer(modifier = Modifier.height(0.dp))

                    Text(
                        text = stringResource(R.string.bydefaultPassword),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color(0xFF374151), // Dark gray
                        textAlign = TextAlign.Start,
                        lineHeight = 20.sp)
                    Spacer(modifier = Modifier.height(0.dp))

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("") },
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp), // Rounded square shape
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Black,
                            unfocusedBorderColor = Color.Black,
                            cursorColor = Color.Black
                        ),
                        modifier = Modifier.padding(16.dp)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Settings button
                    Button(
                        onClick = onSignInClick,
                        modifier = Modifier
                            .width(200.dp)
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF94A3B8)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )
                    {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.sing_in_button),
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }


            }
        }
    }
@Composable
fun SignInScreen(viewModel: AppViewModel){

}

@Preview(showBackground = true, widthDp = 640, heightDp = 360)
@Composable
fun SignInScreenPreview(){
    SignInScreenContent()
}