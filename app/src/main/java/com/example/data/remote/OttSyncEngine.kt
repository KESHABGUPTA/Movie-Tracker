package com.example.data.remote

import com.example.data.model.MediaItemEntity
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Batched regional TMDB watch/providers sync worker (up to 30 tracked titles per run).
 * Updates streaming availability and detects theatrical-to-OTT flatrate streaming drops.
 */
class OttSyncEngine(
    private val tmdbClient: TmdbClient
) {
    suspend fun syncWatchProviders(
        library: List<MediaItemEntity>,
        region: String = tmdbClient.defaultRegion()
    ): List<OttDropResult> = coroutineScope {
        if (!tmdbClient.isConfigured) return@coroutineScope emptyList()

        val candidates = library.filter {
            it.source == "tmdb_movie" || it.source == "tmdb_tv"
        }.take(30)

        val results = mutableListOf<OttDropResult>()
        candidates.chunked(6).forEach { batch ->
            val batchHits = batch.map { item ->
                async {
                    withTimeoutOrNull(10_000L) {
                        val enrichment = tmdbClient.fetchMediaEnrichment(
                            source = item.source,
                            externalId = item.externalId,
                            region = region
                        ) ?: return@withTimeoutOrNull null

                        if (enrichment.streamingProviders.isEmpty()) return@withTimeoutOrNull null
                        val primary = enrichment.streamingProviders.first()
                        val wasTheatricalOrUnknown = item.platform.contains("Theater", ignoreCase = true) ||
                            item.platform.equals("Streaming", ignoreCase = true) ||
                            item.streamingProviders.isEmpty()
                        val hasNewProvider = enrichment.streamingProviders.any { p ->
                            item.streamingProviders.none { it.equals(p, ignoreCase = true) }
                        }

                        OttDropResult(
                            mediaId = item.id,
                            title = item.title,
                            region = enrichment.region,
                            providers = enrichment.streamingProviders,
                            primaryProvider = primary,
                            posterUrl = item.posterUrl,
                            isNewFlatrateDrop = wasTheatricalOrUnknown || hasNewProvider
                        )
                    }
                }
            }.awaitAll().filterNotNull()
            results.addAll(batchHits)
        }
        results
    }
}
