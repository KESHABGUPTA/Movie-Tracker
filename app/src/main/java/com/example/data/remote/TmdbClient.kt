package com.example.data.remote

import android.util.Log
import com.example.BuildConfig
import com.example.data.model.MediaType
import com.example.data.model.RadarFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class TmdbClient(
    private val httpClient: OkHttpClient
) {
    private data class CacheEntry<T>(val value: T, val expiresAt: Long)

    private val searchCache = ConcurrentHashMap<String, CacheEntry<List<RemoteMediaResult>>>()
    private val sequelCache = ConcurrentHashMap<String, CacheEntry<List<DiscoveredSequel>>>()
    private val detailCache = ConcurrentHashMap<String, CacheEntry<MediaEnrichment>>()
    private val cacheTtlMs = TimeUnit.HOURS.toMillis(24)

    companion object {
        // Official TMDB mirror base URL for reliable regional/ISP reachability
        private const val TMDB_BASE_URL = "https://api.tmdb.org/3"
    }

    private val readToken: String
        get() = BuildConfig.TMDB_API_READ_TOKEN.trim().takeIf { isRealCredential(it) }.orEmpty()

    private val apiKey: String
        get() = BuildConfig.TMDB_API_KEY.trim().takeIf { isRealCredential(it) }.orEmpty()

    val isConfigured: Boolean
        get() = readToken.isNotBlank() || apiKey.isNotBlank()

    private fun isRealCredential(value: String): Boolean =
        value.isNotBlank() &&
            value != "MY_TMDB_API_KEY" &&
            value != "MY_TMDB_API_READ_TOKEN" &&
            !value.startsWith("YOUR_")

    fun defaultRegion(): String {
        val country = Locale.getDefault().country.uppercase(Locale.US)
        return if (country.length == 2) country else "US"
    }

    suspend fun searchMoviesAndSeries(
        query: String,
        typeFilter: MediaType? = null
    ): List<RemoteMediaResult> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext emptyList()
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()

        val cacheKey = "${trimmed.lowercase(Locale.US)}_${typeFilter?.name ?: "ALL"}"
        val now = System.currentTimeMillis()
        searchCache[cacheKey]?.let { if (it.expiresAt > now) return@withContext it.value }

        val combined = mutableListOf<RemoteMediaResult>()
        if (typeFilter == null || typeFilter == MediaType.MOVIE) {
            combined.addAll(fetchSearchEndpoint("search/movie", trimmed, MediaType.MOVIE))
        }
        if (typeFilter == null || typeFilter == MediaType.SERIES) {
            combined.addAll(fetchSearchEndpoint("search/tv", trimmed, MediaType.SERIES))
        }

        val sorted = combined.sortedByDescending { it.communityRating }.take(14)
        searchCache[cacheKey] = CacheEntry(sorted, now + cacheTtlMs)
        sorted
    }

    /**
     * Fetches YouTube trailer key and regional flatrate watch providers (cached 24h TTL).
     */
    suspend fun fetchMediaEnrichment(
        source: String,
        externalId: String,
        region: String = defaultRegion()
    ): MediaEnrichment? = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext null
        val numericId = externalId.toIntOrNull() ?: return@withContext null
        val endpoint = when (source) {
            "tmdb_movie" -> "movie/$numericId"
            "tmdb_tv" -> "tv/$numericId"
            else -> return@withContext null
        }

        val cleanRegion = region.uppercase(Locale.US).take(2).ifBlank { "US" }
        val cacheKey = "${endpoint}_$cleanRegion"
        val now = System.currentTimeMillis()
        detailCache[cacheKey]?.let { if (it.expiresAt > now) return@withContext it.value }

        val detail = executeGet(endpoint, mapOf("append_to_response" to "videos,watch/providers"))
            ?: return@withContext null

        val trailerId = extractYoutubeTrailerId(detail.optJSONObject("videos"))
        val providers = extractFlatrateProviders(detail.optJSONObject("watch/providers"), cleanRegion)
        val enrichment = MediaEnrichment(
            trailerYoutubeId = trailerId,
            streamingProviders = providers,
            region = cleanRegion
        )
        detailCache[cacheKey] = CacheEntry(enrichment, now + cacheTtlMs)
        enrichment
    }

    suspend fun discoverMovieSequels(
        parentMediaId: String,
        parentTitle: String,
        tmdbMovieId: String,
        region: String = defaultRegion()
    ): List<DiscoveredSequel> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext emptyList()
        val numericId = tmdbMovieId.toIntOrNull() ?: return@withContext emptyList()
        val cleanRegion = region.uppercase(Locale.US).take(2).ifBlank { "US" }
        val cacheKey = "movie_${numericId}_$cleanRegion"
        val now = System.currentTimeMillis()
        sequelCache[cacheKey]?.let { if (it.expiresAt > now) return@withContext it.value }

        val detail = executeGet("movie/$numericId", mapOf("append_to_response" to "watch/providers"))
            ?: return@withContext emptyList()
        val sequels = mutableListOf<DiscoveredSequel>()

        // Detect theatrical-to-OTT streaming availability via TMDB watch/providers
        val flatrateProviders = extractFlatrateProviders(detail.optJSONObject("watch/providers"), cleanRegion)
        if (flatrateProviders.isNotEmpty()) {
            val providerName = flatrateProviders.first()
            sequels.add(
                DiscoveredSequel(
                    id = NetworkSanitizer.toSafeDocId("tmdb_ott_${parentMediaId}_$numericId"),
                    parentMediaId = parentMediaId,
                    sequelMediaId = "tmdb_movie_$numericId",
                    title = "$parentTitle · OTT Stream".take(200),
                    sequelTo = "Now streaming on ${flatrateProviders.take(2).joinToString(" & ")} ($cleanRegion)".take(200),
                    relationType = "movie",
                    statusBadge = "OTT Drop",
                    source = "TMDB",
                    oldDate = null,
                    releaseWindow = providerName.take(80),
                    posterUrl = buildImageUrl(detail.optString("poster_path"), "w500"),
                    category = RadarFilter.OTT_DROPS
                )
            )
        }

        val collectionId = detail.optJSONObject("belongs_to_collection")?.optInt("id", 0) ?: 0
        if (collectionId <= 0) {
            sequelCache[cacheKey] = CacheEntry(sequels, now + cacheTtlMs)
            return@withContext sequels
        }

        val collection = executeGet("collection/$collectionId") ?: return@withContext sequels
        val parts = collection.optJSONArray("parts") ?: JSONArray()
        val currentRelease = detail.optString("release_date")

        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val partId = part.optInt("id", 0)
            if (partId <= 0 || partId == numericId) continue
            val partDate = part.optString("release_date")
            if (partDate.isNotBlank() && currentRelease.isNotBlank() && partDate <= currentRelease) continue

            val partTitle = part.optString("title").ifBlank { continue }
            val poster = buildImageUrl(part.optString("poster_path"), "w500")
            val isTba = partDate.isBlank()

            sequels.add(
                DiscoveredSequel(
                    id = NetworkSanitizer.toSafeDocId("tmdb_movie_${parentMediaId}_$partId"),
                    parentMediaId = parentMediaId,
                    sequelMediaId = "tmdb_movie_$partId",
                    title = partTitle.take(200),
                    sequelTo = "Sequel to: $parentTitle".take(200),
                    relationType = "movie",
                    statusBadge = if (isTba) "In Development" else "Confirmed",
                    source = "TMDB",
                    oldDate = null,
                    releaseWindow = if (isTba) "TBA" else partDate.take(10),
                    posterUrl = poster,
                    category = if (isTba) RadarFilter.JUST_ANNOUNCED else RadarFilter.CONFIRMED
                )
            )
        }

        sequelCache[cacheKey] = CacheEntry(sequels, now + cacheTtlMs)
        sequels
    }

    suspend fun discoverSeriesRenewals(
        parentMediaId: String,
        parentTitle: String,
        tmdbTvId: String,
        currentSeason: Int
    ): List<DiscoveredSequel> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext emptyList()
        val numericId = tmdbTvId.toIntOrNull() ?: return@withContext emptyList()
        val cacheKey = "tv_$numericId"
        val now = System.currentTimeMillis()
        sequelCache[cacheKey]?.let { if (it.expiresAt > now) return@withContext it.value }

        val detail = executeGet("tv/$numericId") ?: return@withContext emptyList()
        val status = detail.optString("status")
        val nextEp = detail.optJSONObject("next_episode_to_air")
        val totalSeasons = detail.optInt("number_of_seasons", currentSeason)
        val poster = buildImageUrl(detail.optString("poster_path"), "w500")

        val sequels = mutableListOf<DiscoveredSequel>()
        if (nextEp != null) {
            val nextSeasonNum = nextEp.optInt("season_number", currentSeason)
            val airDate = nextEp.optString("air_date").ifBlank { "Upcoming" }
            sequels.add(
                DiscoveredSequel(
                    id = NetworkSanitizer.toSafeDocId("tmdb_tv_${parentMediaId}_s$nextSeasonNum"),
                    parentMediaId = parentMediaId,
                    sequelMediaId = "tmdb_tv_$numericId",
                    title = "$parentTitle: Season $nextSeasonNum".take(200),
                    sequelTo = "Continuation of: $parentTitle".take(200),
                    relationType = "new_season",
                    statusBadge = "Airing Soon",
                    source = "TMDB",
                    oldDate = null,
                    releaseWindow = airDate.take(80),
                    posterUrl = poster,
                    category = RadarFilter.RELEASING_SOON
                )
            )
        } else if (status == "Returning Series" || status == "In Production" || totalSeasons > currentSeason) {
            val nextSeasonNum = maxOf(totalSeasons, currentSeason + 1)
            sequels.add(
                DiscoveredSequel(
                    id = NetworkSanitizer.toSafeDocId("tmdb_tv_${parentMediaId}_s$nextSeasonNum"),
                    parentMediaId = parentMediaId,
                    sequelMediaId = "tmdb_tv_$numericId",
                    title = "$parentTitle: Season $nextSeasonNum".take(200),
                    sequelTo = "Renewed Season of: $parentTitle".take(200),
                    relationType = "new_season",
                    statusBadge = if (status == "In Production") "In Production" else "Renewed",
                    source = "TMDB",
                    oldDate = null,
                    releaseWindow = status.ifBlank { "Confirmed" }.take(80),
                    posterUrl = poster,
                    category = RadarFilter.CONFIRMED
                )
            )
        }

        sequelCache[cacheKey] = CacheEntry(sequels, now + cacheTtlMs)
        sequels
    }

    private fun extractYoutubeTrailerId(videosObj: JSONObject?): String {
        val results = videosObj?.optJSONArray("results") ?: return ""
        var fallbackKey = ""
        for (i in 0 until results.length()) {
            val video = results.optJSONObject(i) ?: continue
            if (!video.optString("site").equals("YouTube", ignoreCase = true)) continue
            val key = NetworkSanitizer.sanitizeYoutubeId(video.optString("key"))
            if (key.isEmpty()) continue
            val type = video.optString("type")
            val official = video.optBoolean("official", false)
            if (type.equals("Trailer", ignoreCase = true) && official) return key
            if (type.equals("Trailer", ignoreCase = true) && fallbackKey.isEmpty()) fallbackKey = key
            if (type.equals("Teaser", ignoreCase = true) && fallbackKey.isEmpty()) fallbackKey = key
        }
        return fallbackKey
    }

    private fun extractFlatrateProviders(providersObj: JSONObject?, preferredRegion: String): List<String> {
        val results = providersObj?.optJSONObject("results") ?: return emptyList()
        val regionObj = results.optJSONObject(preferredRegion)
            ?: results.optJSONObject("US")
            ?: results.optJSONObject("IN")
            ?: return emptyList()
        val flatrate = regionObj.optJSONArray("flatrate") ?: return emptyList()
        val providers = mutableListOf<String>()
        for (i in 0 until flatrate.length()) {
            val name = flatrate.optJSONObject(i)?.optString("provider_name").orEmpty().trim()
            if (name.isNotBlank()) providers.add(name)
        }
        return providers.distinct().take(6)
    }

    private fun fetchSearchEndpoint(
        path: String,
        query: String,
        mediaType: MediaType
    ): List<RemoteMediaResult> {
        val json = executeGet(path, mapOf("query" to query, "include_adult" to "false")) ?: return emptyList()
        val results = json.optJSONArray("results") ?: JSONArray()
        val parsed = mutableListOf<RemoteMediaResult>()
        for (i in 0 until minOf(results.length(), 8)) {
            val item = results.optJSONObject(i) ?: continue
            val id = item.optInt("id", 0)
            if (id <= 0) continue
            val title = if (mediaType == MediaType.MOVIE) {
                item.optString("title")
            } else {
                item.optString("name")
            }.ifBlank { continue }
            val date = if (mediaType == MediaType.MOVIE) {
                item.optString("release_date")
            } else {
                item.optString("first_air_date")
            }
            val year = date.take(4).ifBlank { "TBA" }
            val rating = item.optDouble("vote_average", 0.0).takeIf { !it.isNaN() }?.coerceIn(0.0, 10.0) ?: 0.0
            val poster = buildImageUrl(item.optString("poster_path"), "w500")
            val backdrop = buildImageUrl(item.optString("backdrop_path"), "w780").ifBlank { poster }
            val overview = item.optString("overview").take(1000)

            parsed.add(
                RemoteMediaResult(
                    externalId = id.toString(),
                    source = if (mediaType == MediaType.MOVIE) "tmdb_movie" else "tmdb_tv",
                    title = title.take(200),
                    mediaType = mediaType,
                    posterUrl = poster,
                    backdropUrl = backdrop,
                    releaseYear = year,
                    communityRating = rating,
                    platform = if (mediaType == MediaType.MOVIE) "Theaters / OTT" else "Streaming",
                    totalEpisodes = if (mediaType == MediaType.MOVIE) 1 else 10,
                    totalSeasons = 1,
                    episodeDurationMinutes = if (mediaType == MediaType.MOVIE) 120 else 45,
                    studioAndCast = "TMDB Verified",
                    subtitleInfo = "${mediaType.label} · $year",
                    synopsis = overview.ifBlank { "Tracked via TMDB." },
                    nextAirCountdown = if (year != "TBA") year else "Upcoming",
                    franchiseKey = title.lowercase(Locale.US).take(60)
                )
            )
        }
        return parsed
    }

    private fun executeGet(path: String, extraParams: Map<String, String> = emptyMap()): JSONObject? {
        return try {
            val bearerCredential = when {
                readToken.isNotBlank() -> readToken
                apiKey.startsWith("eyJ") || apiKey.length > 64 -> apiKey
                else -> ""
            }
            val urlBuilder = "$TMDB_BASE_URL/$path".toHttpUrl().newBuilder()
                .addQueryParameter("language", "en-US")
            if (bearerCredential.isBlank() && apiKey.isNotBlank()) {
                urlBuilder.addQueryParameter("api_key", apiKey)
            }
            extraParams.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }

            val requestBuilder = Request.Builder()
                .url(urlBuilder.build())
                .header("Accept", "application/json")
            if (bearerCredential.isNotBlank()) {
                requestBuilder.header("Authorization", "Bearer $bearerCredential")
            }
            val request = requestBuilder.get().build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    // Never log URLs or credentials
                    Log.w("TmdbClient", "TMDB $path HTTP ${response.code}")
                    return null
                }
                val text = response.body?.string().orEmpty()
                if (text.isBlank()) null else JSONObject(text)
            }
        } catch (e: Exception) {
            Log.w("TmdbClient", "TMDB $path failed: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun buildImageUrl(path: String?, size: String): String {
        val clean = path?.trim().orEmpty()
        if (clean.isBlank() || clean == "null") return ""
        return NetworkSanitizer.sanitizeHttpsUrl("https://image.tmdb.org/t/p/$size$clean")
    }
}
