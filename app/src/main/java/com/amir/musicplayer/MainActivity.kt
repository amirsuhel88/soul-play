package com.amir.musicplayer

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
import com.amir.musicplayer.ui.library.LibraryRoute
import com.amir.musicplayer.ui.library.LibraryViewModel
import com.amir.musicplayer.ui.permission.PermissionGate
import com.amir.musicplayer.ui.theme.SoulPlayTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * Single-activity Compose host for Soul Play.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SoulPlayTheme {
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
                    LibraryRoute(viewModel = libraryViewModel)
                }
            }
        }
    }
}
