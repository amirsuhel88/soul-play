package com.amir.musicplayer.ui.settings

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amir.musicplayer.BuildConfig
import com.amir.musicplayer.R
import com.amir.musicplayer.domain.model.ThemeMode
import com.amir.musicplayer.playback.TransitionFadeEngine
import com.amir.musicplayer.ui.permission.hasNotificationPermission
import com.amir.musicplayer.ui.permission.openNotificationSettings
import com.amir.musicplayer.ui.theme.SoulPlayTheme
import kotlin.math.roundToInt

private val MIN_DURATION_OPTIONS_SEC = listOf(0, 15, 30, 60)
private const val CROSSFADE_SLIDER_STEPS = 11

/** Stateful route for the Settings screen. */
@Composable
fun SettingsRoute(
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenEqualizer: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsScreen(
        uiState = uiState,
        bottomContentPadding = bottomContentPadding,
        onBack = onBack,
        onThemeModeSelected = viewModel::onThemeModeSelected,
        onThemeOnlyOnNowPlayingChanged = viewModel::onThemeOnlyOnNowPlayingChanged,
        onForceDarkNowPlayingChanged = viewModel::onForceDarkNowPlayingChanged,
        onAudioOffloadChanged = viewModel::onAudioOffloadChanged,
        onCrossfadeSecondsChanged = viewModel::onCrossfadeSecondsChanged,
        onOpenEqualizer = onOpenEqualizer,
        onMinDurationSelected = viewModel::onMinDurationSecondsSelected,
        onVisualizerEnabledChanged = viewModel::onVisualizerEnabledChanged,
        onOnlineLyricsEnabledChanged = viewModel::onOnlineLyricsEnabledChanged,
        onRescanLibrary = viewModel::onRescanLibrary,
        modifier = modifier,
    )
}

