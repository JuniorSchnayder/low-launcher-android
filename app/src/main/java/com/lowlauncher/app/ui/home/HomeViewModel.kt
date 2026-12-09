package com.lowlauncher.app.ui.home

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lowlauncher.app.data.model.AppItem
import com.lowlauncher.app.data.preferences.LauncherPreferences
import com.lowlauncher.app.data.repository.AppRepository
import com.lowlauncher.app.data.usage.DailyUsageInfo
import com.lowlauncher.app.data.usage.UsageTracker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val allApps: List<AppItem> = emptyList(),
    val favoriteApps: List<AppItem> = emptyList(),
    val whatsAppApps: List<AppItem> = emptyList(),
    val usageInfo: DailyUsageInfo = DailyUsageInfo(),
    val frictionDelaySeconds: Int = 4,
    val showScreenTime: Boolean = true,
    val enableWallpaper: Boolean = false,
    val wallpaperDimPercent: Int = 60,
    val pendingFrictionApp: AppItem? = null,
    val actionMenuApp: AppItem? = null,
    val isDrawerOpen: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val isUsageHistoryOpen: Boolean = false,
    val isLoading: Boolean = true,
    val homeResetCounter: Int = 0
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AppRepository(application)
    private val preferences = LauncherPreferences(application)
    private val usageTracker = UsageTracker(application)

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _packageRefreshTrigger = MutableStateFlow(0)

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshApps()
        }
    }

    init {
        registerPackageChangeReceiver()
        observePreferencesAndLoadApps()
        refreshUsageStats()
    }

    private fun registerPackageChangeReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(
            getApplication(),
            packageReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    override fun onCleared() {
        super.onCleared()
        try {
            getApplication<Application>().unregisterReceiver(packageReceiver)
        } catch (_: Exception) {
            // Receiver already unregistered
        }
    }

    fun refreshApps() {
        _packageRefreshTrigger.update { it + 1 }
    }

    @Suppress("UNCHECKED_CAST")
    private fun observePreferencesAndLoadApps() {
        combine(
            preferences.favoritePackagesFlow,
            preferences.frictionPackagesFlow,
            preferences.frictionDelaySecondsFlow,
            preferences.showScreenTimeFlow,
            preferences.enableWallpaperFlow,
            preferences.wallpaperDimPercentFlow,
            _packageRefreshTrigger
        ) { args ->
            val favorites = args[0] as Set<String>
            val frictionApps = args[1] as Set<String>
            val delaySecs = args[2] as Int
            val showScreenTime = args[3] as Boolean
            val enableWallpaper = args[4] as Boolean
            val wallpaperDim = args[5] as Int

            val apps = repository.getInstalledApps(favorites, frictionApps)
            // Support multiple WhatsApps (normal WhatsApp, WhatsApp Business, dual messenger)
            val whatsAppList = apps.filter { it.isFavorite && it.isWhatsApp }
            val otherFavorites = apps.filter { it.isFavorite && !it.isWhatsApp }

            _uiState.update { current ->
                current.copy(
                    allApps = apps,
                    favoriteApps = otherFavorites,
                    whatsAppApps = whatsAppList,
                    frictionDelaySeconds = delaySecs,
                    showScreenTime = showScreenTime,
                    enableWallpaper = enableWallpaper,
                    wallpaperDimPercent = wallpaperDim,
                    isLoading = false
                )
            }
        }.launchIn(viewModelScope)
    }

    fun refreshUsageStats() {
        viewModelScope.launch {
            val usage = usageTracker.getUsageSummaryAndHistory()
            _uiState.update { it.copy(usageInfo = usage) }
        }
    }

    fun onAppClicked(app: AppItem) {
        // WhatsApp is ALWAYS friction-free
        if (app.isWhatsApp || !app.hasFrictionDelay) {
            launchAppDirectly(app)
        } else {
            // Trigger mindful friction delay
            _uiState.update { it.copy(pendingFrictionApp = app) }
        }
    }

    fun onAppLongClicked(app: AppItem) {
        _uiState.update { it.copy(actionMenuApp = app) }
    }

    fun dismissAppActions() {
        _uiState.update { it.copy(actionMenuApp = null) }
    }

    fun uninstallApp(app: AppItem) {
        _uiState.update { it.copy(actionMenuApp = null) }
        repository.uninstallApp(app.packageName)
    }

    fun openAppInfo(app: AppItem) {
        _uiState.update { it.copy(actionMenuApp = null) }
        repository.openAppInfo(app.packageName)
    }

    fun launchAppDirectly(app: AppItem) {
        _uiState.update {
            it.copy(
                pendingFrictionApp = null,
                isDrawerOpen = false
            )
        }
        val launched = repository.launchApp(app)
        if (!launched) {
            refreshApps()
        }
    }

    fun dismissFrictionDialog() {
        _uiState.update { it.copy(pendingFrictionApp = null) }
    }

    fun openDrawer() {
        _uiState.update { it.copy(isDrawerOpen = true) }
    }

    fun closeDrawer() {
        _uiState.update { it.copy(isDrawerOpen = false) }
    }

    fun openSettings() {
        _uiState.update { it.copy(isSettingsOpen = true) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(isSettingsOpen = false) }
        refreshUsageStats()
    }

    fun openUsageHistory() {
        _uiState.update { it.copy(isUsageHistoryOpen = true) }
        refreshUsageStats()
    }

    fun closeUsageHistory() {
        _uiState.update { it.copy(isUsageHistoryOpen = false) }
    }

    fun resetToHome() {
        _uiState.update {
            it.copy(
                pendingFrictionApp = null,
                actionMenuApp = null,
                isDrawerOpen = false,
                isSettingsOpen = false,
                isUsageHistoryOpen = false,
                homeResetCounter = it.homeResetCounter + 1
            )
        }
    }

    fun toggleFavorite(packageName: String) {
        viewModelScope.launch {
            preferences.toggleFavorite(packageName)
        }
    }

    fun toggleFriction(packageName: String) {
        viewModelScope.launch {
            preferences.toggleFriction(packageName)
        }
    }

    fun setFrictionDelay(seconds: Int) {
        viewModelScope.launch {
            preferences.setFrictionDelay(seconds)
        }
    }

    fun toggleShowScreenTime(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setShowScreenTime(enabled)
        }
    }

    fun toggleEnableWallpaper(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setEnableWallpaper(enabled)
        }
    }

    fun setWallpaperDimPercent(percent: Int) {
        viewModelScope.launch {
            preferences.setWallpaperDimPercent(percent)
        }
    }

    fun openWallpaperPicker(context: Context) {
        try {
            val intent = Intent(Intent.ACTION_SET_WALLPAPER)
            context.startActivity(Intent.createChooser(intent, "Escolher papel de parede"))
        } catch (_: Exception) {
            try {
                val intent = Intent(Settings.ACTION_DISPLAY_SETTINGS)
                context.startActivity(intent)
            } catch (_: Exception) {}
        }
    }
}
