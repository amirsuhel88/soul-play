package com.amir.musicplayer.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.amir.musicplayer.R
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.playback.PlaybackState
import com.amir.musicplayer.ui.components.AlbumThumbnail
import com.amir.musicplayer.ui.detail.AlbumDetailRoute
import com.amir.musicplayer.ui.detail.ArtistDetailRoute
import com.amir.musicplayer.ui.library.LibraryRoute
import com.amir.musicplayer.ui.library.LibraryViewModel
import com.amir.musicplayer.ui.settings.SettingsRoute
import com.amir.musicplayer.ui.theme.NowPlayingTheme
import com.amir.musicplayer.ui.theme.ThemeUiState

private val MINI_PLAYER_HEIGHT = 64.dp

/**
 * Single-activity Navigation Compose host with persistent Now Playing overlay.
 */
@Composable
fun AppRoot(
    libraryViewModel: LibraryViewModel,
    themeState: ThemeUiState,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val currentTrack by libraryViewModel.currentTrack.collectAsStateWithLifecycle()
    val playbackState by libraryViewModel.playbackState.collectAsStateWithLifecycle()

    LaunchedEffect(libraryViewModel, resources) {
        libraryViewModel.playbackErrorEvents.collect { messageRes ->
            snackbarHostState.showSnackbar(message = resources.getString(messageRes))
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

        if (hasTrack) {
            NowPlayingTheme(themeState = themeState) {
                CompactOverlayMiniBar(
                    track = currentTrack,
                    playbackState = playbackState,
                    onTogglePlayPause = libraryViewModel::onTogglePlayPause,
                    onNext = libraryViewModel::onNext,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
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
            PlaceholderFeatureScreen(
                title = stringResource(R.string.library_tab_playlists),
                message = stringResource(R.string.library_playlists_coming_soon_body),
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

@Composable
private fun CompactOverlayMiniBar(
    track: Track?,
    playbackState: PlaybackState,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        tonalElevation = 4.dp,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(MINI_PLAYER_HEIGHT)
                    .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumThumbnail(
                albumArt =
                    AlbumArt(
                        albumId = track?.albumId ?: 0L,
                        trackUri = track?.uri.orEmpty(),
                        albumTitle = track?.albumTitle.orEmpty(),
                    ),
                decorative = true,
            )
            MiniBarTrackLabels(track = track, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
            MiniBarButtons(
                playWhenReady = playbackState.playWhenReady,
                canSkipNext = playbackState.canSkipNext,
                onTogglePlayPause = onTogglePlayPause,
                onNext = onNext,
            )
        }
    }
}

@Composable
private fun MiniBarTrackLabels(
    track: Track?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = track?.title.orEmpty().ifBlank { stringResource(R.string.unknown_track) },
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = track?.artistName.orEmpty().ifBlank { stringResource(R.string.unknown_artist) },
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MiniBarButtons(
    playWhenReady: Boolean,
    canSkipNext: Boolean,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    IconButton(onClick = onTogglePlayPause) {
        Icon(
            imageVector = if (playWhenReady) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription =
                stringResource(if (playWhenReady) R.string.playback_pause_cd else R.string.playback_play_cd),
        )
    }
    IconButton(onClick = onNext, enabled = canSkipNext) {
        Icon(
            imageVector = Icons.Rounded.SkipNext,
            contentDescription = stringResource(R.string.playback_next_cd),
        )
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
