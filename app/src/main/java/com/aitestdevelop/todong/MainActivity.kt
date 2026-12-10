package com.aitestdevelop.todong

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.aitestdevelop.todong.notify.EXTRA_OPEN_ADD
import com.aitestdevelop.todong.notify.EXTRA_OPEN_DATE
import com.aitestdevelop.todong.sync.SyncWorker
import com.aitestdevelop.todong.ui.home.HomeScreen
import com.aitestdevelop.todong.ui.home.HomeViewModel
import com.aitestdevelop.todong.ui.onboarding.OnboardingScreen
import com.aitestdevelop.todong.ui.settings.SettingsScreen
import com.aitestdevelop.todong.ui.settings.SettingsViewModel
import com.aitestdevelop.todong.ui.stats.StatsScreen
import com.aitestdevelop.todong.ui.stats.StatsViewModel
import com.aitestdevelop.todong.ui.theme.Ink
import com.aitestdevelop.todong.ui.theme.TODOingTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable data object HomeKey : NavKey
@Serializable data object StatsKey : NavKey
@Serializable data object SettingsKey : NavKey

class MainActivity : ComponentActivity() {

    private val homeVm: HomeViewModel by viewModels {
        viewModelFactory { initializer { HomeViewModel(appContainer) } }
    }

    /** Set when launched from the widget's 📊 button. */
    private val openStats = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        val container = appContainer
        val onboarded = container.settings.settings.map { it.onboarded }

        setContent {
            TODOingTheme {
                val isOnboarded by onboarded.collectAsStateWithLifecycle(initialValue = null)
                Box(Modifier.fillMaxSize().background(Ink)) {
                    when (isOnboarded) {
                        null -> Unit
                        false -> OnboardingScreen(
                            cloudAvailable = container.auth.isConfigured,
                            onSignIn = {
                                lifecycleScope.launch {
                                    container.auth.signIn(this@MainActivity)
                                        .onSuccess { SyncWorker.enqueue(applicationContext, full = true) }
                                }
                            },
                            onCalendarResult = { homeVm.onCalendarPermission(it) },
                            onDone = { lifecycleScope.launch { container.settings.setOnboarded() } },
                        )
                        true -> AppNav()
                    }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun AppNav() {
        val backStack = rememberNavBackStack(HomeKey)
        val goStats by openStats.collectAsStateWithLifecycle()
        LaunchedEffect(goStats) {
            if (goStats) {
                if (backStack.lastOrNull() != StatsKey) backStack.add(StatsKey)
                openStats.value = false
            }
        }
        NavDisplay(
            backStack = backStack,
            onBack = { backStack.removeLastOrNull() },
            entryProvider = entryProvider {
                entry<HomeKey> {
                    HomeScreen(
                        vm = homeVm,
                        onOpenStats = { backStack.add(StatsKey) },
                        onOpenSettings = { backStack.add(SettingsKey) },
                    )
                }
                entry<StatsKey> {
                    val vm: StatsViewModel = viewModel { StatsViewModel(appContainer) }
                    StatsScreen(vm, onBack = { backStack.removeLastOrNull() })
                }
                entry<SettingsKey> {
                    val vm: SettingsViewModel = viewModel { SettingsViewModel(appContainer) }
                    SettingsScreen(vm, onBack = { backStack.removeLastOrNull() })
                }
            },
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        // Permission might have been changed from system settings.
        homeVm.onCalendarPermission(appContainer.calendar.hasPermission())
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        if (intent.hasExtra(EXTRA_OPEN_DATE)) {
            homeVm.setDate(LocalDate.ofEpochDay(intent.getLongExtra(EXTRA_OPEN_DATE, LocalDate.now().toEpochDay())))
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_ADD, false)) homeVm.requestAdd()
        if (intent.getBooleanExtra(EXTRA_OPEN_STATS, false)) openStats.value = true
    }

    companion object {
        const val EXTRA_OPEN_STATS = "open_stats"
    }
}
