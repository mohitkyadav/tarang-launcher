package com.tarang.launcher.home

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.lifecycleScope
import com.tarang.launcher.R
import com.tarang.launcher.TarangApp
import com.tarang.launcher.data.HomeStyle
import com.tarang.launcher.data.MetroTileStyle
import com.tarang.launcher.ui.LauncherScreen
import com.tarang.launcher.ui.theme.TarangTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * The launcher home screen. Hosts the launcher UI (see [LauncherScreen]) under [TarangTheme].
 */
class HomeActivity : ComponentActivity() {
    /** Counts the window enter animations that are complete. The Metro home waits for one before its tiles swing in. */
    private val enterAnimationsDone = MutableStateFlow(0)

    override fun onEnterAnimationComplete() {
        super.onEnterAnimationComplete()
        enterAnimationsDone.value++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyProfileJourneyExtras(intent)
        val container = (application as TarangApp).container
        setContent {
            TarangTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                ) {
                    LauncherScreen(container = container, enterAnimationsDone = enterAnimationsDone)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        applyProfileJourneyExtras(intent)
    }

    /**
     * Lets the baseline profile journey switch to the Metro home, so that the profile also covers
     * Metro. Only the nonMinifiedRelease build (the profile run) does this; the release APK ignores
     * the extras (see the profile_journey_hooks resource).
     */
    private fun applyProfileJourneyExtras(intent: Intent?) {
        if (intent == null || !resources.getBoolean(R.bool.profile_journey_hooks)) return
        val homeStyle = intent.getStringExtra(EXTRA_PROFILE_HOME_STYLE)
        val tileStyle = intent.getStringExtra(EXTRA_PROFILE_TILE_STYLE)
        if (homeStyle == null && tileStyle == null) return
        val store = (application as TarangApp).container.settingsStore
        lifecycleScope.launch {
            homeStyle?.let { runCatching { store.setHomeStyle(HomeStyle.valueOf(it)) } }
            tileStyle?.let { runCatching { store.setMetroTileStyle(MetroTileStyle.valueOf(it)) } }
        }
    }

    private companion object {
        const val EXTRA_PROFILE_HOME_STYLE = "com.tarang.launcher.profile.HOME_STYLE"
        const val EXTRA_PROFILE_TILE_STYLE = "com.tarang.launcher.profile.TILE_STYLE"
    }
}