/**
 * Organized settings screen covering Theme, Playback, Library, Visualizer, and About.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onThemeOnlyOnNowPlayingChanged: (Boolean) -> Unit,
    onForceDarkNowPlayingChanged: (Boolean) -> Unit,
    onAudioOffloadChanged: (Boolean) -> Unit,
    onMinDurationSelected: (Int) -> Unit,
    onVisualizerEnabledChanged: (Boolean) -> Unit,
    onRescanLibrary: () -> Unit,
    modifier: Modifier = Modifier,
    onCrossfadeSecondsChanged: (Int) -> Unit = {},
    onOnlineLyricsEnabledChanged: (Boolean) -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
) {
    val context = LocalContext.current
    var showBatteryHelpDialog by remember { mutableStateOf(false) }
    val notificationsEnabled = rememberNotificationPermissionStatus(context)

    if (showBatteryHelpDialog) {
        BatteryOptimizationHelpDialog(
            onOpenBatterySettings = {
                showBatteryHelpDialog = false
                context.openBatteryOptimizationSettings()
            },
            onDismiss = { showBatteryHelpDialog = false },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = { SettingsTopBar(onBack = onBack) },
    ) { innerPadding ->
        SettingsSectionsList(
            uiState = uiState,
            notificationsEnabled = notificationsEnabled,
            bottomContentPadding = bottomContentPadding,
            onThemeModeSelected = onThemeModeSelected,
            onThemeOnlyOnNowPlayingChanged = onThemeOnlyOnNowPlayingChanged,
            onForceDarkNowPlayingChanged = onForceDarkNowPlayingChanged,
            onAudioOffloadChanged = onAudioOffloadChanged,
            onCrossfadeSecondsChanged = onCrossfadeSecondsChanged,
            onOpenEqualizer = onOpenEqualizer,
            onOpenNotifications = { context.openNotificationSettings() },
            onOpenBatteryHelp = { showBatteryHelpDialog = true },
            onMinDurationSelected = onMinDurationSelected,
            onRescanLibrary = onRescanLibrary,
            onVisualizerEnabledChanged = onVisualizerEnabledChanged,
            onOnlineLyricsEnabledChanged = onOnlineLyricsEnabledChanged,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
        )
    }
}

@Composable
private fun SettingsSectionsList(
    uiState: SettingsUiState,
    notificationsEnabled: Boolean,
    bottomContentPadding: Dp,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onThemeOnlyOnNowPlayingChanged: (Boolean) -> Unit,
    onForceDarkNowPlayingChanged: (Boolean) -> Unit,
    onAudioOffloadChanged: (Boolean) -> Unit,
    onCrossfadeSecondsChanged: (Int) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenBatteryHelp: () -> Unit,
    onMinDurationSelected: (Int) -> Unit,
    onRescanLibrary: () -> Unit,
    onVisualizerEnabledChanged: (Boolean) -> Unit,
    onOnlineLyricsEnabledChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = bottomContentPadding + 24.dp),
    ) {
        item(key = "section_theme") {
            ThemeSettingsSection(
                uiState = uiState,
                onThemeModeSelected = onThemeModeSelected,
                onThemeOnlyOnNowPlayingChanged = onThemeOnlyOnNowPlayingChanged,
                onForceDarkNowPlayingChanged = onForceDarkNowPlayingChanged,
            )
        }
        item(key = "section_playback") {
            PlaybackSettingsSection(
                audioOffloadEnabled = uiState.audioOffloadEnabled,
                crossfadeSeconds = uiState.crossfadeSeconds,
                notificationsEnabled = notificationsEnabled,
                onAudioOffloadChanged = onAudioOffloadChanged,
                onCrossfadeSecondsChanged = onCrossfadeSecondsChanged,
                onOpenEqualizer = onOpenEqualizer,
                onOpenNotifications = onOpenNotifications,
                onOpenBatteryHelp = onOpenBatteryHelp,
            )
        }
        item(key = "section_library") {
            LibrarySettingsSection(
                minDurationSeconds = uiState.minDurationSeconds,
                onMinDurationSelected = onMinDurationSelected,
                onRescanLibrary = onRescanLibrary,
            )
        }
        item(key = "section_visualizer") {
            VisualizerSettingsSection(
                visualizerEnabled = uiState.visualizerEnabled,
                onVisualizerEnabledChanged = onVisualizerEnabledChanged,
            )
        }
        item(key = "section_lyrics") {
            LyricsSettingsSection(
                onlineLyricsEnabled = uiState.onlineLyricsEnabled,
                onOnlineLyricsEnabledChanged = onOnlineLyricsEnabledChanged,
            )
        }
        item(key = "section_about") { AboutSettingsSection() }
    }
}

@Composable
private fun rememberNotificationPermissionStatus(context: Context): Boolean {
    var notificationsEnabled by remember { mutableStateOf(context.hasNotificationPermission()) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, context) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    notificationsEnabled = context.hasNotificationPermission()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return notificationsEnabled
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsTopBar(onBack: () -> Unit) {
    TopAppBar(
        title = { Text(text = stringResource(R.string.settings_title)) },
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
private fun ThemeSettingsSection(
    uiState: SettingsUiState,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onThemeOnlyOnNowPlayingChanged: (Boolean) -> Unit,
    onForceDarkNowPlayingChanged: (Boolean) -> Unit,
) {
    SectionHeader(title = stringResource(R.string.settings_section_theme))
    ThemeModeSelector(selected = uiState.themeMode, onSelected = onThemeModeSelected)
    SettingsSwitchRow(
        title = stringResource(R.string.settings_theme_only_now_playing),
        subtitle = stringResource(R.string.settings_theme_only_now_playing_desc),
        checked = uiState.themeOnlyOnNowPlaying,
        enabled = uiState.themeMode == ThemeMode.ALBUM_ART,
        onCheckedChange = onThemeOnlyOnNowPlayingChanged,
    )
    SettingsSwitchRow(
        title = stringResource(R.string.settings_force_dark_now_playing),
        subtitle = stringResource(R.string.settings_force_dark_now_playing_desc),
        checked = uiState.forceDarkNowPlaying,
        onCheckedChange = onForceDarkNowPlayingChanged,
    )
    HorizontalDivider()
}

@Composable
private fun PlaybackSettingsSection(
    audioOffloadEnabled: Boolean,
    crossfadeSeconds: Int,
    notificationsEnabled: Boolean,
    onAudioOffloadChanged: (Boolean) -> Unit,
    onCrossfadeSecondsChanged: (Int) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenBatteryHelp: () -> Unit,
) {
    SectionHeader(title = stringResource(R.string.settings_section_playback))
    ListItem(
        modifier = Modifier.clickable(role = Role.Button, onClick = onOpenEqualizer),
        headlineContent = { Text(text = stringResource(R.string.settings_equalizer_title)) },
        supportingContent = { Text(text = stringResource(R.string.settings_equalizer_desc)) },
    )
    SettingsSwitchRow(
        title = stringResource(R.string.settings_audio_offload),
        subtitle = stringResource(R.string.settings_audio_offload_desc),
        checked = audioOffloadEnabled,
        onCheckedChange = onAudioOffloadChanged,
    )
    CrossfadeSliderControl(
        crossfadeSeconds = crossfadeSeconds,
        onCrossfadeSecondsChanged = onCrossfadeSecondsChanged,
    )
    ListItem(
        modifier = Modifier.clickable(role = Role.Button, onClick = onOpenNotifications),
        headlineContent = { Text(text = stringResource(R.string.settings_notifications_title)) },
        supportingContent = {
            Text(
                text =
                    stringResource(
                        if (notificationsEnabled) {
                            R.string.settings_notifications_enabled_desc
                        } else {
                            R.string.settings_notifications_disabled_desc
                        },
                    ),
            )
        },
    )
    ListItem(
        modifier = Modifier.clickable(role = Role.Button, onClick = onOpenBatteryHelp),
        headlineContent = { Text(text = stringResource(R.string.settings_battery_help_title)) },
        supportingContent = { Text(text = stringResource(R.string.settings_battery_help_desc)) },
    )
    HorizontalDivider()
}

@Composable
private fun CrossfadeSliderControl(
    crossfadeSeconds: Int,
    onCrossfadeSecondsChanged: (Int) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        val label =
            if (crossfadeSeconds <= 0) {
                stringResource(R.string.settings_crossfade_off)
            } else {
                stringResource(R.string.settings_crossfade_seconds, crossfadeSeconds)
            }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.settings_crossfade_title),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = crossfadeSeconds.toFloat(),
            onValueChange = { raw -> onCrossfadeSecondsChanged(raw.roundToInt()) },
            valueRange = 0f..TransitionFadeEngine.MAX_CROSSFADE_SECONDS.toFloat(),
            steps = CROSSFADE_SLIDER_STEPS,
        )
    }
}

@Composable
private fun BatteryOptimizationHelpDialog(
    onOpenBatterySettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.settings_battery_help_title)) },
        text = { Text(text = stringResource(R.string.settings_battery_help_body)) },
        confirmButton = {
            TextButton(onClick = onOpenBatterySettings) {
                Text(text = stringResource(R.string.settings_battery_open_system))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.settings_dialog_close))
            }
        },
    )
}

private fun Context.openBatteryOptimizationSettings() {
    val batteryIntent =
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    val opened = runCatching { startActivity(batteryIntent) }.isSuccess
    if (!opened) {
        val appDetailsIntent =
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        runCatching { startActivity(appDetailsIntent) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibrarySettingsSection(
    minDurationSeconds: Int,
    onMinDurationSelected: (Int) -> Unit,
    onRescanLibrary: () -> Unit,
) {
    SectionHeader(title = stringResource(R.string.settings_section_library))
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            text = stringResource(R.string.settings_min_duration),
            style = MaterialTheme.typography.titleSmall,
        )
        FlowRow(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MIN_DURATION_OPTIONS_SEC.forEach { seconds ->
                val label =
                    if (seconds == 0) {
                        stringResource(R.string.settings_min_duration_off)
                    } else {
                        pluralStringResource(R.plurals.settings_min_duration_value, seconds, seconds)
                    }
                FilterChip(
                    selected = minDurationSeconds == seconds,
                    onClick = { onMinDurationSelected(seconds) },
                    label = { Text(text = label) },
                )
            }
        }
        OutlinedButton(
            onClick = onRescanLibrary,
            modifier = Modifier.padding(top = 12.dp),
        ) {
            Icon(imageVector = Icons.Rounded.Refresh, contentDescription = null)
            Text(
                text = stringResource(R.string.settings_rescan_now),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
    HorizontalDivider()
}

@Composable
private fun VisualizerSettingsSection(
    visualizerEnabled: Boolean,
    onVisualizerEnabledChanged: (Boolean) -> Unit,
) {
    SectionHeader(title = stringResource(R.string.settings_section_visualizer))
    SettingsSwitchRow(
        title = stringResource(R.string.settings_visualizer_enabled),
        subtitle = stringResource(R.string.settings_visualizer_enabled_desc),
        checked = visualizerEnabled,
        onCheckedChange = onVisualizerEnabledChanged,
    )
    HorizontalDivider()
}

@Composable
private fun LyricsSettingsSection(
    onlineLyricsEnabled: Boolean,
    onOnlineLyricsEnabledChanged: (Boolean) -> Unit,
) {
    SectionHeader(title = stringResource(R.string.settings_section_lyrics))
    SettingsSwitchRow(
        title = stringResource(R.string.settings_online_lyrics),
        subtitle = stringResource(R.string.settings_online_lyrics_desc),
        checked = onlineLyricsEnabled,
        onCheckedChange = onOnlineLyricsEnabledChanged,
    )
    HorizontalDivider()
}

@Composable
private fun AboutSettingsSection() {
    SectionHeader(title = stringResource(R.string.settings_section_about))
    ListItem(
        headlineContent = {
            Text(text = stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME))
        },
        supportingContent = {
            Text(text = stringResource(R.string.settings_about_privacy))
        },
    )
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun ThemeModeSelector(
    selected: ThemeMode,
    onSelected: (ThemeMode) -> Unit,
) {
    val options =
        listOf(
            Triple(
                ThemeMode.ALBUM_ART,
                R.string.settings_theme_mode_album_art,
                R.string.settings_theme_mode_album_art_desc,
            ),
            Triple(
                ThemeMode.SYSTEM_DYNAMIC,
                R.string.settings_theme_mode_system,
                R.string.settings_theme_mode_system_desc,
            ),
            Triple(
                ThemeMode.STATIC,
                R.string.settings_theme_mode_static,
                R.string.settings_theme_mode_static_desc,
            ),
        )
    options.forEach { (mode, titleRes, descRes) ->
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.RadioButton) { onSelected(mode) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected == mode, onClick = null)
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(text = stringResource(titleRes), style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = stringResource(descRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    ListItem(
        modifier =
            Modifier.clickable(
                enabled = enabled,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            ),
        headlineContent = { Text(text = title) },
        supportingContent = { Text(text = subtitle) },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
            )
        },
    )
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large Font", fontScale = 2.0f)
@Composable
private fun SettingsScreenPreview() {
    SoulPlayTheme {
        SettingsScreen(
            uiState = SettingsUiState(),
            bottomContentPadding = 0.dp,
            onBack = {},
            onThemeModeSelected = {},
            onThemeOnlyOnNowPlayingChanged = {},
            onForceDarkNowPlayingChanged = {},
            onAudioOffloadChanged = {},
            onMinDurationSelected = {},
            onVisualizerEnabledChanged = {},
            onRescanLibrary = {},
        )
    }
}
