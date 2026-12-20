package com.focuslock.app.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

@Composable
fun FocusLockApp(vm: MainViewModel = viewModel()) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val start = remember { if (vm.ui.value.onboarded) "dashboard" else "onboarding" }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        NavHost(nav, startDestination = start) {
            composable("onboarding") {
                PermissionsScreen(state, finishLabel = "Get started", onBack = null, onFinish = {
                    vm.completeOnboarding()
                    nav.navigate("dashboard") { popUpTo("onboarding") { inclusive = true } }
                })
            }
            composable("dashboard") {
                DashboardScreen(
                    state,
                    onIg = vm::setInstagram, onYt = vm::setYoutube, onAdult = vm::setAdult, onToast = vm::setToast,
                    onLock = { nav.navigate("lock") },
                    onGuide = { nav.navigate("guide") },
                    onLogs = { nav.navigate("logs") },
                )
            }
            composable("lock") {
                LockSetupScreen(state, onStart = { vm.startLock(it); nav.popBackStack() }, onBack = { nav.popBackStack() })
            }
            composable("guide") {
                PermissionsScreen(state, finishLabel = "Done", onBack = { nav.popBackStack() }, onFinish = { nav.popBackStack() })
            }
            composable("logs") {
                LogsScreen(locked = state.lock.active, onBack = { nav.popBackStack() })
            }
        }
    }
}
