package com.amir.musicplayer.ui.library

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amir.musicplayer.R
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.ui.navigation.AppLayout
import com.amir.musicplayer.ui.navigation.rememberAppLayout
import com.amir.musicplayer.ui.playlist.AddToPlaylistSheet
import com.amir.musicplayer.ui.playlist.CreatePlaylistDialog
import com.amir.musicplayer.ui.playlist.DeletePlaylistDialog
import com.amir.musicplayer.ui.playlist.RenamePlaylistDialog
import com.amir.musicplayer.ui.playlist.TrackOptionsSheet
import com.amir.musicplayer.ui.theme.SoulPlayTheme
import kotlinx.coroutines.launch

private val SCREEN_PADDING = 16.dp
private val ITEM_SPACING = 12.dp

/**
 * Grouped playlist callbacks for [LibraryScreen] to keep parameter counts concise.
 */
@Immutable
data class LibraryPlaylistActions(
    val onFavoritesClick: () -> Unit = {},
    val onPlaylistClick: (Long) -> Unit = {},
    val onCreatePlaylist: (title: String, initialTrackId: Long?) -> Unit = { _, _ -> },
    val onRenamePlaylist: (playlistId: Long, title: String) -> Unit = { _, _ -> },
    val onDeletePlaylist: (playlistId: Long) -> Unit = {},
    val onAddTrackToPlaylist: (playlistId: Long, playlistTitle: String, trackId: Long) -> Unit = { _, _, _ -> },
    val onPlayNext: (Long) -> Unit = {},
    val onAddToQueue: (Long) -> Unit = {},
)

/**
 * Stateful route connecting [LibraryViewModel] to the Material 3 library screen.
 */
@Composable
fun LibraryRoute(
    bottomContentPadding: Dp,
    snackbarHostState: SnackbarHostState,
    onAlbumClick: (Long) -> Unit,
    onArtistClick: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onFolderClick: (String) -> Unit = {},
    onFavoritesClick: () -> Unit = {},
    onPlaylistClick: (Long) -> Unit = {},
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val appLayout = rememberAppLayout()
    val resources = LocalResources.current

    LaunchedEffect(viewModel, resources) {
        viewModel.playlistMessageEvents.collect { toast ->
            snackbarHostState.showSnackbar(
                message = resources.getString(toast.messageRes, toast.playlistTitle),
            )
        }
    }

    LibraryScreen(
        uiState = uiState,
        appLayout = appLayout,
        bottomContentPadding = bottomContentPadding,
        snackbarHostState = snackbarHostState,
        onSelectTab = viewModel::selectTab,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onSearchExpandedChange = viewModel::onSearchExpandedChange,
        onRescan = viewModel::onRescan,
        onToggleFavorite = viewModel::onToggleFavorite,
        onTrackClick = viewModel::onTrackSelected,
        onAlbumClick = onAlbumClick,
        onArtistClick = onArtistClick,
        onFolderClick = onFolderClick,
        onOpenSettings = onOpenSettings,
        playlistActions =
            LibraryPlaylistActions(
                onFavoritesClick = onFavoritesClick,
                onPlaylistClick = onPlaylistClick,
                onCreatePlaylist = viewModel::onCreatePlaylist,
                onRenamePlaylist = viewModel::onRenamePlaylist,
                onDeletePlaylist = viewModel::onDeletePlaylist,
                onAddTrackToPlaylist = viewModel::onAddTrackToPlaylist,
                onPlayNext = viewModel::onPlayNext,
                onAddToQueue = viewModel::onAddToQueue,
            ),
        modifier = modifier,
    )
}

