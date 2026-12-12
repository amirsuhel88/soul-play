package com.amir.musicplayer.ui.library

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.amir.musicplayer.R
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.playback.PlaybackState
import com.amir.musicplayer.playback.PositionState
import com.amir.musicplayer.playback.RepeatMode
import com.amir.musicplayer.ui.theme.SoulPlayTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

private val ARTWORK_SIZE = 48.dp
private val ARTWORK_RADIUS = 8.dp
private val SCREEN_PADDING = 16.dp
private val ITEM_SPACING = 12.dp
private const val CONTENT_TYPE_TRACK = "track"
private const val CONTENT_TYPE_ALBUM = "album"
private const val CONTENT_TYPE_ARTIST = "artist"

/**
 * Stateful route connecting [LibraryViewModel] to the temporary Phase 1 library UI.
 */
@Composable
fun LibraryRoute(
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val currentTrack by viewModel.currentTrack.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel, resources) {
        viewModel.playbackErrorEvents.collect { messageRes ->
            snackbarHostState.showSnackbar(message = resources.getString(messageRes))
        }
    }

    LibraryScreen(
        uiState = uiState,
        playbackState = playbackState,
        currentTrack = currentTrack,
        positionStateFlow = viewModel.positionState,
        snackbarHostState = snackbarHostState,
        onSelectTab = viewModel::selectTab,
        onRescan = viewModel::onRescan,
        onToggleFavorite = viewModel::onToggleFavorite,
        onTrackClick = viewModel::onTrackSelected,
        onTogglePlayPause = viewModel::onTogglePlayPause,
        onPrevious = viewModel::onPrevious,
        onNext = viewModel::onNext,
        onSeekTo = viewModel::onSeekTo,
        onCycleRepeatMode = viewModel::onCycleRepeatMode,
        onToggleShuffle = viewModel::onToggleShuffle,
        modifier = modifier,
    )
}

