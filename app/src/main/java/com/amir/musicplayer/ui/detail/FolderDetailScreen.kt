package com.amir.musicplayer.ui.detail

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amir.musicplayer.R
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.ui.components.TrackRow
import com.amir.musicplayer.ui.library.TrackUiModel
import com.amir.musicplayer.ui.playlist.TrackOptionsSheet
import com.amir.musicplayer.ui.theme.SoulPlayTheme

private val FOLDER_HEADER_ICON_BOX_SIZE = 72.dp
private val FOLDER_HEADER_ICON_SIZE = 36.dp
private val FOLDER_HEADER_RADIUS = 16.dp
private val SCREEN_PADDING = 16.dp
private const val CONTENT_TYPE_HEADER = "header"
private const val CONTENT_TYPE_TRACK = "track"

/** Stateful route for the folder detail screen. */
@Composable
fun FolderDetailRoute(
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FolderDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    FolderDetailScreen(
        uiState = uiState,
        bottomContentPadding = bottomContentPadding,
        onBack = onBack,
        onPlayAll = viewModel::playAll,
        onTrackClick = viewModel::onTrackSelected,
        onToggleFavorite = viewModel::onToggleFavorite,
        onPlayNext = viewModel::onPlayNext,
        onAddToQueue = viewModel::onAddToQueue,
        modifier = modifier,
    )
}

/** Displays folder metadata and playable track list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderDetailScreen(
    uiState: FolderDetailUiState,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onPlayNext: (Long) -> Unit = {},
    onAddToQueue: (Long) -> Unit = {},
) {
    var optionsTrack by remember { mutableStateOf<TrackUiModel?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            FolderDetailTopBar(
                title = (uiState as? FolderDetailUiState.Content)?.folderName,
                onBack = onBack,
            )
        },
    ) { innerPadding ->
        FolderDetailBody(
            uiState = uiState,
            bottomContentPadding = bottomContentPadding,
            onPlayAll = onPlayAll,
            onTrackClick = onTrackClick,
            onToggleFavorite = onToggleFavorite,
            onTrackMoreClick = { track -> optionsTrack = track },
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
        )
    }

    optionsTrack?.let { track ->
        TrackOptionsSheet(
            trackTitle = track.title,
            onPlayNext = {
                onPlayNext(track.id)
                optionsTrack = null
            },
            onAddToQueue = {
                onAddToQueue(track.id)
                optionsTrack = null
            },
            onAddToPlaylist = null,
            onDismiss = { optionsTrack = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderDetailTopBar(
    title: String?,
    onBack: () -> Unit,
) {
    TopAppBar(
        title = {
            Text(
                text = title?.ifBlank { stringResource(R.string.folder_internal_storage) }.orEmpty(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.navigate_back_cd),
                )
            }
        },
    )
}

@Composable
private fun FolderDetailBody(
    uiState: FolderDetailUiState,
    bottomContentPadding: Dp,
    onPlayAll: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onTrackMoreClick: (TrackUiModel) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        FolderDetailUiState.Loading -> {
            Box(modifier = modifier, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is FolderDetailUiState.Content -> {
            LazyColumn(
                modifier = modifier,
                contentPadding = PaddingValues(bottom = bottomContentPadding + 16.dp),
            ) {
                item(key = "folder_header", contentType = CONTENT_TYPE_HEADER) {
                    FolderHeader(
                        folderName = uiState.folderName.ifBlank { stringResource(R.string.folder_internal_storage) },
                        folderPath = uiState.folderPath,
                        trackCount = uiState.tracks.size,
                        onPlayAll = onPlayAll,
                    )
                    HorizontalDivider()
                }
                itemsIndexed(
                    items = uiState.tracks,
                    key = { _, item -> item.id },
                    contentType = { _, _ -> CONTENT_TYPE_TRACK },
                ) { index, track ->
                    TrackRow(
                        track = track,
                        isPlaying = track.id == uiState.activeTrackId,
                        onClick = { onTrackClick(index) },
                        onToggleFavorite = { onToggleFavorite(track.id) },
                        onMoreClick = { onTrackMoreClick(track) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun FolderHeader(
    folderName: String,
    folderPath: String,
    trackCount: Int,
    onPlayAll: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(SCREEN_PADDING)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                modifier = Modifier.size(FOLDER_HEADER_ICON_BOX_SIZE),
                shape = RoundedCornerShape(FOLDER_HEADER_RADIUS),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(FOLDER_HEADER_ICON_SIZE),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folderName,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (folderPath.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = folderPath,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = pluralStringResource(R.plurals.library_album_tracks_count, trackCount, trackCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onPlayAll,
            enabled = trackCount > 0,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = null)
            Text(
                text = stringResource(R.string.library_play_all),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large Font", fontScale = 2.0f)
@Composable
private fun FolderDetailScreenPreview() {
    SoulPlayTheme {
        FolderDetailScreen(
            uiState =
                FolderDetailUiState.Content(
                    folderPath = "Music/Synthwave",
                    folderName = "Synthwave",
                    tracks =
                        listOf(
                            TrackUiModel(
                                id = 1L,
                                title = "Night Drive",
                                artistName = "Neon Pulse",
                                albumTitle = "Horizon",
                                formattedDuration = "4:02",
                                albumArt = AlbumArt(1L, "", "Horizon"),
                                isFavorite = false,
                            ),
                        ),
                    activeTrackId = 1L,
                ),
            bottomContentPadding = 0.dp,
            onBack = {},
            onPlayAll = {},
            onTrackClick = {},
            onToggleFavorite = {},
        )
    }
}
