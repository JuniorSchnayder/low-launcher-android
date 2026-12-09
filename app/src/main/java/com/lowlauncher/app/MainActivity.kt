package com.lowlauncher.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.lowlauncher.app.ui.calendar.CalendarViewModel
import com.lowlauncher.app.ui.home.HomeScreen
import com.lowlauncher.app.ui.home.HomeViewModel
import com.lowlauncher.app.ui.theme.LowLauncherTheme
import com.lowlauncher.app.ui.theme.PureBlack

class MainActivity : ComponentActivity() {

    private val homeViewModel: HomeViewModel by viewModels()
    private val calendarViewModel: CalendarViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val state by homeViewModel.uiState.collectAsState()

            val bgAlpha = if (state.enableWallpaper) (state.wallpaperDimPercent / 100f) else 1f
            val backgroundColor = PureBlack.copy(alpha = bgAlpha)

            LowLauncherTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = backgroundColor
                ) {
                    HomeScreen(
                        homeViewModel = homeViewModel,
                        calendarViewModel = calendarViewModel
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Pressing the system Home button closes overlays and returns to the main Home page
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            homeViewModel.resetToHome()
        }
    }

    override fun onResume() {
        super.onResume()
        // Refresh installed apps and usage stats each time the user returns to the launcher
        homeViewModel.refreshApps()
        homeViewModel.refreshUsageStats()
    }
}
