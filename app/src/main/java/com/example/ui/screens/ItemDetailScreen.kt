package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CustomCollectionItem
import com.example.data.model.EpisodeEntity
import com.example.data.model.MediaItemEntity
import com.example.data.model.MediaType
import com.example.data.model.SequelAlertEntity
import com.example.data.model.WatchStatus
import com.example.ui.CinePulseUiState
import com.example.ui.EpisodeRecapUiState
import com.example.ui.components.FilterChipPill
import com.example.ui.components.FranchiseWatchOrderTimeline
import com.example.ui.components.PosterImage
import com.example.ui.components.WhereToWatchCard
import com.example.ui.theme.MonoSmallStyle

private enum class CanonFilter(val label: String) {
    ALL("All"),
    CANON_ONLY("Skip Filler"),
    MIXED_FILLER("Mixed / Filler")
}

private val PRESET_CUSTOM_TAGS = listOf(
    "Masterpiece", "Rewatchable", "Mind-Bending", "Comfort", "Weekend Binge", "Peak Fiction"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ItemDetailScreen(
    mediaId: String,
    uiState: CinePulseUiState,
    onBack: () -> Unit,
    onToggleSpoilerSafe: () -> Unit,
    onToggleEpisodeSpoilerReveal: (String) -> Unit,
    onIncrementEpisode: (MediaItemEntity) -> Unit,
    onUpdateWatchStatus: (String, WatchStatus) -> Unit,
    onUpdateRatingNotesRewatch: (String, Int, String, Int, List<String>) -> Unit,
    onToggleRadar: (String) -> Unit,
    onToggleEpisodeWatched: (EpisodeEntity) -> Unit,
    onToggleCollectionMembership: (CustomCollectionItem, String) -> Unit,
    onToggleSequelPlan: (SequelAlertEntity) -> Unit,
    onSelectRegion: (String) -> Unit,
    onEnrichMedia: (MediaItemEntity) -> Unit,
    onGenerateRecap: (MediaItemEntity, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val item = uiState.allMedia.firstOrNull { it.id == mediaId }
        ?: uiState.allMedia.firstOrNull()
        ?: return

    LaunchedEffect(item.id, uiState.preferredRegion) {
        onEnrichMedia(item)
    }

    val recapKey = "${item.id}_s${item.currentSeason.coerceAtLeast(1)}_e${item.currentEpisode.coerceAtLeast(0)}"
    val recapState = uiState.recapStates[recapKey] ?: EpisodeRecapUiState.Idle

    val itemEpisodes = uiState.allEpisodes.filter { it.mediaId == item.id }
    val availableSeasons = itemEpisodes.map { it.seasonNumber }.distinct().sorted()
        .ifEmpty { listOf(item.currentSeason.coerceAtLeast(1)) }

    var selectedSeason by remember(item.id, availableSeasons) {
        mutableIntStateOf(availableSeasons.lastOrNull() ?: item.currentSeason.coerceAtLeast(1))
    }
    var selectedCanonFilter by remember(item.id, uiState.skipFillerDefault) {
        mutableStateOf(if (uiState.skipFillerDefault) CanonFilter.CANON_ONLY else CanonFilter.ALL)
    }
    val allSeasonEpisodes = itemEpisodes.filter { it.seasonNumber == selectedSeason }
    val canonPercent = if (allSeasonEpisodes.isNotEmpty()) {
        (allSeasonEpisodes.count { it.tag.equals("Canon", ignoreCase = true) } * 100) / allSeasonEpisodes.size
    } else 100
    val seasonEpisodes = when (selectedCanonFilter) {
        CanonFilter.ALL -> allSeasonEpisodes
        CanonFilter.CANON_ONLY -> allSeasonEpisodes.filter { it.tag.equals("Canon", ignoreCase = true) }
        CanonFilter.MIXED_FILLER -> allSeasonEpisodes.filter { !it.tag.equals("Canon", ignoreCase = true) }
    }
    val linkedSequels = remember(item.id, uiState.sequelAlerts) {
        val coreTitle = item.title.substringBefore(":").trim()
        uiState.sequelAlerts.filter {
            it.linkedMediaId == item.id ||
                it.sequelTo.contains(coreTitle, ignoreCase = true) ||
                it.title.contains(coreTitle, ignoreCase = true)
        }
    }

    var statusDropdownExpanded by remember { mutableStateOf(false) }
    var showRatingSheet by remember { mutableStateOf(false) }
    var showTrailerDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Contextual Mobile Header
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            onClick = onBack,
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("detail_back_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        onClick = onToggleSpoilerSafe,
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.testTag("detail_spoiler_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (uiState.spoilerSafeMode) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = stringResource(R.string.cd_spoiler_toggle),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (uiState.spoilerSafeMode) "Safe" else "Off",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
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
            contentPadding = PaddingValues(bottom = 140.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Cinematic Backdrop Hero
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(144.dp)
                    ) {
                        PosterImage(
                            url = item.backdropUrl,
                            contentDescription = "${item.title} backdrop",
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                                            MaterialTheme.colorScheme.background
                                        )
                                    )
                                )
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .offset(y = (-40).dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            PosterImage(
                                url = item.posterUrl,
                                contentDescription = "${item.title} poster",
                                modifier = Modifier
                                    .width(96.dp)
                                    .height(144.dp)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = item.subtitleInfo,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${item.yearsText} · ${item.communityRating} ★",
                                style = MonoSmallStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Compact Trailer + Studio/Cast Strip
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                onClick = {
                                    if (item.trailerYoutubeId.isNotBlank()) {
                                        val ytUri = Uri.parse("https://www.youtube.com/watch?v=${item.trailerYoutubeId}")
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, ytUri)) }
                                    } else {
                                        showTrailerDialog = true
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.testTag("detail_trailer_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (item.trailerYoutubeId.isNotBlank()) "Trailer" else "Synopsis",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            Text(
                                text = if (item.streamingProviders.isNotEmpty()) {
                                    "${item.streamingProviders.take(2).joinToString(" · ")} · ${item.studioAndCast}"
                                } else {
                                    item.studioAndCast
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (item.radarEnabled) "Radar On" else "Radar Off",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.radarEnabled) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onToggleRadar(item.id) }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("detail_radar_toggle")
                        )
                    }
                }
            }

            // Primary Key Actions + Watch Status Dropdown
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onIncrementEpisode(item) },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("detail_plus_episode")
                        ) {
                            Icon(
                                imageVector = if (item.mediaType == MediaType.MOVIE) Icons.Filled.Check else Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (item.mediaType == MediaType.MOVIE) "Mark Watched" else "+1 Episode",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        OutlinedButton(
                            onClick = { showRatingSheet = true },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("detail_rate_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (item.userRating > 0) "Rate ${item.userRating}/10" else "Rate & Log",
                                style = MonoSmallStyle
                            )
                        }
                    }

                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            onClick = { statusDropdownExpanded = true },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_status_dropdown")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Status: ${item.watchStatus.label}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Icon(
                                    imageVector = Icons.Filled.ExpandMore,
                                    contentDescription = "Change watch status",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = statusDropdownExpanded,
                            onDismissRequest = { statusDropdownExpanded = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            WatchStatus.entries.forEach { status ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Status: ${status.label}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        statusDropdownExpanded = false
                                        onUpdateWatchStatus(item.id, status)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Regional Where to Watch & OTT Drop Tracker
            item {
                WhereToWatchCard(
                    media = item,
                    selectedRegion = uiState.preferredRegion,
                    onSelectRegion = onSelectRegion,
                    onToggleOttNotify = { onToggleRadar(item.id) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            // Progress Card
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.formattedDetailProgress(),
                                style = MonoSmallStyle,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = item.nextAirCountdown.ifEmpty { item.platform },
                                style = MonoSmallStyle,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { item.progressFraction() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.secondary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    }
                }
            }

            // Custom Collections Assignment
            if (uiState.customCollections.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Custom Lists",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            uiState.customCollections.forEach { col ->
                                val member = col.mediaIds.contains(item.id)
                                FilterChipPill(
                                    label = col.name,
                                    selected = member,
                                    usePrimaryAccent = true,
                                    leadingIcon = if (member) Icons.Filled.Check else Icons.Filled.Add,
                                    onClick = { onToggleCollectionMembership(col, item.id) }
                                )
                            }
                        }
                    }
                }
            }

            // Spoiler-Safe 3-Bullet AI Catch-Up Card (Firebase AI Logic + Firestore Cache)
            item {
                val watchedEpisodes = itemEpisodes.filter { it.isWatched }
                val lastWatched = watchedEpisodes.maxByOrNull { it.seasonNumber * 1000 + it.episodeNumber }
                val progressBadge = if (item.currentEpisode > 0) {
                    "Up to S${item.currentSeason.coerceAtLeast(1)}E${item.currentEpisode.toString().padStart(2, '0')}"
                } else {
                    "Premise Only"
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("detail_catchup_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Spoiler-Safe Catch-Up",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Text(
                                text = progressBadge,
                                style = MonoSmallStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        when (recapState) {
                            is EpisodeRecapUiState.Idle -> {
                                Text(
                                    text = item.synopsis.ifBlank { "Generate a spoiler-safe 3-bullet recap strictly locked to your logged episode." },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (lastWatched != null) {
                                    Text(
                                        text = "Last watched: ${lastWatched.code} · ${lastWatched.title} (${lastWatched.tag})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onGenerateRecap(item, false) },
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("detail_generate_recap_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Get 3-Bullet Spoiler-Safe Recap",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            is EpisodeRecapUiState.Loading -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(vertical = 6.dp)
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Building spoiler-safe recap ($progressBadge)...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            is EpisodeRecapUiState.Success -> {
                                recapState.recap.bullets.forEach { bullet ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = "•",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                        Text(
                                            text = bullet,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${recapState.recap.spoilerGuardLabel}${if (recapState.recap.fromCache) " · Cached" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                    TextButton(
                                        onClick = { onGenerateRecap(item, true) },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "Refresh",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                            }
                            is EpisodeRecapUiState.Error -> {
                                Text(
                                    text = recapState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                TextButton(
                                    onClick = { onGenerateRecap(item, false) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Retry Recap",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Interactive Franchise & Watch-Order Timeline
            if (linkedSequels.isNotEmpty() || item.currentSeason > 1) {
                item {
                    FranchiseWatchOrderTimeline(
                        media = item,
                        linkedSequels = linkedSequels,
                        onToggleSequelPlan = onToggleSequelPlan,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // Season Switcher Pills + Filler/Canon Guide + Episodes Header
            if (allSeasonEpisodes.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Episodes",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Canon Guide: $canonPercent% Canon",
                                    style = MonoSmallStyle,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                availableSeasons.forEach { seasonNum ->
                                    FilterChipPill(
                                        label = "Season $seasonNum",
                                        selected = selectedSeason == seasonNum,
                                        onClick = { selectedSeason = seasonNum }
                                    )
                                }
                            }
                        }

                        val nextCanonEpisode = allSeasonEpisodes.firstOrNull {
                            !it.isWatched && it.tag.equals("Canon", ignoreCase = true)
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CanonFilter.entries.forEach { filter ->
                                FilterChipPill(
                                    label = filter.label,
                                    selected = selectedCanonFilter == filter,
                                    usePrimaryAccent = true,
                                    onClick = { selectedCanonFilter = filter },
                                    modifier = Modifier.testTag("canon_filter_${filter.name.lowercase()}")
                                )
                            }
                            if (nextCanonEpisode != null) {
                                FilterChipPill(
                                    label = "Jump to Next Canon (${nextCanonEpisode.code})",
                                    selected = false,
                                    leadingIcon = Icons.Filled.PlayArrow,
                                    onClick = {
                                        selectedCanonFilter = CanonFilter.CANON_ONLY
                                        onToggleEpisodeWatched(nextCanonEpisode)
                                    },
                                    modifier = Modifier.testTag("jump_next_canon_button")
                                )
                            }
                        }
                    }
                }

                items(seasonEpisodes, key = { it.id }) { ep ->
                    val isBlurred = ep.isSpoilerProtected &&
                        uiState.spoilerSafeMode &&
                        !uiState.revealedEpisodeIds.contains(ep.id)

                    EpisodeRowCard(
                        episode = ep,
                        isBlurred = isBlurred,
                        onToggleWatched = { onToggleEpisodeWatched(ep) },
                        onToggleReveal = { onToggleEpisodeSpoilerReveal(ep.id) },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // Personal Notes & Rewatches Card
            item {
                Surface(
                    onClick = { showRatingSheet = true },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("detail_notes_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Personal Notes${if (item.rewatchCount > 0) " · Rewatches: ${item.rewatchCount}" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = "Tap to edit",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = item.personalNotes.ifBlank { "Add your spoiler-safe thoughts, rating, custom tags, or rewatch count." },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (item.customTags.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 6.dp)
                            ) {
                                item.customTags.forEach { tag ->
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                                    ) {
                                        Text(
                                            text = "#$tag",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTrailerDialog) {
        AlertDialog(
            onDismissRequest = { showTrailerDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text("${item.title} · Overview", style = MaterialTheme.typography.headlineSmall)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PosterImage(
                        url = item.backdropUrl,
                        contentDescription = item.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Text(
                        text = item.synopsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Streaming on ${item.platform} · ${item.studioAndCast}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showTrailerDialog = false }) {
                    Text("Close", color = MaterialTheme.colorScheme.primary)
                }
            }
        )
    }

    if (showRatingSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var draftRating by remember(item.id, item.userRating) {
            mutableIntStateOf(if (item.userRating > 0) item.userRating else 9)
        }
        var draftNotes by remember(item.id, item.personalNotes) {
            mutableStateOf(item.personalNotes)
        }
        var draftRewatch by remember(item.id, item.rewatchCount) {
            mutableIntStateOf(item.rewatchCount)
        }
        var draftTags by remember(item.id, item.customTags) {
            mutableStateOf(item.customTags.toSet())
        }

        ModalBottomSheet(
            onDismissRequest = { showRatingSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Rate & Log · ${item.title}",
                    style = MaterialTheme.typography.headlineSmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    (1..10).forEach { score ->
                        val selected = draftRating == score
                        Surface(
                            onClick = { draftRating = score },
                            shape = RoundedCornerShape(6.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$score",
                                    style = MonoSmallStyle
                                )
                            }
                        }
                    }
                }

                // Rewatch Counter
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Rewatch Counter",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            onClick = { if (draftRewatch > 0) draftRewatch-- },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Remove,
                                    contentDescription = "Decrease rewatches",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = "$draftRewatch",
                            style = MonoSmallStyle,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Surface(
                            onClick = { if (draftRewatch < 500) draftRewatch++ },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Increase rewatches",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Custom Tags
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Custom Tags",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PRESET_CUSTOM_TAGS.forEach { tag ->
                            val selected = tag in draftTags
                            FilterChipPill(
                                label = "#$tag",
                                selected = selected,
                                usePrimaryAccent = true,
                                onClick = {
                                    draftTags = if (selected) draftTags - tag else draftTags + tag
                                },
                                modifier = Modifier.testTag("custom_tag_${tag.lowercase()}")
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = draftNotes,
                    onValueChange = { draftNotes = it },
                    label = { Text("Personal Notes & Review") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        onUpdateRatingNotesRewatch(item.id, draftRating, draftNotes, draftRewatch, draftTags.toList())
                        showRatingSheet = false
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Rating, Tags & Notes", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun EpisodeRowCard(
    episode: EpisodeEntity,
    isBlurred: Boolean,
    onToggleWatched: () -> Unit,
    onToggleReveal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isCanon = episode.tag.equals("Canon", ignoreCase = true)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleWatched)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Checkbox(
                    checked = episode.isWatched,
                    onCheckedChange = { onToggleWatched() },
                    colors = CheckboxDefaults.colors(
                        checkedColor = MaterialTheme.colorScheme.secondary,
                        uncheckedColor = MaterialTheme.colorScheme.outline
                    )
                )

                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .height(40.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            if (episode.isSpoilerProtected) onToggleReveal()
                        }
                ) {
                    PosterImage(
                        url = episode.stillUrl,
                        contentDescription = episode.title,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (isBlurred && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    Modifier.blur(12.dp)
                                } else {
                                    Modifier
                                }
                            )
                    )
                    if (isBlurred) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Visibility,
                                contentDescription = "Reveal episode still",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = episode.code,
                            style = MonoSmallStyle,
                            color = if (isCanon) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (isCanon) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = if (isCanon) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onTertiaryContainer
                        ) {
                            Text(
                                text = episode.tag,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = episode.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = episode.durationOrCountdown,
                style = MonoSmallStyle,
                color = if (episode.isWatched) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.secondary
            )
        }
    }
}
