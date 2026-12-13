package com.amir.musicplayer

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amir.musicplayer.playback.PlaybackSessionCommands
import com.amir.musicplayer.ui.library.LibraryViewModel
import com.amir.musicplayer.ui.navigation.AppRoot
import com.amir.musicplayer.ui.permission.PermissionGate
import com.amir.musicplayer.ui.theme.SoulPlayTheme
import com.amir.musicplayer.ui.theme.ThemeViewModel
import dagger.hilt.android.AndroidEntryPoint

/**
 * Single-activity Compose host for Soul Play.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private var openNowPlayingSignal by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        consumeOpenNowPlayingIntent(intent)
        enableEdgeToEdge()
        setContent {
            val themeViewModel: ThemeViewModel = hiltViewModel()
            val themeState by themeViewModel.uiState.collectAsStateWithLifecycle()

            SoulPlayTheme(themeState = themeState) {
                val libraryViewModel: LibraryViewModel = hiltViewModel()
                var revocationSignal by remember { mutableIntStateOf(0) }

                LaunchedEffect(libraryViewModel) {
                    libraryViewModel.permissionRevokedEvents.collect {
                        revocationSignal += 1
                    }
                }

                PermissionGate(
                    revocationSignal = revocationSignal,
                    onPermissionGranted = libraryViewModel::onPermissionGranted,
                ) {
                    AppRoot(
                        libraryViewModel = libraryViewModel,
                        themeState = themeState,
                        openNowPlayingSignal = openNowPlayingSignal,
                        onOpenNowPlayingHandled = { openNowPlayingSignal = 0 },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeOpenNowPlayingIntent(intent)
    }

    private fun consumeOpenNowPlayingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(PlaybackSessionCommands.EXTRA_OPEN_NOW_PLAYING, false) == true) {
            openNowPlayingSignal += 1
            intent.removeExtra(PlaybackSessionCommands.EXTRA_OPEN_NOW_PLAYING)
        }
    }
}
