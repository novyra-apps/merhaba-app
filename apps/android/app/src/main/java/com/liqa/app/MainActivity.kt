package com.liqa.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liqa.app.ui.CallScreen
import com.liqa.app.ui.HomeScreen
import com.liqa.app.ui.LiqaTheme
import com.liqa.app.ui.OnboardingScreen
import com.liqa.app.ui.ProfileSetupScreen
import com.liqa.app.ui.CoinsScreen
import com.liqa.app.ui.NotificationsScreen
import com.liqa.app.ui.PhotoFilterScreen
import com.liqa.app.ui.ProfileScreen
import com.liqa.app.ui.ThreadScreen
import com.liqa.app.ui.SearchingScreen
import com.liqa.app.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LiqaTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (BuildConfig.MERHABA_API_URL.isNotEmpty()) MerhabaRoot { profile, model -> MerhabaApp(profile, model) } else AppRoot()
                }
            }
        }
    }
}

@Composable
fun AppRoot(vm: AppViewModel = viewModel()) {
    when (vm.screen) {
        Screen.Onboarding -> OnboardingScreen(vm)
        Screen.ProfileSetup -> ProfileSetupScreen(vm)
        Screen.Home -> HomeScreen(vm)
        Screen.Searching -> SearchingScreen(vm)
        Screen.Call -> CallScreen(vm)
        Screen.Settings -> SettingsScreen(vm)
        Screen.Profile -> ProfileScreen(vm)
        Screen.Coins -> CoinsScreen(vm)
        Screen.Notifications -> NotificationsScreen(vm)
        Screen.PhotoFilters -> PhotoFilterScreen(vm)
        Screen.Thread -> ThreadScreen(vm)
    }
}

/** Merhaba mode: discovery home plus the existing search and call screens. The old Liqa shell (posts, messages, coins) is not reachable. */
@Composable
fun MerhabaApp(profile: MProfile, model: MerhabaAuthModel, vm: AppViewModel = viewModel()) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var page by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("home") }
    LaunchedEffect(Unit) { if (vm.screen != Screen.Searching && vm.screen != Screen.Call) vm.navigate(Screen.Home) }
    when {
        vm.screen == Screen.Searching -> SearchingScreen(vm)
        vm.screen == Screen.Call -> CallScreen(vm)
        page == "profile" -> { androidx.activity.compose.BackHandler { page = "home" }
            com.liqa.app.ui.MerhabaProfileScreen(profile, model.error, false, { model.saveProfile(it) }, { model.signOut() }, { model.deleteAccount() }, { page = "home" }, { model.saveInterests(it) }) }
        page == "support" -> { androidx.activity.compose.BackHandler { page = "home" }
            com.liqa.app.ui.MerhabaSupportScreen({ to -> ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:$to"))) }, { page = "home" }) }
        else -> com.liqa.app.ui.MerhabaHomeScreen(vm, profile, { model.signOut() }, { model.deleteAccount() }, { page = "profile" }, { page = "support" })
    }
}
