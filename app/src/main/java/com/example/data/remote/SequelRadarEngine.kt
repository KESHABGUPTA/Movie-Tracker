package com.example.data.remote

import com.example.data.model.MediaItemEntity
import com.example.data.model.MediaType
import com.example.data.model.SequelAlertEntity
import com.example.data.model.WatchStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

data class SequelScanOutcome(
    val discovered: List<DiscoveredSequel>,
    val dateShifts: List<SequelDateShift>
)

class SequelRadarEngine(
    private val aniListClient: AniListClient,
    private val tmdbClient: TmdbClient
) {
    /**
     * Batched scanner (up to 30 active titles per run, chunked into batches of 6 with per-title
     * timeouts) across AniList relations and TMDB collections/renewals. Also detects release-date
     * shifts against existing tracked sequels.
     */
    suspend fun scanLibraryForSequels(
        library: List<MediaItemEntity>,
        existingSequels: List<SequelAlertEntity>,
        includeAdultAnime: Boolean,
        region: String = tmdbClient.defaultRegion()
    ): SequelScanOutcome = coroutineScope {
        val candidates = library.filter {
            it.radarEnabled && (it.watchStatus == WatchStatus.WATCHING || it.watchStatus == WatchStatus.COMPLETED)
        }.take(30)

        val rawDiscovered = mutableListOf<DiscoveredSequel>()
        candidates.chunked(6).forEach { batch ->
            val batchResults = batch.map { item ->
                async {
                    withTimeoutOrNull(12_000L) {
                        when {
                            item.mediaType == MediaType.ANIME -> {
                                val aniId = if (item.source == "anilist") item.externalId.toIntOrNull() else null
                                aniListClient.discoverSequelsForAnime(
                                    parentMediaId = item.id,
                                    parentTitle = item.title,
                                    externalAniListId = aniId,
                                    includeAdult = includeAdultAnime
                                )
                            }
                            item.mediaType == MediaType.MOVIE && item.source == "tmdb_movie" -> {
                                tmdbClient.discoverMovieSequels(
                                    parentMediaId = item.id,
                                    parentTitle = item.title,
                                    tmdbMovieId = item.externalId,
                                    region = region
                                )
                            }
                            item.mediaType == MediaType.SERIES && item.source == "tmdb_tv" -> {
                                tmdbClient.discoverSeriesRenewals(
                                    parentMediaId = item.id,
                                    parentTitle = item.title,
                                    tmdbTvId = item.externalId,
                                    currentSeason = item.currentSeason
                                )
                            }
                            else -> emptyList()
                        }
                    }.orEmpty()
                }
            }.awaitAll().flatten()
            rawDiscovered.addAll(batchResults)
        }

        val existingById = existingSequels.associateBy { it.id }
        val dateShifts = mutableListOf<SequelDateShift>()
        val normalized = rawDiscovered.distinctBy { it.id }.map { seq ->
            val prev = existingById[seq.id]
            val prevWindow = prev?.releaseWindow?.trim().orEmpty()
            val newWindow = seq.releaseWindow.trim()
            val isMeaningfulShift = prev != null &&
                prevWindow.isNotBlank() &&
                newWindow.isNotBlank() &&
                !prevWindow.equals(newWindow, ignoreCase = true) &&
                !prevWindow.contains("d ") &&
                !newWindow.contains("d ")

            if (isMeaningfulShift) {
                dateShifts.add(
                    SequelDateShift(
                        id = NetworkSanitizer.toSafeDocId("shift_${seq.id}_${newWindow}"),
                        sequelId = seq.id,
                        sequelTitle = seq.title,
                        previousDate = prevWindow.take(40),
                        newDate = newWindow.take(40),
                        source = seq.source
                    )
                )
                seq.copy(
                    oldDate = prevWindow.take(40),
                    statusBadge = if (newWindow > prevWindow) "Delayed" else "Date Updated"
                )
            } else {
                seq
            }
        }

        SequelScanOutcome(
            discovered = normalized,
            dateShifts = dateShifts
        )
    }
}
