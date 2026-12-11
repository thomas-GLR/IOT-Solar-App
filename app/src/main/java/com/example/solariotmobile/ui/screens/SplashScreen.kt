package com.example.solariotmobile.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.solariotmobile.ui.theme.FirstGreenForGradient
import com.example.solariotmobile.viewmodel.SplashScreenViewModel
import com.example.solariotmobile.viewmodel.StartDestination

@Composable
fun SplashScreen(
    splashViewModel: SplashScreenViewModel = hiltViewModel(),
    onNoCredentials: () -> Unit,
    onLoginSuccess: () -> Unit
) {
    LaunchedEffect(Unit) {
        when (splashViewModel.resume()) {
            StartDestination.Main -> onLoginSuccess()
            StartDestination.Login -> onNoCredentials()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.width(64.dp),
            color = FirstGreenForGradient,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}
