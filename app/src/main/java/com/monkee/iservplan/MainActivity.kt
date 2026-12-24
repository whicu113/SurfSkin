package com.monkee.iservplan

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import com.monkee.iservplan.cases.android.CaseRepository
import com.monkee.iservplan.cases.android.CaseViewModel
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.data.communication.CommunicationDestinations
import com.monkee.iservplan.ui.screens.MainScreen
import com.monkee.iservplan.ui.screens.SetupScreen
import com.monkee.iservplan.ui.theme.IServPlanTheme
import com.monkee.iservplan.widget.WidgetDestinations
import com.monkee.iservplan.widget.WidgetUpdateManager

class MainActivity : ComponentActivity() {
    private val caseViewModel by lazy {
        CaseViewModel(
            repository = CaseRepository(applicationContext),
            scope = lifecycleScope
        )
    }

    private val openDestination = mutableStateOf<String?>(null)
    private val openPlanDay = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        openDestination.value = intent?.getStringExtra(CommunicationDestinations.EXTRA_OPEN_DESTINATION)
        openPlanDay.value = intent?.getStringExtra(WidgetDestinations.EXTRA_PLAN_DAY)

        val prefsManager = PrefsManager(applicationContext)
        runCatching { WidgetUpdateManager.refreshAll(applicationContext) }

        setContent {
            IServPlanTheme(darkTheme = isSystemInDarkTheme()) {
                AppNavigation(prefsManager, caseViewModel, openDestination, openPlanDay)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openDestination.value = intent.getStringExtra(CommunicationDestinations.EXTRA_OPEN_DESTINATION)
        openPlanDay.value = intent.getStringExtra(WidgetDestinations.EXTRA_PLAN_DAY)
    }
}

/**
 * Simple two-screen navigation:
 *   - SetupScreen (course entry) → shown on first launch or when editing courses
 *   - MainScreen (WebView with IServ) → main view after setup
 */
@Composable
private fun AppNavigation(
    prefsManager: PrefsManager,
    caseViewModel: CaseViewModel,
    openDestination: MutableState<String?>,
    openPlanDay: MutableState<String?>
) {
    var currentScreen by remember {
        mutableStateOf(
            if (prefsManager.isSetupComplete && prefsManager.courses.isNotEmpty())
                Screen.Main
            else
                Screen.Setup
        )
    }

    when (currentScreen) {
        Screen.Setup -> {
            SetupScreen(
                initialCourses = prefsManager.courses,
                isFirstSetup = !prefsManager.isSetupComplete,
                suggestedEntries = prefsManager.getCourseSuggestions(),
                initialColorMap = prefsManager.ensureSubjectColors(),
                onColorChange = { course, idx ->
                    prefsManager.setSubjectColor(course, idx)
                },
                onComplete = { courses ->
                    prefsManager.courses = courses
                    prefsManager.ensureSubjectColors()
                    prefsManager.isSetupComplete = true
                    currentScreen = Screen.Main
                }
            )
        }

        Screen.Main -> {
            MainScreen(
                prefsManager = prefsManager,
                caseViewModel = caseViewModel,
                onNavigateToSetup = {
                    currentScreen = Screen.Setup
                },
                initialDestination = openDestination.value,
                onDestinationConsumed = { openDestination.value = null },
                initialPlanDay = openPlanDay.value,
                onPlanDayConsumed = { openPlanDay.value = null }
            )
        }
    }
}

private enum class Screen {
    Setup,
    Main
}
