package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.MediaItemEntity
import com.example.data.model.SequelAlertEntity
import com.example.data.model.WatchStatus
import com.example.ui.theme.MonoSmallStyle

/**
 * Animated shimmer skeleton placeholder card for loading feeds and catalogs.
 */
@Composable
fun ShimmerMediaCard(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val offset by transition.animateFloat(
        initialValue = 0f,
        targetValue = 600f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerOffset"
    )
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlight = MaterialTheme.colorScheme.surfaceContainerHighest
    val brush = Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(offset - 300f, 0f),
        end = Offset(offset, 200f)
    )

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .height(82.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(brush)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.7f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(brush)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.45f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(brush)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(brush)
                )
            }
        }
    }
}

/**
 * Live cloud sync or amber Offline/Syncing pill.
 */
@Composable
fun SyncStatusPill(
    isOfflineOrError: Boolean,
    labelOverride: String? = null,
    modifier: Modifier = Modifier
) {
    val bg = if (isOfflineOrError) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = if (isOfflineOrError) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.secondary
    }
    val label = labelOverride ?: if (isOfflineOrError) "Offline · Cached" else "Cloud Synced"

    Surface(
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isOfflineOrError) Icons.Filled.CloudOff else Icons.Filled.CloudDone,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1
            )
        }
    }
}

/**
 * Interactive prompt shown when the user logs the final episode of a series or anime season.
 */
