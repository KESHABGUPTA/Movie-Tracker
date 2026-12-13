package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MediaItemEntity
import com.example.data.model.MediaType
import com.example.data.model.WatchStatus
import com.example.ui.CinePulseUiState
import com.example.ui.LibrarySortOption
import com.example.ui.components.FilterChipPill
import com.example.ui.components.PosterImage
import com.example.ui.components.ProfileAvatarButton
import com.example.ui.theme.MonoSmallStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyListScreen(
    uiState: CinePulseUiState,
    onSelectStatus: (WatchStatus) -> Unit,
    onSelectMediaType: (MediaType?) -> Unit,
    onSelectSort: (LibrarySortOption) -> Unit,
    onSelectCollection: (String?) -> Unit,
    onCreateCollection: (String, String) -> Unit,
    onRenameCollection: (String, String, String) -> Unit,
    onDeleteCollection: (String) -> Unit,
    onToggleViewMode: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onExportJson: () -> String,
    onExportCsv: () -> String,
    onImportContent: (String) -> Unit,
    onImportAniListUsername: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showCreateListDialog by remember { mutableStateOf(false) }
    var showRenameListDialog by remember { mutableStateOf(false) }
    var showAniListDialog by remember { mutableStateOf(false) }
    var showToolsMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { text ->
                onImportContent(text)
            }
        }
    }

    val activeCollection = uiState.customCollections.firstOrNull { it.id == uiState.selectedCollectionId }
    val baseFiltered = if (activeCollection != null) {
        val ids = activeCollection.mediaIds.toSet()
        uiState.allMedia.filter { it.id in ids }
    } else {
        uiState.allMedia.filter { it.watchStatus == uiState.libraryStatusFilter }
    }.filter { item ->
        uiState.libraryTypeFilter == null || item.mediaType == uiState.libraryTypeFilter
    }
    val filteredItems = when (uiState.librarySortOption) {
        LibrarySortOption.RECENTLY_UPDATED -> baseFiltered
        LibrarySortOption.HIGHEST_RATED -> baseFiltered.sortedByDescending {
            if (it.userRating > 0) it.userRating.toDouble() else it.communityRating
        }
        LibrarySortOption.TITLE_AZ -> baseFiltered.sortedBy { it.title.lowercase() }
        LibrarySortOption.PROGRESS_DESC -> baseFiltered.sortedByDescending { it.progressFraction() }
    }

    val userInitials = remember(uiState.userDisplayName) {
        uiState.userDisplayName
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "CP" }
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
                        text = stringResource(R.string.nav_my_list),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            Surface(
                                onClick = { showToolsMenu = true },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("library_export_import_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.IosShare,
                                        contentDescription = "Export or Import Watchlist",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showToolsMenu,
                                onDismissRequest = { showToolsMenu = false },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Export Watchlist (JSON)") },
                                    onClick = {
                                        showToolsMenu = false
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/json"
                                            putExtra(Intent.EXTRA_SUBJECT, "CinePulse Watchlist Export (JSON)")
                                            putExtra(Intent.EXTRA_TEXT, onExportJson())
                                        }
                                        context.startActivity(Intent.createChooser(share, "Export JSON"))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Export Watchlist (CSV)") },
                                    onClick = {
                                        showToolsMenu = false
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/csv"
                                            putExtra(Intent.EXTRA_SUBJECT, "CinePulse Watchlist Export (CSV)")
                                            putExtra(Intent.EXTRA_TEXT, onExportCsv())
                                        }
                                        context.startActivity(Intent.createChooser(share, "Export CSV"))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Import MAL XML / AniList / IMDb / Letterboxd") },
                                    onClick = {
                                        showToolsMenu = false
                                        importLauncher.launch(arrayOf("*/*"))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Import by AniList Username (Live GraphQL)") },
                                    onClick = {
                                        showToolsMenu = false
                                        showAniListDialog = true
                                    }
                                )
                            }
                        }

                        Surface(
                            onClick = onToggleViewMode,
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("library_view_toggle")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (uiState.isLibraryGrid) {
                                        Icons.AutoMirrored.Filled.ViewList
                                    } else {
                                        Icons.Filled.GridView
                                    },
                                    contentDescription = stringResource(R.string.cd_toggle_view),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        ProfileAvatarButton(
                            initials = userInitials,
                            onClick = onOpenProfile
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Watch Status Chips (including Dropped)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WatchStatus.entries.forEach { status ->
                    FilterChipPill(
                        label = status.label,
                        selected = activeCollection == null && uiState.libraryStatusFilter == status,
                        onClick = { onSelectStatus(status) },
                        modifier = Modifier.testTag("library_filter_${status.name.lowercase()}")
                    )
                }
            }

            // Media-Type Filter Chips + Sort Dropdown
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        FilterChipPill(
                            label = "All",
                            selected = uiState.libraryTypeFilter == null,
                            usePrimaryAccent = true,
                            onClick = { onSelectMediaType(null) },
                            modifier = Modifier.testTag("library_type_all")
                        )
                    }
                    items(listOf(MediaType.MOVIE, MediaType.SERIES, MediaType.ANIME)) { type ->
                        FilterChipPill(
                            label = type.label,
                            selected = uiState.libraryTypeFilter == type,
                            usePrimaryAccent = true,
                            onClick = { onSelectMediaType(type) },
                            modifier = Modifier.testTag("library_type_${type.name.lowercase()}")
                        )
                    }
                }
                Box {
                    Surface(
                        onClick = { showSortMenu = true },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.testTag("library_sort_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Sort,
                                contentDescription = "Sort library",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = uiState.librarySortOption.label.substringBefore(" "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        LibrarySortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        color = if (uiState.librarySortOption == option) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                },
                                onClick = {
                                    showSortMenu = false
                                    onSelectSort(option)
                                }
                            )
                        }
                    }
                }
            }

            // Custom Collections Strip
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    FilterChipPill(
                        label = "New List",
                        selected = false,
                        leadingIcon = Icons.Filled.Add,
                        onClick = { showCreateListDialog = true },
                        modifier = Modifier.testTag("create_collection_button")
                    )
                }
                items(uiState.customCollections, key = { it.id }) { col ->
                    FilterChipPill(
                        label = "${col.name} (${col.mediaIds.size})",
                        selected = uiState.selectedCollectionId == col.id,
                        usePrimaryAccent = true,
                        onClick = {
                            if (uiState.selectedCollectionId == col.id) {
                                onSelectCollection(null)
                            } else {
                                onSelectCollection(col.id)
                            }
                        },
                        modifier = Modifier.testTag("collection_chip_${col.id}")
                    )
                }
            }

            if (activeCollection != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeCollection.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (activeCollection.description.isNotBlank()) {
                                Text(
                                    text = activeCollection.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                onClick = { showRenameListDialog = true },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("rename_collection_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = "Rename collection",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                            Surface(
                                onClick = { onDeleteCollection(activeCollection.id) },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete collection",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (filteredItems.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (activeCollection != null) {
                                "No titles in ${activeCollection.name}"
                            } else {
                                "No titles in ${uiState.libraryStatusFilter.label}"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (activeCollection != null) {
                                "Open any title detail page to add it to this collection."
                            } else {
                                "Use Universal Search or Sequel Radar to add titles here."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (uiState.isLibraryGrid) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 136.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredItems, key = { it.id }) { item ->
                        LibraryGridCard(item = item, onClick = { onOpenDetail(item.id) })
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 136.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredItems, key = { it.id }) { item ->
                        LibraryListRow(item = item, onClick = { onOpenDetail(item.id) })
                    }
                }
            }
        }
    }

    if (showCreateListDialog) {
        var name by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateListDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Create Custom List", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("List Name") },
                        placeholder = { Text("e.g. Top Mind-Bending Thrillers") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description (Optional)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreateCollection(name.trim(), description.trim())
                            showCreateListDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateListDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showRenameListDialog && activeCollection != null) {
        var renameTitle by remember(activeCollection.id) { mutableStateOf(activeCollection.name) }
        var renameDesc by remember(activeCollection.id) { mutableStateOf(activeCollection.description) }
        AlertDialog(
            onDismissRequest = { showRenameListDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Rename Custom List", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = renameTitle,
                        onValueChange = { renameTitle = it },
                        label = { Text("List Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = renameDesc,
                        onValueChange = { renameDesc = it },
                        label = { Text("Description") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameTitle.isNotBlank()) {
                            onRenameCollection(activeCollection.id, renameTitle.trim(), renameDesc.trim())
                            showRenameListDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameListDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAniListDialog) {
        var username by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAniListDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Import AniList Library", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter any public AniList username to import anime progress, scores, and rewatches via GraphQL.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("AniList Username") },
                        placeholder = { Text("e.g. Josh") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("anilist_username_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (username.isNotBlank()) {
                            onImportAniListUsername(username.trim())
                            showAniListDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("anilist_import_confirm")
                ) {
                    Text(if (uiState.isImportingAniList) "Importing..." else "Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAniListDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun LibraryGridCard(
    item: MediaItemEntity,
    onClick: () -> Unit
) {
    val displayRating = if (item.userRating > 0) "${item.userRating}.0" else "${item.communityRating}"
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("library_card_${item.id}")
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PosterImage(
                url = item.posterUrl,
                contentDescription = item.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(8.dp))
            )
            Text(
                text = "${item.formattedEpisodeTag()} · $displayRating ★",
                style = MonoSmallStyle,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LibraryListRow(
    item: MediaItemEntity,
    onClick: () -> Unit
) {
    val displayRating = if (item.userRating > 0) "${item.userRating}.0" else "${item.communityRating}"
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("library_row_${item.id}")
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PosterImage(
                url = item.posterUrl,
                contentDescription = item.title,
                modifier = Modifier
                    .width(48.dp)
                    .height(72.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.platform} · ${item.mediaType.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${item.formattedEpisodeTag()} · $displayRating ★",
                    style = MonoSmallStyle,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}
