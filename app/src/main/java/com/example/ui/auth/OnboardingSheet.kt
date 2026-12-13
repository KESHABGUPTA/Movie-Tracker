package com.example.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.FilterChipPill

private val ONBOARDING_GENRES = listOf(
    "Sci-Fi", "Anime", "Thriller", "Fantasy", "Action", "K-Drama", "Mystery", "Drama"
)

private val ONBOARDING_PLATFORMS = listOf(
    "Netflix", "Crunchyroll", "Apple TV+", "Prime Video", "Max", "Disney+", "Hulu"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OnboardingSheet(
    initialGenres: List<String>,
    initialPlatforms: List<String>,
    onComplete: (List<String>, List<String>) -> Unit,
    onJumpToImport: () -> Unit,
    onSkip: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedGenres by remember(initialGenres) {
        mutableStateOf(initialGenres.ifEmpty { listOf("Sci-Fi", "Anime") }.toSet())
    }
    var selectedPlatforms by remember(initialPlatforms) {
        mutableStateOf(initialPlatforms.ifEmpty { listOf("Netflix", "Crunchyroll") }.toSet())
    }

    ModalBottomSheet(
        onDismissRequest = onSkip,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "60-Second Setup",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "Personalize Your Radar & Picks",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier.testTag("onboarding_skip_button")
                ) {
                    Text("Skip", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Favorite Genres",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ONBOARDING_GENRES.forEach { genre ->
                            val isSelected = genre in selectedGenres
                            FilterChipPill(
                                label = genre,
                                selected = isSelected,
                                usePrimaryAccent = true,
                                onClick = {
                                    selectedGenres = if (isSelected) selectedGenres - genre else selectedGenres + genre
                                },
                                modifier = Modifier.testTag("onboarding_genre_${genre.lowercase()}")
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Your Streaming Platforms",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ONBOARDING_PLATFORMS.forEach { platform ->
                            val isSelected = platform in selectedPlatforms
                            FilterChipPill(
                                label = platform,
                                selected = isSelected,
                                onClick = {
                                    selectedPlatforms = if (isSelected) selectedPlatforms - platform else selectedPlatforms + platform
                                },
                                modifier = Modifier.testTag("onboarding_platform_${platform.lowercase()}")
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    onComplete(selectedGenres.toList(), selectedPlatforms.toList())
                    onJumpToImport()
                },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_import_button")
            ) {
                Text(
                    text = "Save & Jump to MAL / AniList Import",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Button(
                onClick = { onComplete(selectedGenres.toList(), selectedPlatforms.toList()) },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_save_button")
            ) {
                Text("Start Tracking", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