@Composable
fun SeasonCompleteDialog(
    media: MediaItemEntity,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var selectedRating by remember(media.id) {
        mutableIntStateOf(if (media.userRating in 1..10) media.userRating else 9)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Season Complete!",
                    style = MaterialTheme.typography.headlineSmall
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "You finished ${media.title} (${media.formattedEpisodeTag()}). Rate it & mark Completed?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    (1..10).forEach { score ->
                        val active = score == selectedRating
                        Surface(
                            onClick = { selectedRating = score },
                            shape = RoundedCornerShape(6.dp),
                            color = if (active) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = if (active) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("season_complete_score_$score")
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = "$score", style = MonoSmallStyle)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedRating) },
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.testTag("season_complete_confirm")
            ) {
                Text("Rate $selectedRating/10 & Complete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Later", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

private enum class FranchiseOrderMode(val label: String) {
    RELEASE("Release Order"),
    CHRONOLOGICAL("Chronological")
}

private data class FranchiseNode(
    val id: String,
    val label: String,
    val title: String,
    val subtitle: String,
    val nodeKind: String, // "completed", "watching", "upcoming"
    val linkedAlert: SequelAlertEntity? = null
)

/**
 * Interactive horizontal franchise & watch-order timeline with Release/Chronological toggle,
 * color-coded Teal (Completed), Crimson (Watching), and Amber dashed (Upcoming Sequel).
 */
@Composable
fun FranchiseWatchOrderTimeline(
    media: MediaItemEntity,
    linkedSequels: List<SequelAlertEntity>,
    onToggleSequelPlan: (SequelAlertEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var orderMode by remember(media.id) { mutableStateOf(FranchiseOrderMode.RELEASE) }

    val baseNodes = remember(media.id, media.watchStatus, linkedSequels) {
        val list = mutableListOf<FranchiseNode>()
        if (media.currentSeason > 1) {
            list.add(
                FranchiseNode(
                    id = "${media.id}_s1",
                    label = "Season 1",
                    title = "${media.title.substringBefore(":")} S1",
                    subtitle = "Main Entry",
                    nodeKind = "completed"
                )
            )
        }
        list.add(
            FranchiseNode(
                id = media.id,
                label = if (media.watchStatus == WatchStatus.COMPLETED) "Completed" else "Current",
                title = media.title,
                subtitle = media.formattedEpisodeTag(),
                nodeKind = if (media.watchStatus == WatchStatus.COMPLETED) "completed" else "watching"
            )
        )
        linkedSequels.forEach { seq ->
            list.add(
                FranchiseNode(
                    id = seq.id,
                    label = seq.relationType.replace('_', ' ').replaceFirstChar { it.uppercase() },
                    title = seq.title,
                    subtitle = seq.releaseWindow,
                    nodeKind = "upcoming",
                    linkedAlert = seq
                )
            )
        }
        list
    }

    val orderedNodes = if (orderMode == FranchiseOrderMode.RELEASE) {
        baseNodes
    } else {
        baseNodes.sortedBy {
            when {
                it.label.contains("Prequel", ignoreCase = true) -> 0
                it.nodeKind == "completed" -> 1
                it.nodeKind == "watching" -> 2
                else -> 3
            }
        }
    }

    val tealColor = MaterialTheme.colorScheme.secondary
    val crimsonColor = MaterialTheme.colorScheme.primaryContainer
    val amberColor = MaterialTheme.colorScheme.tertiary

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("detail_franchise_timeline")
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
                    text = "Franchise & Watch Order",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FranchiseOrderMode.entries.forEach { mode ->
                        FilterChipPill(
                            label = mode.label,
                            selected = orderMode == mode,
                            onClick = { orderMode = mode },
                            modifier = Modifier.testTag("franchise_order_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(orderedNodes, key = { _, node -> node.id }) { index, node ->
                    val isUpcoming = node.nodeKind == "upcoming"
                    val accent = when (node.nodeKind) {
                        "completed" -> tealColor
                        "watching" -> crimsonColor
                        else -> amberColor
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(156.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .drawBehind {
                                    val stroke = if (isUpcoming) {
                                        Stroke(
                                            width = 2.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                        )
                                    } else {
                                        Stroke(width = 1.5.dp.toPx())
                                    }
                                    drawRoundRect(
                                        color = accent,
                                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                                        style = stroke
                                    )
                                }
                                .clickable(enabled = node.linkedAlert != null) {
                                    node.linkedAlert?.let(onToggleSequelPlan)
                                }
                                .padding(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = node.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                        maxLines = 1
                                    )
                                    if (node.linkedAlert != null) {
                                        Text(
                                            text = if (node.linkedAlert.isAddedToPlan) "Planned" else "+ Plan",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (node.linkedAlert.isAddedToPlan) tealColor else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Text(
                                    text = node.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = node.subtitle,
                                    style = MonoSmallStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (index < orderedNodes.lastIndex) {
                            Text(
                                text = "→",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Regional "Where to Watch" & OTT Drop Tracker card with inline region selector
 * and "Notify on OTT" toggle.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhereToWatchCard(
    media: MediaItemEntity,
    selectedRegion: String,
    onSelectRegion: (String) -> Unit,
    onToggleOttNotify: () -> Unit,
    modifier: Modifier = Modifier
) {
    val providers = remember(media.streamingProviders, media.platform) {
        val raw = media.streamingProviders.ifEmpty {
            media.platform.split("·", "/", ",").map { it.trim() }.filter { it.isNotBlank() }
        }
        raw.distinct().take(5)
    }
    val isTheatricalOrTba = providers.any {
        it.contains("Theater", ignoreCase = true) ||
            it.contains("Cinema", ignoreCase = true) ||
            it.contains("TBA", ignoreCase = true)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("detail_where_to_watch")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tv,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Where to Watch ($selectedRegion)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    onClick = onToggleOttNotify,
                    shape = CircleShape,
                    color = if (media.radarEnabled) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.testTag("detail_ott_notify_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (media.radarEnabled) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsNone,
                            contentDescription = null,
                            tint = if (media.radarEnabled) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (isTheatricalOrTba) "Notify OTT" else if (media.radarEnabled) "OTT Alert On" else "OTT Alert Off",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (media.radarEnabled) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                providers.forEach { provider ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = provider,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Region:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                listOf("US", "IN", "JP", "GB", "AU").forEach { region ->
                    FilterChipPill(
                        label = region,
                        selected = selectedRegion.equals(region, ignoreCase = true),
                        onClick = { onSelectRegion(region) },
                        modifier = Modifier.testTag("detail_region_${region.lowercase()}")
                    )
                }
            }
        }
    }
}
