package com.example.solariotmobile.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.solariotmobile.MainActivityViewModel
import com.example.solariotmobile.ui.screens.ChangePasswordScreen
import com.example.solariotmobile.ui.screens.LoginScreen
import com.example.solariotmobile.ui.screens.MainScreen
import com.example.solariotmobile.ui.screens.SettingsScreen
import com.example.solariotmobile.ui.screens.SplashScreen

sealed class Screen(val route: String) {
    object Login : Screen("login")
    object Settings : Screen("settings")
    object Main : Screen("main")
    object Splash: Screen("splash")
    object ChangePassword : Screen("changePassword")
}

@Composable
fun AppNavigation(
    viewModel: MainActivityViewModel = hiltViewModel(),
    navController: NavHostController = rememberNavController()
) {
    /** Clears the whole back stack: the ViewModels of the main screens are cleared and their streams closed. */
    fun goToLogin() {
        if (navController.currentDestination?.route == Screen.Login.route) return
        navController.navigate(Screen.Login.route) {
            popUpTo(navController.graph.id) { inclusive = true }
        }
    }

    // Refresh token refused (expired, revoked, reused): the tokens are already cleared.
    LaunchedEffect(viewModel) {
        viewModel.sessionExpired.collect { goToLogin() }
    }

    NavHost(navController = navController, startDestination = Screen.Splash.route) {
        composable(Screen.Splash.route) {
            SplashScreen(
                onNoCredentials = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                },
                onLoginSuccess = {
                    navController.navigate(Screen.Main.route) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                }
            )
        }
        composable(Screen.Login.route) {
            LoginScreen(
                onLoginSuccess = { navController.navigate(Screen.Main.route) {
                    popUpTo(Screen.Login.route) { inclusive = true }
                }},
                onNavigateToSettings = { navController.navigate(Screen.Settings.route) }
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Main.route) {
            MainScreen(
                onLogout = { viewModel.logout(onDone = ::goToLogin) },
                onChangePassword = { navController.navigate(Screen.ChangePassword.route) }
            )
        }

        composable(Screen.ChangePassword.route) {
            ChangePasswordScreen(
                onBack = { navController.popBackStack() }
            )
        }
    }
}
