package com.jacopo.mygymtracker

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jacopo.mygymtracker.domain.model.ThemeMode
import com.jacopo.mygymtracker.ui.MyGymTrackerApp
import com.jacopo.mygymtracker.ui.theme.AppTheme
import com.jacopo.mygymtracker.widget.widgetRequest

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels { MainViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        holdFirstFrameUntil { viewModel.settings.value != null }
        // A recreated activity still holds the intent it was launched with: handle it once.
        if (savedInstanceState == null) intent.widgetRequest()?.let(viewModel::onWidgetRequest)
        (application as MyApplication).startBackgroundWork()

        setContent {
            val settings = viewModel.settings.collectAsStateWithLifecycle().value ?: return@setContent
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // The system bar icons follow the app's theme, which may differ from the system's.
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { darkTheme },
                )
                onDispose {}
            }
            AppTheme(
                darkTheme = darkTheme,
                dynamicColor = settings.dynamicColor,
                seedColor = ComposeColor(settings.seedColor),
            ) {
                MyGymTrackerApp(
                    widgetDestination = viewModel.widgetDestination.collectAsStateWithLifecycle().value,
                    onWidgetDestinationOpened = viewModel::onWidgetDestinationOpened,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.widgetRequest()?.let(viewModel::onWidgetRequest)
    }

    /** Keeps the splash screen up until [isReady], so the app never draws a frame in the wrong theme. */
    private fun holdFirstFrameUntil(isReady: () -> Boolean) {
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (!isReady()) return false
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
            },
        )
    }
}

// The scrims enableEdgeToEdge() uses by default behind 3-button navigation.
private val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
