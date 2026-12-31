package app.animix.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import app.animix.App
import app.animix.ui.theme.at
import app.animix.ui.navigation.Navigator
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var pendingLink by mutableStateOf<String?>(null)
    private var darkSystemBars: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val graph = (application as AniMixApplication).graph
        app.animix.data.playback.PictureInPicture.attach(this)
        pendingLink = intent?.dataString?.let { link -> link.takeUnless { graph.account.handlesCallback(it) || graph.link.handlesLink(it) } }
        setContent {
            val settings by graph.settings.state.collectAsState()
            val level by graph.level.collectAsState()
            val dark = app.animix.ui.theme.themeColors(settings.themeMode.at(level.level), isSystemInDarkTheme()).isDark
            // Status and navigation bar icons follow the app theme, not only the system one.
            LaunchedEffect(dark) {
                darkSystemBars = dark
                applySystemBarAppearance()
            }
            val navigator = remember { Navigator() }
            val link = pendingLink
            LaunchedEffect(link) {
                if (link != null) {
                    navigator.openLink(link)
                    pendingLink = null
                }
            }
            App(graph, navigator = navigator, onExit = { finish() })
        }
    }

    private fun applySystemBarAppearance() {
        val dark = darkSystemBars ?: return
        if (isInPictureInPictureMode) return
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Fullscreen playback owns a dialog window. The activity restores its own appearance on return.
        if (hasFocus) applySystemBarAppearance()
    }

    override fun onResume() {
        super.onResume()
        applySystemBarAppearance()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        applySystemBarAppearance()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val graph = (application as AniMixApplication).graph
        // The AniMix sign-in returns here from the browser; the account screen shows the progress.
        pendingLink = intent.dataString?.let { link -> link.takeUnless { graph.account.handlesCallback(it) || graph.link.handlesLink(it) } }
    }

    // «Плеер+»: Home during a playing episode continues it in a small window.
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (app.animix.data.playback.PictureInPicture.eligible) app.animix.data.playback.PictureInPicture.enter()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        app.animix.data.playback.PictureInPicture.changed(isInPictureInPictureMode)
    }

    override fun onStop() {
        super.onStop()
        app.animix.data.notify.AppVisibility.setVisible(false)
        val graph = (application as AniMixApplication).graph
        graph.social.setActive(false)
        // Horizon Link listens only while AniMix is in front; Android would stop it in the background anyway.
        graph.link.setActive(false)
        graph.watchFlow.pause()
        graph.scope.launch { graph.flushUserData() }
        // Launchers may close a running app whose entry changes, so the icon switches once AniMix is away.
        LauncherIcon.apply(this, graph.settings.state.value.appIcon, graph.level.value.level)
    }
    override fun onStart() {
        super.onStart()
        app.animix.data.notify.AppVisibility.setVisible(true)
        (application as AniMixApplication).graph.social.setActive(true)
        (application as AniMixApplication).graph.link.setActive(true)
    }
}