/**
 * Plain unstyled Material 3 library screen displaying tracks, albums, and artists from Room.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    playbackState: PlaybackState,
    currentTrack: Track?,
    positionStateFlow: StateFlow<PositionState>,
    snackbarHostState: SnackbarHostState,
    onSelectTab: (LibraryTab) -> Unit,
    onRescan: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onTrackClick: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onCycleRepeatMode: () -> Unit,
    onToggleShuffle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = { LibraryTopBar(onRescan = onRescan) },
        bottomBar = {
            if (currentTrack != null || playbackState.queueSize > 0) {
                MiniTransportBar(
                    playbackState = playbackState,
                    currentTrack = currentTrack,
                    positionStateFlow = positionStateFlow,
                    onTogglePlayPause = onTogglePlayPause,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onSeekTo = onSeekTo,
                    onCycleRepeatMode = onCycleRepeatMode,
                    onToggleShuffle = onToggleShuffle,
                )
            }
        },
    ) { innerPadding ->
        LibraryScaffoldContent(
            uiState = uiState,
            onSelectTab = onSelectTab,
            onRescan = onRescan,
            onToggleFavorite = onToggleFavorite,
            onTrackClick = onTrackClick,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryTopBar(onRescan: () -> Unit) {
    TopAppBar(
        title = { Text(text = stringResource(R.string.library_title)) },
        actions = {
            IconButton(onClick = onRescan) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.library_rescan_action),
                )
            }
        },
    )
}

@Composable
private fun LibraryScaffoldContent(
    uiState: LibraryUiState,
    onSelectTab: (LibraryTab) -> Unit,
    onRescan: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onTrackClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        LibraryUiState.Loading -> {
            Box(
                modifier = modifier,
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }

        is LibraryUiState.Ready -> {
            LibraryReadyContent(
                state = uiState,
                onSelectTab = onSelectTab,
                onRescan = onRescan,
                onToggleFavorite = onToggleFavorite,
                onTrackClick = onTrackClick,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun LibraryReadyContent(
    state: LibraryUiState.Ready,
    onSelectTab: (LibraryTab) -> Unit,
    onRescan: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onTrackClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        PrimaryTabRow(selectedTabIndex = state.selectedTab.ordinal) {
            LibraryTab.entries.forEach { tab ->
                val labelRes =
                    when (tab) {
                        LibraryTab.SONGS -> R.string.library_tab_songs
                        LibraryTab.ALBUMS -> R.string.library_tab_albums
                        LibraryTab.ARTISTS -> R.string.library_tab_artists
                    }
                Tab(
                    selected = state.selectedTab == tab,
                    onClick = { onSelectTab(tab) },
                    text = {
                        Text(
                            text = stringResource(labelRes),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }

        ScanBanner(banner = state.scanBanner)

        val isCurrentTabEmpty =
            when (state.selectedTab) {
                LibraryTab.SONGS -> state.tracks.isEmpty()
                LibraryTab.ALBUMS -> state.albums.isEmpty()
                LibraryTab.ARTISTS -> state.artists.isEmpty()
            }

        if (isCurrentTabEmpty && state.scanBanner !is ScanBannerState.Scanning) {
            EmptyLibraryState(
                minDurationSeconds = state.minDurationSeconds,
                onRescan = onRescan,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            when (state.selectedTab) {
                LibraryTab.SONGS ->
                    TrackList(
                        tracks = state.tracks,
                        onToggleFavorite = onToggleFavorite,
                        onTrackClick = onTrackClick,
                    )
                LibraryTab.ALBUMS -> AlbumList(albums = state.albums)
                LibraryTab.ARTISTS -> ArtistList(artists = state.artists)
            }
        }
    }
}

@Composable
private fun ScanBanner(
    banner: ScanBannerState,
    modifier: Modifier = Modifier,
) {
    when (banner) {
        ScanBannerState.Hidden -> Unit
        is ScanBannerState.Scanning -> {
            Column(modifier = modifier.fillMaxWidth()) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text =
                        if (banner.discoveredCount > 0) {
                            pluralStringResource(
                                R.plurals.library_scanning_status,
                                banner.discoveredCount,
                                banner.discoveredCount,
                            )
                        } else {
                            stringResource(R.string.library_scanning_initial)
                        },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = SCREEN_PADDING, vertical = 8.dp),
                )
            }
        }
        is ScanBannerState.Error -> {
            Surface(
                modifier = modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Text(
                    text = stringResource(banner.messageRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = SCREEN_PADDING, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyLibraryState(
    minDurationSeconds: Int,
    onRescan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(SCREEN_PADDING),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.library_empty_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.library_empty_filter_hint, minDurationSeconds),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(ITEM_SPACING))
        Button(onClick = onRescan) {
            Text(text = stringResource(R.string.library_rescan_action))
        }
    }
}

@Composable
private fun TrackList(
    tracks: List<TrackUiModel>,
    onToggleFavorite: (Long) -> Unit,
    onTrackClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        itemsIndexed(
            items = tracks,
            key = { _, item -> item.id },
            contentType = { _, _ -> CONTENT_TYPE_TRACK },
        ) { index, track ->
            TrackListItem(
                track = track,
                onClick = { onTrackClick(index) },
                onToggleFavorite = { onToggleFavorite(track.id) },
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun TrackListItem(
    track: TrackUiModel,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ListItem(
        modifier = modifier.clickable(onClick = onClick),
        leadingContent = {
            AlbumThumbnail(albumArt = track.albumArt)
        },
        headlineContent = {
            Text(
                text = track.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Text(
                text = "${track.artistName} · ${track.formattedDuration}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector =
                        if (track.isFavorite) {
                            Icons.Rounded.Favorite
                        } else {
                            Icons.Rounded.FavoriteBorder
                        },
                    contentDescription =
                        stringResource(
                            if (track.isFavorite) {
                                R.string.library_favorite_remove_cd
                            } else {
                                R.string.library_favorite_add_cd
                            },
                            track.title,
                        ),
                    tint =
                        if (track.isFavorite) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
            }
        },
    )
}

@Composable
private fun AlbumList(
    albums: List<AlbumUiModel>,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        items(
            items = albums,
            key = { it.id },
            contentType = { CONTENT_TYPE_ALBUM },
        ) { album ->
            ListItem(
                leadingContent = {
                    AlbumThumbnail(albumArt = album.albumArt)
                },
                headlineContent = {
                    Text(
                        text = album.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                supportingContent = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = album.artistName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val tracksLabel =
                            pluralStringResource(
                                R.plurals.library_album_tracks_count,
                                album.trackCount,
                                album.trackCount,
                            )
                        Text(
                            text = "· $tracksLabel",
                            maxLines = 1,
                        )
                    }
                },
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun ArtistList(
    artists: List<ArtistUiModel>,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        items(
            items = artists,
            key = { it.id },
            contentType = { CONTENT_TYPE_ARTIST },
        ) { artist ->
            ListItem(
                headlineContent = {
                    Text(
                        text = artist.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                supportingContent = {
                    val albumsLabel =
                        pluralStringResource(
                            R.plurals.library_artist_albums_count,
                            artist.albumCount,
                            artist.albumCount,
                        )
                    val tracksLabel =
                        pluralStringResource(
                            R.plurals.library_artist_tracks_count,
                            artist.trackCount,
                            artist.trackCount,
                        )
                    Text(
                        text = "$albumsLabel · $tracksLabel",
                        maxLines = 1,
                    )
                },
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun AlbumThumbnail(
    albumArt: AlbumArt,
    modifier: Modifier = Modifier,
) {
    val palette =
        listOf(
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer,
            MaterialTheme.colorScheme.secondaryContainer to
                MaterialTheme.colorScheme.onSecondaryContainer,
            MaterialTheme.colorScheme.tertiaryContainer to
                MaterialTheme.colorScheme.onTertiaryContainer,
            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant,
        )
    val (bgColor, fgColor) = palette[abs(albumArt.albumId.hashCode()) % palette.size]
    val initialLetter =
        albumArt.albumTitle
            .trim()
            .firstOrNull()
            ?.uppercaseChar()
            ?.toString() ?: "?"

    Box(
        modifier =
            modifier
                .size(ARTWORK_SIZE)
                .clip(RoundedCornerShape(ARTWORK_RADIUS))
                .background(bgColor),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initialLetter,
            style = MaterialTheme.typography.titleMedium,
            color = fgColor,
        )
        AsyncImage(
            model = albumArt,
            contentDescription = stringResource(R.string.library_album_art_cd, albumArt.albumTitle),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun MiniTransportBar(
    playbackState: PlaybackState,
    currentTrack: Track?,
    positionStateFlow: StateFlow<PositionState>,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onCycleRepeatMode: () -> Unit,
    onToggleShuffle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        tonalElevation = 3.dp,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = SCREEN_PADDING, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                NowPlayingLabels(
                    currentTrack = currentTrack,
                    modifier = Modifier.weight(1f),
                )
                TransportActionButtons(
                    playbackState = playbackState,
                    onTogglePlayPause = onTogglePlayPause,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onCycleRepeatMode = onCycleRepeatMode,
                    onToggleShuffle = onToggleShuffle,
                )
            }

            PlaybackSeekBar(
                positionStateFlow = positionStateFlow,
                onSeekTo = onSeekTo,
            )
        }
    }
}

@Composable
private fun NowPlayingLabels(
    currentTrack: Track?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = currentTrack?.title.orEmpty().ifBlank { stringResource(R.string.unknown_track) },
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text =
                currentTrack?.artistName.orEmpty().ifBlank {
                    stringResource(R.string.unknown_artist)
                },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TransportActionButtons(
    playbackState: PlaybackState,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onToggleShuffle: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ShuffleToggleButton(
            enabled = playbackState.shuffleEnabled,
            onClick = onToggleShuffle,
        )
        IconButton(
            onClick = onPrevious,
            enabled = playbackState.canSkipPrevious,
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = stringResource(R.string.playback_previous_cd),
            )
        }
        IconButton(onClick = onTogglePlayPause) {
            Icon(
                imageVector = if (playbackState.playWhenReady) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription =
                    stringResource(
                        if (playbackState.playWhenReady) R.string.playback_pause_cd else R.string.playback_play_cd,
                    ),
            )
        }
        IconButton(
            onClick = onNext,
            enabled = playbackState.canSkipNext,
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = stringResource(R.string.playback_next_cd),
            )
        }
        RepeatToggleButton(
            repeatMode = playbackState.repeatMode,
            onClick = onCycleRepeatMode,
        )
    }
}

@Composable
private fun ShuffleToggleButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = Icons.Rounded.Shuffle,
            contentDescription = stringResource(R.string.playback_shuffle_cd),
            tint =
                if (enabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
    }
}

@Composable
private fun RepeatToggleButton(
    repeatMode: RepeatMode,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = if (repeatMode == RepeatMode.One) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            contentDescription = stringResource(R.string.playback_repeat_cd),
            tint =
                if (repeatMode == RepeatMode.Off) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
        )
    }
}

@Composable
private fun PlaybackSeekBar(
    positionStateFlow: StateFlow<PositionState>,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val position by positionStateFlow.collectAsStateWithLifecycle()
    val durationMs = position.durationMs
    val seekEnabled = durationMs > 0L
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val sliderValue =
        when {
            !seekEnabled -> 0f
            isDragging -> dragFraction
            else -> (position.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        }
    val displayedPositionMs =
        if (isDragging && seekEnabled) {
            (dragFraction * durationMs).toLong()
        } else {
            position.positionMs
        }
    val seekCd = stringResource(R.string.playback_seek_cd)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = formatDurationMs(displayedPositionMs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = sliderValue,
            onValueChange = { fraction ->
                isDragging = true
                dragFraction = fraction
            },
            onValueChangeFinished = {
                if (seekEnabled) {
                    onSeekTo((dragFraction * durationMs).toLong())
                }
                isDragging = false
            },
            enabled = seekEnabled,
            modifier =
                Modifier
                    .weight(1f)
                    .semantics { contentDescription = seekCd },
        )
        Text(
            text = formatDurationMs(durationMs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(name = "Library Songs Light", showBackground = true)
@Preview(
    name = "Library Songs Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Preview(name = "Library Large Font", fontScale = 2.0f, showBackground = true)
@Preview(name = "Library RTL", locale = "ar", showBackground = true)
@Composable
private fun LibraryScreenPreview() {
    SoulPlayTheme {
        LibraryScreen(
            uiState =
                LibraryUiState.Ready(
                    tracks =
                        listOf(
                            TrackUiModel(
                                id = 1L,
                                title = "Midnight City",
                                artistName = "M83",
                                albumTitle = "Hurry Up, We're Dreaming",
                                formattedDuration = "4:03",
                                albumArt =
                                    AlbumArt(
                                        albumId = 10L,
                                        trackUri = "",
                                        albumTitle = "Hurry Up, We're Dreaming",
                                    ),
                                isFavorite = true,
                            ),
                            TrackUiModel(
                                id = 2L,
                                title = "Solaris Drift",
                                artistName = "Unknown Artist",
                                albumTitle = "Night Tapes",
                                formattedDuration = "3:28",
                                albumArt =
                                    AlbumArt(
                                        albumId = 11L,
                                        trackUri = "",
                                        albumTitle = "Night Tapes",
                                    ),
                                isFavorite = false,
                            ),
                        ),
                    albums = emptyList(),
                    artists = emptyList(),
                    selectedTab = LibraryTab.SONGS,
                    minDurationSeconds = 30,
                    scanBanner = ScanBannerState.Hidden,
                ),
            onSelectTab = {},
            onRescan = {},
            onToggleFavorite = {},
            onTrackClick = {},
            onTogglePlayPause = {},
            onPrevious = {},
            onNext = {},
            onSeekTo = {},
            onCycleRepeatMode = {},
            onToggleShuffle = {},
            playbackState = PlaybackState(),
            currentTrack = null,
            positionStateFlow = MutableStateFlow(PositionState()),
            snackbarHostState = SnackbarHostState(),
        )
    }
}

@Preview(name = "Library Empty", showBackground = true)
@Composable
private fun LibraryEmptyPreview() {
    SoulPlayTheme {
        LibraryScreen(
            uiState =
                LibraryUiState.Ready(
                    tracks = emptyList(),
                    albums = emptyList(),
                    artists = emptyList(),
                    selectedTab = LibraryTab.SONGS,
                    minDurationSeconds = 30,
                    scanBanner = ScanBannerState.Hidden,
                ),
            onSelectTab = {},
            onRescan = {},
            onToggleFavorite = {},
            onTrackClick = {},
            onTogglePlayPause = {},
            onPrevious = {},
            onNext = {},
            onSeekTo = {},
            onCycleRepeatMode = {},
            onToggleShuffle = {},
            playbackState = PlaybackState(),
            currentTrack = null,
            positionStateFlow = MutableStateFlow(PositionState()),
            snackbarHostState = SnackbarHostState(),
        )
    }
}