/**
 * Material 3 library screen with adaptive tabs/rail, search filter, lazy song list, and album grid.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    appLayout: AppLayout,
    bottomContentPadding: Dp,
    snackbarHostState: SnackbarHostState,
    onSelectTab: (LibraryTab) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchExpandedChange: (Boolean) -> Unit,
    onRescan: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onTrackClick: (Int) -> Unit,
    onAlbumClick: (Long) -> Unit,
    onArtistClick: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onFolderClick: (String) -> Unit = {},
    playlistActions: LibraryPlaylistActions = LibraryPlaylistActions(),
) {
    val readyState = uiState as? LibraryUiState.Ready
    val overlayState = remember { LibraryOverlayState() }

    LibraryScaffold(
        uiState = uiState,
        readyState = readyState,
        appLayout = appLayout,
        bottomContentPadding = bottomContentPadding,
        snackbarHostState = snackbarHostState,
        onSelectTab = onSelectTab,
        onSearchQueryChange = onSearchQueryChange,
        onSearchExpandedChange = onSearchExpandedChange,
        onRescan = onRescan,
        onToggleFavorite = onToggleFavorite,
        onTrackClick = onTrackClick,
        onTrackMoreClick = { track -> overlayState.optionsTrack = track },
        onAlbumClick = onAlbumClick,
        onArtistClick = onArtistClick,
        onFolderClick = onFolderClick,
        onOpenSettings = onOpenSettings,
        onFavoritesClick = playlistActions.onFavoritesClick,
        onPlaylistClick = playlistActions.onPlaylistClick,
        onNewPlaylistClick = {
            overlayState.pendingTrackForNewPlaylist = null
            overlayState.showCreateDialog = true
        },
        onRenamePlaylistClick = { playlist -> overlayState.renamingPlaylist = playlist },
        onDeletePlaylistClick = { playlist -> overlayState.deletingPlaylist = playlist },
        modifier = modifier,
    )

    LibraryPlaylistOverlays(
        playlists = readyState?.playlists.orEmpty(),
        overlayState = overlayState,
        playlistActions = playlistActions,
    )
}

private class LibraryOverlayState {
    var showCreateDialog by mutableStateOf(false)
    var pendingTrackForNewPlaylist by mutableStateOf<TrackUiModel?>(null)
    var renamingPlaylist by mutableStateOf<PlaylistUiModel?>(null)
    var deletingPlaylist by mutableStateOf<PlaylistUiModel?>(null)
    var optionsTrack by mutableStateOf<TrackUiModel?>(null)
    var addingTrackToPlaylist by mutableStateOf<TrackUiModel?>(null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryScaffold(
    uiState: LibraryUiState,
    readyState: LibraryUiState.Ready?,
    appLayout: AppLayout,
    bottomContentPadding: Dp,
    snackbarHostState: SnackbarHostState,
    onSelectTab: (LibraryTab) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchExpandedChange: (Boolean) -> Unit,
    onRescan: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onTrackClick: (Int) -> Unit,
    onTrackMoreClick: (TrackUiModel) -> Unit,
    onAlbumClick: (Long) -> Unit,
    onArtistClick: (Long) -> Unit,
    onFolderClick: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onFavoritesClick: () -> Unit,
    onPlaylistClick: (Long) -> Unit,
    onNewPlaylistClick: () -> Unit,
    onRenamePlaylistClick: (PlaylistUiModel) -> Unit,
    onDeletePlaylistClick: (PlaylistUiModel) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = bottomContentPadding),
            )
        },
        topBar = {
            LibraryTopBar(
                isSearchExpanded = readyState?.isSearchExpanded == true,
                searchQuery = readyState?.searchQuery.orEmpty(),
                onSearchQueryChange = onSearchQueryChange,
                onSearchExpandedChange = onSearchExpandedChange,
                onRescan = onRescan,
                onOpenSettings = onOpenSettings,
            )
        },
    ) { innerPadding ->
        LibraryScaffoldContent(
            uiState = uiState,
            appLayout = appLayout,
            bottomContentPadding = bottomContentPadding,
            onSelectTab = onSelectTab,
            onRescan = onRescan,
            onToggleFavorite = onToggleFavorite,
            onTrackClick = onTrackClick,
            onTrackMoreClick = onTrackMoreClick,
            onAlbumClick = onAlbumClick,
            onArtistClick = onArtistClick,
            onFolderClick = onFolderClick,
            onFavoritesClick = onFavoritesClick,
            onPlaylistClick = onPlaylistClick,
            onNewPlaylistClick = onNewPlaylistClick,
            onRenamePlaylistClick = onRenamePlaylistClick,
            onDeletePlaylistClick = onDeletePlaylistClick,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
        )
    }
}

@Composable
private fun PlaylistManagementDialogs(
    showCreateDialog: Boolean,
    pendingTrackForNewPlaylist: TrackUiModel?,
    renamingPlaylist: PlaylistUiModel?,
    deletingPlaylist: PlaylistUiModel?,
    playlistActions: LibraryPlaylistActions,
    onDismissCreate: () -> Unit,
    onDismissRename: () -> Unit,
    onDismissDelete: () -> Unit,
) {
    if (showCreateDialog) {
        CreatePlaylistDialog(
            onDismiss = onDismissCreate,
            onConfirm = { title ->
                playlistActions.onCreatePlaylist(title, pendingTrackForNewPlaylist?.id)
                onDismissCreate()
            },
        )
    }
    renamingPlaylist?.let { playlist ->
        RenamePlaylistDialog(
            currentTitle = playlist.title,
            onDismiss = onDismissRename,
            onConfirm = { title ->
                playlistActions.onRenamePlaylist(playlist.id, title)
                onDismissRename()
            },
        )
    }
    deletingPlaylist?.let { playlist ->
        DeletePlaylistDialog(
            playlistTitle = playlist.title,
            onDismiss = onDismissDelete,
            onConfirm = {
                playlistActions.onDeletePlaylist(playlist.id)
                onDismissDelete()
            },
        )
    }
}

@Composable
private fun LibraryPlaylistOverlays(
    playlists: List<PlaylistUiModel>,
    overlayState: LibraryOverlayState,
    playlistActions: LibraryPlaylistActions,
) {
    overlayState.optionsTrack?.let { track ->
        TrackOptionsSheet(
            trackTitle = track.title,
            onPlayNext = {
                playlistActions.onPlayNext(track.id)
                overlayState.optionsTrack = null
            },
            onAddToQueue = {
                playlistActions.onAddToQueue(track.id)
                overlayState.optionsTrack = null
            },
            onAddToPlaylist = {
                overlayState.optionsTrack = null
                overlayState.addingTrackToPlaylist = track
            },
            onDismiss = { overlayState.optionsTrack = null },
        )
    }
    overlayState.addingTrackToPlaylist?.let { track ->
        AddToPlaylistSheet(
            trackTitle = track.title,
            playlists = playlists,
            onSelectPlaylist = { playlistId ->
                val title = playlists.firstOrNull { it.id == playlistId }?.title.orEmpty()
                playlistActions.onAddTrackToPlaylist(playlistId, title, track.id)
                overlayState.addingTrackToPlaylist = null
            },
            onCreateNewPlaylist = {
                overlayState.addingTrackToPlaylist = null
                overlayState.pendingTrackForNewPlaylist = track
                overlayState.showCreateDialog = true
            },
            onDismiss = { overlayState.addingTrackToPlaylist = null },
        )
    }
    PlaylistManagementDialogs(
        showCreateDialog = overlayState.showCreateDialog,
        pendingTrackForNewPlaylist = overlayState.pendingTrackForNewPlaylist,
        renamingPlaylist = overlayState.renamingPlaylist,
        deletingPlaylist = overlayState.deletingPlaylist,
        playlistActions = playlistActions,
        onDismissCreate = {
            overlayState.showCreateDialog = false
            overlayState.pendingTrackForNewPlaylist = null
        },
        onDismissRename = { overlayState.renamingPlaylist = null },
        onDismissDelete = { overlayState.deletingPlaylist = null },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryTopBar(
    isSearchExpanded: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSearchExpandedChange: (Boolean) -> Unit,
    onRescan: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    if (isSearchExpanded) {
        TopAppBar(
            title = {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text(text = stringResource(R.string.library_search_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            actions = {
                IconButton(onClick = { onSearchExpandedChange(false) }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.library_search_clear_cd),
                    )
                }
            },
        )
    } else {
        TopAppBar(
            title = { Text(text = stringResource(R.string.library_title)) },
            actions = {
                IconButton(onClick = { onSearchExpandedChange(true) }) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.library_search_action),
                    )
                }
                IconButton(onClick = onRescan) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.library_rescan_action),
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.library_settings_action),
                    )
                }
            },
        )
    }
}

@Composable
private fun LibraryScaffoldContent(
    uiState: LibraryUiState,
    appLayout: AppLayout,
    bottomContentPadding: Dp,
    onSelectTab: (LibraryTab) -> Unit,
    onRescan: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onTrackClick: (Int) -> Unit,
    onTrackMoreClick: (TrackUiModel) -> Unit,
    onAlbumClick: (Long) -> Unit,
    onArtistClick: (Long) -> Unit,
    onFolderClick: (String) -> Unit,
    onFavoritesClick: () -> Unit,
    onPlaylistClick: (Long) -> Unit,
    onNewPlaylistClick: () -> Unit,
    onRenamePlaylistClick: (PlaylistUiModel) -> Unit,
    onDeletePlaylistClick: (PlaylistUiModel) -> Unit,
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
                appLayout = appLayout,
                bottomContentPadding = bottomContentPadding,
                onSelectTab = onSelectTab,
                onRescan = onRescan,
                onToggleFavorite = onToggleFavorite,
                onTrackClick = onTrackClick,
                onTrackMoreClick = onTrackMoreClick,
                onAlbumClick = onAlbumClick,
                onArtistClick = onArtistClick,
                onFolderClick = onFolderClick,
                onFavoritesClick = onFavoritesClick,
                onPlaylistClick = onPlaylistClick,
                onNewPlaylistClick = onNewPlaylistClick,
                onRenamePlaylistClick = onRenamePlaylistClick,
                onDeletePlaylistClick = onDeletePlaylistClick,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun LibraryReadyContent(
    state: LibraryUiState.Ready,
    appLayout: AppLayout,
    bottomContentPadding: Dp,
    onSelectTab: (LibraryTab) -> Unit,
    onRescan: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onTrackClick: (Int) -> Unit,
    onTrackMoreClick: (TrackUiModel) -> Unit,
    onAlbumClick: (Long) -> Unit,
    onArtistClick: (Long) -> Unit,
    onFolderClick: (String) -> Unit,
    onFavoritesClick: () -> Unit,
    onPlaylistClick: (Long) -> Unit,
    onNewPlaylistClick: () -> Unit,
    onRenamePlaylistClick: (PlaylistUiModel) -> Unit,
    onDeletePlaylistClick: (PlaylistUiModel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState =
        rememberPagerState(
            initialPage = state.selectedTab.ordinal,
            pageCount = { LibraryTab.entries.size },
        )
    val scope = rememberCoroutineScope()
    SyncPagerWithTab(pagerState = pagerState, selectedTab = state.selectedTab, onSelectTab = onSelectTab)

    val onNavigateTab: (LibraryTab) -> Unit = { tab ->
        onSelectTab(tab)
        scope.launch { pagerState.animateScrollToPage(tab.ordinal) }
    }

    val paneColumn: @Composable (Modifier) -> Unit = { paneModifier ->
        LibraryPaneColumn(
            pagerState = pagerState,
            state = state,
            bottomContentPadding = bottomContentPadding,
            onRescan = onRescan,
            onToggleFavorite = onToggleFavorite,
            onTrackClick = onTrackClick,
            onTrackMoreClick = onTrackMoreClick,
            onAlbumClick = onAlbumClick,
            onArtistClick = onArtistClick,
            onFolderClick = onFolderClick,
            onFavoritesClick = onFavoritesClick,
            onPlaylistClick = onPlaylistClick,
            onNewPlaylistClick = onNewPlaylistClick,
            onRenamePlaylistClick = onRenamePlaylistClick,
            onDeletePlaylistClick = onDeletePlaylistClick,
            modifier = paneModifier,
        )
    }

    if (appLayout.useNavigationRail) {
        Row(modifier = modifier) {
            LibraryNavigationRail(
                selectedTab = state.selectedTab,
                onSelectTab = onNavigateTab,
                bottomContentPadding = bottomContentPadding,
            )
            paneColumn(Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        Column(modifier = modifier) {
            LibraryTabsRow(selectedTab = state.selectedTab, onSelectTab = onNavigateTab)
            paneColumn(Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun SyncPagerWithTab(
    pagerState: androidx.compose.foundation.pager.PagerState,
    selectedTab: LibraryTab,
    onSelectTab: (LibraryTab) -> Unit,
) {
    LaunchedEffect(selectedTab) {
        if (pagerState.currentPage != selectedTab.ordinal) {
            pagerState.animateScrollToPage(selectedTab.ordinal)
        }
    }
    LaunchedEffect(pagerState.currentPage) {
        val pageTab = LibraryTab.entries[pagerState.currentPage]
        if (pageTab != selectedTab) {
            onSelectTab(pageTab)
        }
    }
}

@Composable
private fun LibraryPaneColumn(
    pagerState: androidx.compose.foundation.pager.PagerState,
    state: LibraryUiState.Ready,
    bottomContentPadding: Dp,
    onRescan: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onTrackClick: (Int) -> Unit,
    onTrackMoreClick: (TrackUiModel) -> Unit,
    onAlbumClick: (Long) -> Unit,
    onArtistClick: (Long) -> Unit,
    onFolderClick: (String) -> Unit,
    onFavoritesClick: () -> Unit,
    onPlaylistClick: (Long) -> Unit,
    onNewPlaylistClick: () -> Unit,
    onRenamePlaylistClick: (PlaylistUiModel) -> Unit,
    onDeletePlaylistClick: (PlaylistUiModel) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        ScanBanner(banner = state.scanBanner)
        LibraryPager(
            pagerState = pagerState,
            state = state,
            bottomContentPadding = bottomContentPadding,
            onRescan = onRescan,
            onToggleFavorite = onToggleFavorite,
            onTrackClick = onTrackClick,
            onTrackMoreClick = onTrackMoreClick,
            onAlbumClick = onAlbumClick,
            onArtistClick = onArtistClick,
            onFolderClick = onFolderClick,
            onFavoritesClick = onFavoritesClick,
            onPlaylistClick = onPlaylistClick,
            onNewPlaylistClick = onNewPlaylistClick,
            onRenamePlaylistClick = onRenamePlaylistClick,
            onDeletePlaylistClick = onDeletePlaylistClick,
        )
    }
}

@Composable
private fun LibraryTabsRow(
    selectedTab: LibraryTab,
    onSelectTab: (LibraryTab) -> Unit,
) {
    PrimaryScrollableTabRow(
        selectedTabIndex = selectedTab.ordinal,
        edgePadding = 16.dp,
    ) {
        LibraryTab.entries.forEach { tab ->
            Tab(
                selected = selectedTab == tab,
                onClick = { onSelectTab(tab) },
                text = {
                    Text(
                        text = stringResource(tab.labelRes()),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}

@Composable
private fun LibraryNavigationRail(
    selectedTab: LibraryTab,
    onSelectTab: (LibraryTab) -> Unit,
    bottomContentPadding: Dp,
) {
    NavigationRail(
        modifier = Modifier.padding(bottom = bottomContentPadding),
    ) {
        LibraryTab.entries.forEach { tab ->
            NavigationRailItem(
                selected = selectedTab == tab,
                onClick = { onSelectTab(tab) },
                icon = {
                    Icon(
                        imageVector = tab.icon(),
                        contentDescription = stringResource(tab.labelRes()),
                    )
                },
                label = {
                    Text(
                        text = stringResource(tab.labelRes()),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}

@Composable
private fun LibraryPager(
    pagerState: androidx.compose.foundation.pager.PagerState,
    state: LibraryUiState.Ready,
    bottomContentPadding: Dp,
    onRescan: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onTrackClick: (Int) -> Unit,
    onTrackMoreClick: (TrackUiModel) -> Unit,
    onAlbumClick: (Long) -> Unit,
    onArtistClick: (Long) -> Unit,
    onFolderClick: (String) -> Unit,
    onFavoritesClick: () -> Unit,
    onPlaylistClick: (Long) -> Unit,
    onNewPlaylistClick: () -> Unit,
    onRenamePlaylistClick: (PlaylistUiModel) -> Unit,
    onDeletePlaylistClick: (PlaylistUiModel) -> Unit,
) {
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        val isScanning = state.scanBanner is ScanBannerState.Scanning
        when (LibraryTab.entries[page]) {
            LibraryTab.SONGS ->
                SongsPage(
                    state = state,
                    isScanning = isScanning,
                    bottomContentPadding = bottomContentPadding,
                    onRescan = onRescan,
                    onToggleFavorite = onToggleFavorite,
                    onTrackClick = onTrackClick,
                    onTrackMoreClick = onTrackMoreClick,
                )

            LibraryTab.ALBUMS ->
                AlbumsPage(
                    state = state,
                    isScanning = isScanning,
                    bottomContentPadding = bottomContentPadding,
                    onRescan = onRescan,
                    onAlbumClick = onAlbumClick,
                )

            LibraryTab.ARTISTS ->
                ArtistsPage(
                    state = state,
                    isScanning = isScanning,
                    bottomContentPadding = bottomContentPadding,
                    onRescan = onRescan,
                    onArtistClick = onArtistClick,
                )

            LibraryTab.FOLDERS ->
                FoldersPage(
                    state = state,
                    isScanning = isScanning,
                    bottomContentPadding = bottomContentPadding,
                    onRescan = onRescan,
                    onFolderClick = onFolderClick,
                )

            LibraryTab.PLAYLISTS ->
                PlaylistsTabContent(
                    playlists = state.playlists,
                    favoritesCount = state.favoritesCount,
                    bottomContentPadding = bottomContentPadding,
                    onFavoritesClick = onFavoritesClick,
                    onPlaylistClick = onPlaylistClick,
                    onNewPlaylistClick = onNewPlaylistClick,
                    onRenamePlaylistClick = onRenamePlaylistClick,
                    onDeletePlaylistClick = onDeletePlaylistClick,
                )
        }
    }
}

@Composable
private fun SongsPage(
    state: LibraryUiState.Ready,
    isScanning: Boolean,
    bottomContentPadding: Dp,
    onRescan: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onTrackClick: (Int) -> Unit,
    onTrackMoreClick: (TrackUiModel) -> Unit,
) {
    if (state.tracks.isEmpty() && !isScanning) {
        if (state.searchQuery.isNotBlank()) {
            SearchEmptyState(
                bottomContentPadding = bottomContentPadding,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            EmptyLibraryState(
                minDurationSeconds = state.minDurationSeconds,
                bottomContentPadding = bottomContentPadding,
                onRescan = onRescan,
                modifier = Modifier.fillMaxSize(),
            )
        }
    } else {
        TrackList(
            tracks = state.tracks,
            activeTrackId = state.activeTrackId,
            bottomContentPadding = bottomContentPadding,
            onToggleFavorite = onToggleFavorite,
            onTrackClick = onTrackClick,
            onTrackMoreClick = onTrackMoreClick,
        )
    }
}

@Composable
private fun AlbumsPage(
    state: LibraryUiState.Ready,
    isScanning: Boolean,
    bottomContentPadding: Dp,
    onRescan: () -> Unit,
    onAlbumClick: (Long) -> Unit,
) {
    if (state.albums.isEmpty() && !isScanning) {
        EmptyLibraryState(
            minDurationSeconds = state.minDurationSeconds,
            bottomContentPadding = bottomContentPadding,
            onRescan = onRescan,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        AlbumGrid(
            albums = state.albums,
            bottomContentPadding = bottomContentPadding,
            onAlbumClick = onAlbumClick,
        )
    }
}

@Composable
private fun ArtistsPage(
    state: LibraryUiState.Ready,
    isScanning: Boolean,
    bottomContentPadding: Dp,
    onRescan: () -> Unit,
    onArtistClick: (Long) -> Unit,
) {
    if (state.artists.isEmpty() && !isScanning) {
        EmptyLibraryState(
            minDurationSeconds = state.minDurationSeconds,
            bottomContentPadding = bottomContentPadding,
            onRescan = onRescan,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        ArtistList(
            artists = state.artists,
            bottomContentPadding = bottomContentPadding,
            onArtistClick = onArtistClick,
        )
    }
}

@Composable
private fun FoldersPage(
    state: LibraryUiState.Ready,
    isScanning: Boolean,
    bottomContentPadding: Dp,
    onRescan: () -> Unit,
    onFolderClick: (String) -> Unit,
) {
    if (state.folders.isEmpty() && !isScanning) {
        EmptyLibraryState(
            minDurationSeconds = state.minDurationSeconds,
            bottomContentPadding = bottomContentPadding,
            onRescan = onRescan,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        FolderList(
            folders = state.folders,
            bottomContentPadding = bottomContentPadding,
            onFolderClick = onFolderClick,
        )
    }
}

@Composable
private fun SearchEmptyState(
    bottomContentPadding: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.padding(SCREEN_PADDING).padding(bottom = bottomContentPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.library_search_empty),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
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
    bottomContentPadding: Dp,
    onRescan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(SCREEN_PADDING).padding(bottom = bottomContentPadding),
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

@StringRes
private fun LibraryTab.labelRes(): Int =
    when (this) {
        LibraryTab.SONGS -> R.string.library_tab_songs
        LibraryTab.ALBUMS -> R.string.library_tab_albums
        LibraryTab.ARTISTS -> R.string.library_tab_artists
        LibraryTab.FOLDERS -> R.string.library_tab_folders
        LibraryTab.PLAYLISTS -> R.string.library_tab_playlists
    }

private fun LibraryTab.icon(): ImageVector =
    when (this) {
        LibraryTab.SONGS -> Icons.Rounded.MusicNote
        LibraryTab.ALBUMS -> Icons.Rounded.Album
        LibraryTab.ARTISTS -> Icons.Rounded.Person
        LibraryTab.FOLDERS -> Icons.Rounded.Folder
        LibraryTab.PLAYLISTS -> Icons.AutoMirrored.Rounded.QueueMusic
    }

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large Font", fontScale = 2.0f)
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
                                title = "Midnight Echo",
                                artistName = "Neon Pulse",
                                albumTitle = "Horizon",
                                formattedDuration = "3:41",
                                albumArt = AlbumArt(albumId = 10L, trackUri = "", albumTitle = "Horizon"),
                                isFavorite = true,
                            ),
                        ),
                    albums =
                        listOf(
                            AlbumUiModel(
                                id = 10L,
                                title = "Horizon",
                                artistName = "Neon Pulse",
                                trackCount = 12,
                                albumArt = AlbumArt(albumId = 10L, trackUri = "", albumTitle = "Horizon"),
                            ),
                        ),
                    artists =
                        listOf(
                            ArtistUiModel(
                                id = 100L,
                                name = "Neon Pulse",
                                trackCount = 12,
                                albumCount = 2,
                            ),
                        ),
                    selectedTab = LibraryTab.SONGS,
                    minDurationSeconds = 30,
                    scanBanner = ScanBannerState.Hidden,
                    activeTrackId = 1L,
                ),
            appLayout = AppLayout(isCompactWidth = true),
            bottomContentPadding = 0.dp,
            snackbarHostState = remember { SnackbarHostState() },
            onSelectTab = {},
            onSearchQueryChange = {},
            onSearchExpandedChange = {},
            onRescan = {},
            onToggleFavorite = {},
            onTrackClick = {},
            onAlbumClick = {},
            onArtistClick = {},
            onOpenSettings = {},
        )
    }
}
