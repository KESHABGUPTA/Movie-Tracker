package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.style.TextAlign
import com.example.R
import com.example.data.model.MediaType
import com.example.data.model.WatchStatus
import com.example.ui.CinePulseUiState
import com.example.ui.ThemeMode
import com.example.ui.components.FilterChipPill
import com.example.ui.theme.MonoSmallStyle

private val SETTINGS_PLATFORMS = listOf(
    "Netflix", "Prime Video", "Apple TV+", "Crunchyroll", "JioHotstar", "Max"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarScreen(
    uiState: CinePulseUiState,
    onToggleWatchlistOnly: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleSkipFillerDefault: () -> Unit,
    onTogglePreferredPlatform: (String) -> Unit,
    onToggleIncludeAdultAnime: () -> Unit,
    onSelectRegion: (String) -> Unit,
    onToggleAlertsEnabled: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onSignOut: () -> Unit,
    onOpenDetail: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showShareDialog by remember { mutableStateOf(false) }
    var isMonthGrid by remember { mutableStateOf(false) }
    var selectedDayIndex by remember { mutableStateOf<Int?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        onToggleAlertsEnabled()
    }

    val releases = if (uiState.watchlistOnlyCalendar) {
        uiState.calendarReleases.filter { it.inWatchlist }
    } else {
        uiState.calendarReleases
    }

    val completedCount = uiState.allMedia.count { it.watchStatus == WatchStatus.COMPLETED }
    val totalMinutes = uiState.allMedia.sumOf { item ->
        val multiplier = 1 + item.rewatchCount
        val watchedUnits = if (item.mediaType == MediaType.MOVIE) {
            if (item.watchStatus == WatchStatus.COMPLETED) 1 else 0
        } else {
            item.currentEpisode
        }
        watchedUnits * item.episodeDurationMinutes.coerceAtLeast(1) * multiplier
    }
    val totalHours = (totalMinutes / 60).coerceAtLeast(0)

    val seriesCount = uiState.allMedia.count { it.mediaType == MediaType.SERIES }.coerceAtLeast(1).toFloat()
    val animeCount = uiState.allMedia.count { it.mediaType == MediaType.ANIME }.coerceAtLeast(1).toFloat()
    val movieCount = uiState.allMedia.count { it.mediaType == MediaType.MOVIE }.coerceAtLeast(1).toFloat()
    val totalSum = (seriesCount + animeCount + movieCount).coerceAtLeast(1f)

    val topCategory = when {
        animeCount >= seriesCount && animeCount >= movieCount -> "Anime"
        seriesCount >= movieCount -> "Series"
        else -> "Movies"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.calendar_stats_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Button(
                        onClick = { showShareDialog = true },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("calendar_share_card_button")
                    ) {
                        Text(
                            text = stringResource(R.string.share_card),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 140.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Release Calendar Strip
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Release Calendar",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChipPill(
                                    label = if (isMonthGrid) "Month" else "Week",
                                    selected = true,
                                    onClick = {
                                        isMonthGrid = !isMonthGrid
                                        selectedDayIndex = null
                                    },
                                    modifier = Modifier.testTag("calendar_grid_mode_toggle")
                                )
                                FilterChipPill(
                                    label = if (uiState.watchlistOnlyCalendar) "My Watchlist" else "All Releases",
                                    selected = uiState.watchlistOnlyCalendar,
                                    usePrimaryAccent = true,
                                    onClick = onToggleWatchlistOnly,
                                    modifier = Modifier.testTag("calendar_watchlist_toggle")
                                )
                            }
                        }

                        // Interactive Week / Month Calendar Grid
                        val totalDays = if (isMonthGrid) 28 else 7
                        val dayNames = listOf("M", "T", "W", "T", "F", "S", "S")
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                dayNames.forEach { d ->
                                    Text(
                                        text = d,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            (0 until totalDays).chunked(7).forEach { weekDays ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    weekDays.forEach { dayIdx ->
                                        val matchingRelease = releases.getOrNull(dayIdx % releases.size.coerceAtLeast(1))
                                            ?.takeIf { releases.isNotEmpty() && (dayIdx % 3 == 0 || dayIdx < releases.size) }
                                        val isSelected = selectedDayIndex == dayIdx
                                        Surface(
                                            onClick = {
                                                selectedDayIndex = if (isSelected) null else dayIdx
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerLow
                                            },
                                            border = if (matchingRelease != null && !isSelected) {
                                                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                            } else null,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(vertical = 6.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text(
                                                    text = "${dayIdx + 1}",
                                                    style = MonoSmallStyle,
                                                    color = if (isSelected) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            when {
                                                                matchingRelease == null -> MaterialTheme.colorScheme.surfaceContainerLow
                                                                matchingRelease.isHighlightAmber -> MaterialTheme.colorScheme.tertiary
                                                                else -> MaterialTheme.colorScheme.secondary
                                                            }
                                                        )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val displayedReleases = if (selectedDayIndex != null && releases.isNotEmpty()) {
                            listOf(releases[selectedDayIndex!! % releases.size])
                        } else {
                            releases
                        }

                        if (displayedReleases.isEmpty()) {
                            Text(
                                text = "No upcoming releases match your filter yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                displayedReleases.forEach { release ->
                                    Surface(
                                        onClick = { onOpenDetail(release.mediaId) },
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("calendar_release_${release.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = release.dayLabel,
                                                style = MonoSmallStyle,
                                                color = if (release.isHighlightAmber) {
                                                    MaterialTheme.colorScheme.tertiary
                                                } else {
                                                    MaterialTheme.colorScheme.secondary
                                                }
                                            )
                                            Text(
                                                text = release.titleLabel,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Watch Analytics
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Watch Analytics",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${uiState.allMedia.size} Tracked",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatTile(
                                label = "Hours",
                                value = "${totalHours}h",
                                modifier = Modifier.weight(1f)
                            )
                            StatTile(
                                label = "Completed",
                                value = "$completedCount",
                                modifier = Modifier.weight(1f)
                            )
                            StatTile(
                                label = "Top Format",
                                value = topCategory,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Tri-color distribution bar: Series / Anime / Movies
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight((seriesCount / totalSum).coerceAtLeast(0.05f))
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                            )
                            Box(
                                modifier = Modifier
                                    .weight((animeCount / totalSum).coerceAtLeast(0.05f))
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.secondary)
                            )
                            Box(
                                modifier = Modifier
                                    .weight((movieCount / totalSum).coerceAtLeast(0.05f))
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.tertiary)
                            )
                        }

                        // 12-Week Watch Activity Heatmap
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "12-Week Watch Heatmap",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Less  ■ ■ ■ ■  More",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            WatchActivityHeatmap(
                                activitySeed = totalMinutes + uiState.allMedia.size * 17,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("watch_activity_heatmap")
                            )
                        }
                    }
                }
            }

            // Account & Cloud Preferences
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = uiState.userDisplayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (uiState.userEmail.isNotBlank()) {
                                Text(
                                    text = "${uiState.userEmail} · Cloud Synced",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // 3-Way Theme Mode Selector (Dark / Light / System)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Appearance Theme",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    ThemeMode.entries.forEach { mode ->
                                        val selected = uiState.themeMode == mode
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(
                                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                                    else MaterialTheme.colorScheme.surfaceContainerLow
                                                )
                                                .clickable { onSelectThemeMode(mode) }
                                                .padding(vertical = 8.dp)
                                                .testTag("settings_theme_${mode.name.lowercase()}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = mode.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Skip Filler Episodes by Default",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Start anime & series episode guides in Canon-only view",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uiState.skipFillerDefault,
                                onCheckedChange = { onToggleSkipFillerDefault() },
                                modifier = Modifier.testTag("settings_skip_filler_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Include Adult Anime in Search",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "AniList / Jikan mature content filter",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uiState.includeAdultAnime,
                                onCheckedChange = { onToggleIncludeAdultAnime() },
                                modifier = Modifier.testTag("settings_adult_anime_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Sequel & OTT Drop Alerts",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Notify on new seasons, date shifts & streaming drops",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uiState.alertsEnabled,
                                onCheckedChange = { wantEnabled ->
                                    if (wantEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        onToggleAlertsEnabled()
                                    }
                                },
                                modifier = Modifier.testTag("settings_alerts_switch")
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Preferred OTT Services",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SETTINGS_PLATFORMS.forEach { platform ->
                                    val selected = uiState.preferredPlatforms.any { it.equals(platform, ignoreCase = true) }
                                    FilterChipPill(
                                        label = platform,
                                        selected = selected,
                                        onClick = { onTogglePreferredPlatform(platform) },
                                        modifier = Modifier.testTag("settings_platform_${platform.lowercase()}")
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "OTT Streaming Region (TMDB Watch Providers)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("US", "IN", "JP", "GB", "AU").forEach { code ->
                                    FilterChipPill(
                                        label = code,
                                        selected = uiState.preferredRegion.equals(code, ignoreCase = true),
                                        usePrimaryAccent = true,
                                        onClick = { onSelectRegion(code) },
                                        modifier = Modifier.testTag("settings_region_${code.lowercase()}")
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenOnboarding,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_personalize_button")
                        ) {
                            Text(
                                text = "Edit Favorite Genres & Streaming Platforms",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }

                        OutlinedButton(
                            onClick = onSignOut,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_sign_out_button")
                        ) {
                            Text(
                                text = "Sign Out",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    if (showShareDialog) {
        val shareText = "CinePulse Stats for ${uiState.userDisplayName}: ${totalHours}h watched · $completedCount completed · ${uiState.allMedia.size} tracked · Top Format: $topCategory"
        AlertDialog(
            onDismissRequest = { showShareDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text("CinePulse Watch Card", style = MaterialTheme.typography.headlineSmall)
            },
            text = {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${uiState.userDisplayName} · Cloud Synced",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "${totalHours}h Watched · $completedCount Completed",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Top Format: $topCategory · ${uiState.sequelAlerts.size} Sequels Tracked",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showShareDialog = false
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share Watch Card"))
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Text("Share")
                }
            },
            dismissButton = {
                TextButton(onClick = { showShareDialog = false }) {
                    Text("Close", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun WatchActivityHeatmap(
    activitySeed: Int,
    modifier: Modifier = Modifier
) {
    val weeks = 12
    val daysPerWeek = 7
    val baseColor = MaterialTheme.colorScheme.secondary
    val emptyColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (w in 0 until weeks) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (d in 0 until daysPerWeek) {
                    val hash = ((w * 31 + d * 17 + activitySeed) and 0x7FFFFFFF) % 10
                    val cellColor = when {
                        hash < 3 -> emptyColor
                        hash < 6 -> baseColor.copy(alpha = 0.30f)
                        hash < 8 -> baseColor.copy(alpha = 0.62f)
                        else -> baseColor
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(cellColor)
                    )
                }
            }
        }
    }
}
