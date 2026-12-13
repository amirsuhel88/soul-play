package com.amir.musicplayer.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.amir.musicplayer.R
import com.amir.musicplayer.ui.detail.AlbumDetailRoute
import com.amir.musicplayer.ui.detail.ArtistDetailRoute
import com.amir.musicplayer.ui.library.LibraryRoute
import com.amir.musicplayer.ui.library.LibraryViewModel
import com.amir.musicplayer.ui.nowplaying.NowPlayingSheet
import com.amir.musicplayer.ui.permission.NotificationPermissionEffect
import com.amir.musicplayer.ui.playlist.FavoritesDetailRoute
import com.amir.musicplayer.ui.playlist.PlaylistDetailRoute
import com.amir.musicplayer.ui.settings.SettingsRoute
import com.amir.musicplayer.ui.theme.NowPlayingTheme
import com.amir.musicplayer.ui.theme.ThemeUiState
import kotlinx.coroutines.launch

private val MINI_PLAYER_HEIGHT = 64.dp

/**
 * Single-activity Navigation Compose host with persistent [NowPlayingSheet] overlay.
 */
@Composable
fun AppRoot(
    libraryViewModel: LibraryViewModel,
    themeState: ThemeUiState,
    modifier: Modifier = Modifier,
    openNowPlayingSignal: Int = 0,
    onOpenNowPlayingHandled: () -> Unit = {},
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val currentTrack by libraryViewModel.currentTrack.collectAsStateWithLifecycle()
    val playbackState by libraryViewModel.playbackState.collectAsStateWithLifecycle()
    val notificationPromptShown by libraryViewModel.notificationPromptShown.collectAsStateWithLifecycle()

    NotificationPermissionEffect(
        isPlaybackStarted = playbackState.isPlaying || playbackState.playWhenReady,
        promptAlreadyShown = notificationPromptShown,
        onPromptHandled = libraryViewModel::onNotificationPermissionPromptHandled,
    )

    LaunchedEffect(libraryViewModel, resources) {
        libraryViewModel.playbackErrorEvents.collect { messageRes ->
            snackbarHostState.showSnackbar(message = resources.getString(messageRes))
        }
    }

    LaunchedEffect(libraryViewModel, resources) {
        libraryViewModel.foregroundServiceRestrictedEvents.collect { messageRes ->
            val result =
                snackbarHostState.showSnackbar(
                    message = resources.getString(messageRes),
                    actionLabel = resources.getString(R.string.library_settings_action),
                    duration = SnackbarDuration.Long,
                )
            if (result == SnackbarResult.ActionPerformed) {
                navController.navigate(SettingsRoute)
            }
        }
    }

    val hasTrack = currentTrack != null || playbackState.queueSize > 0
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomContentPadding = if (hasTrack) MINI_PLAYER_HEIGHT + navBarBottom else 0.dp

    Box(modifier = modifier.fillMaxSize()) {
        AppNavGraph(
            navController = navController,
            libraryViewModel = libraryViewModel,
            bottomContentPadding = bottomContentPadding,
            snackbarHostState = snackbarHostState,
        )

        NowPlayingTheme(themeState = themeState) {
            NowPlayingSheet(
                onOpenSettings = { navController.navigate(SettingsRoute) },
                onShowPlaceholderMessage = { msgRes ->
                    scope.launch {
                        snackbarHostState.showSnackbar(message = resources.getString(msgRes))
                    }
                },
                openNowPlayingSignal = openNowPlayingSignal,
                onOpenNowPlayingHandled = onOpenNowPlayingHandled,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun AppNavGraph(
    navController: NavHostController,
    libraryViewModel: LibraryViewModel,
    bottomContentPadding: Dp,
    snackbarHostState: SnackbarHostState,
) {
    NavHost(
        navController = navController,
        startDestination = LibraryRoute,
    ) {
        composable<LibraryRoute> {
            LibraryRoute(
                bottomContentPadding = bottomContentPadding,
                snackbarHostState = snackbarHostState,
                onAlbumClick = { albumId -> navController.navigate(AlbumRoute(albumId)) },
                onArtistClick = { artistId -> navController.navigate(ArtistRoute(artistId)) },
                onOpenSettings = { navController.navigate(SettingsRoute) },
                onFavoritesClick = { navController.navigate(FavoritesRoute) },
                onPlaylistClick = { playlistId -> navController.navigate(PlaylistRoute(playlistId)) },
                viewModel = libraryViewModel,
            )
        }
        composable<AlbumRoute> {
            AlbumDetailRoute(
                bottomContentPadding = bottomContentPadding,
                onBack = navController::popBackStack,
            )
        }
        composable<ArtistRoute> {
            ArtistDetailRoute(
                bottomContentPadding = bottomContentPadding,
                onBack = navController::popBackStack,
            )
        }
        composable<SettingsRoute> {
            SettingsRoute(
                bottomContentPadding = bottomContentPadding,
                onBack = navController::popBackStack,
            )
        }
        composable<PlaylistRoute> {
            PlaylistDetailRoute(
                bottomContentPadding = bottomContentPadding,
                onBack = navController::popBackStack,
            )
        }
        composable<FavoritesRoute> {
            FavoritesDetailRoute(
                bottomContentPadding = bottomContentPadding,
                snackbarHostState = snackbarHostState,
                onBack = navController::popBackStack,
            )
        }
        composable<EqualizerRoute> {
            PlaceholderFeatureScreen(
                title = stringResource(R.string.now_playing_equalizer_cd),
                message = stringResource(R.string.now_playing_equalizer_coming_soon),
                onBack = navController::popBackStack,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaceholderFeatureScreen(
    title: String,
    message: String,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.navigate_back_cd),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
