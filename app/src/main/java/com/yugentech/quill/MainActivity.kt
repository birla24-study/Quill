package com.yugentech.quill

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import com.yugentech.quill.sources.shared.SourceMaintenanceMonitor
import com.yugentech.quill.ui.common.components.LocalSourcesDown
import org.koin.compose.koinInject
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.rememberNavController
import com.yugentech.quill.localization.AppLocale
import com.yugentech.quill.navigation.host.AppNavHost
import com.yugentech.quill.theme.viewmodel.ThemeViewModel
import com.yugentech.quill.user.datastore.UserDataStore
import com.yugentech.theme.QuillTheme
import com.yugentech.theme.ThemeRevealHost
import com.yugentech.theme.models.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.androidx.compose.koinViewModel
import kotlin.time.Duration.Companion.milliseconds

class MainActivity : FragmentActivity() {

    private val userDataStore: UserDataStore by inject()
    private val showOnboardingState = MutableStateFlow<Boolean?>(null)
    private var shouldNavigateToHome by mutableStateOf(false)
    private var pendingImportUri by mutableStateOf<Uri?>(null)

    // Below Android 13, the language picked in the app (see AppLocale); from 13 the system's
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()

        // The splash's minimum time is for launching the app only. When the activity is created
        // again (savedInstanceState is set: a configuration change Android applied by recreating
        // it, which a language change can do), there's no splash to show, and holding the first
        // frame back for a second just leaves the window blank. The view models survive the
        // recreation, so the screen is ready to draw straight away.
        val isLaunch = savedInstanceState == null
        val animationReady = MutableStateFlow(!isLaunch)
        if (isLaunch) {
            lifecycleScope.launch {
                delay(1000.milliseconds)
                animationReady.value = true
            }
        }

        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            extractImportUri(intent)?.let { pendingImportUri = it }
        }
        lifecycleScope.launch {
            userDataStore.isOnboardingCompleted.collect { completed ->
                showOnboardingState.value = !completed
            }
        }
        splashScreen.setKeepOnScreenCondition {
            !animationReady.value || showOnboardingState.value == null
        }

        setContent {
            val navController = rememberNavController()

            val showOnboarding by showOnboardingState.collectAsStateWithLifecycle()

            val themeViewModel: ThemeViewModel = koinViewModel()
            val themeConfiguration by themeViewModel.themeConfiguration.collectAsStateWithLifecycle()
            val hapticsEnabled by themeViewModel.hapticsEnabled.collectAsStateWithLifecycle()
            val darkTheme = when (themeConfiguration.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            enableEdgeToEdge(
                statusBarStyle = if (darkTheme) {
                    SystemBarStyle.dark(scrim = Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(scrim = Color.TRANSPARENT, darkScrim = Color.TRANSPARENT)
                },
                navigationBarStyle = if (darkTheme) {
                    SystemBarStyle.dark(scrim = Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(scrim = Color.TRANSPARENT, darkScrim = Color.TRANSPARENT)
                }
            )

            // Which sources are down for maintenance, for every cover in the app
            val maintenanceMonitor = koinInject<SourceMaintenanceMonitor>()
            val sourcesDown by maintenanceMonitor.down.collectAsStateWithLifecycle()
            val settingsConfig by userDataStore.settingsConfiguration.collectAsStateWithLifecycle(
                initialValue = com.yugentech.quill.domain.model.SettingsConfiguration()
            )
            LaunchedEffect(settingsConfig.offlineMode) {
                if (!settingsConfig.offlineMode) {
                    maintenanceMonitor.checkAllIfDue()
                }
            }

            QuillTheme(
                themeConfiguration = themeConfiguration,
                hapticsEnabled = hapticsEnabled
            ) {
              CompositionLocalProvider(LocalSourcesDown provides sourcesDown.keys) {
                // Outermost, so a light/dark wipe covers the whole screen.
                ThemeRevealHost {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        if (showOnboarding != null) {
                            AppNavHost(
                                navController = navController,
                                themeViewModel = themeViewModel,
                                showOnboarding = showOnboarding!!,
                                onOnboardingComplete = {
                                    lifecycleScope.launch {
                                        userDataStore.saveOnboardingCompleted(true)
                                    }
                                },
                                shouldNavigateToHome = shouldNavigateToHome,
                                onNavigatedToHome = {
                                    shouldNavigateToHome = false
                                },
                                pendingImportUri = pendingImportUri,
                                onConsumePendingImportUri = {
                                    pendingImportUri = null
                                }
                            )
                        }
                    }
                }
              }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractImportUri(intent)?.let { pendingImportUri = it }
    }

    private fun extractImportUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            else -> null
        }
    }
}