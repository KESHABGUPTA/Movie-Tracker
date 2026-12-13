package com.example.data.remote

import android.util.Log
import com.example.data.cloud.LibraryItemDoc
import com.example.data.model.MediaType
import com.example.data.model.RadarFilter
import com.example.data.model.WatchStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class AniListClient(
    private val httpClient: OkHttpClient
) {
    private data class CacheEntry<T>(val value: T, val expiresAt: Long)

    private val searchCache = ConcurrentHashMap<String, CacheEntry<List<RemoteMediaResult>>>()
    private val relationCache = ConcurrentHashMap<String, CacheEntry<List<DiscoveredSequel>>>()
    private val cacheTtlMs = TimeUnit.HOURS.toMillis(24)

    suspend fun searchAnime(query: String, includeAdult: Boolean = false): List<RemoteMediaResult> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.length < 2) return@withContext emptyList()
            val cacheKey = "${trimmed.lowercase(Locale.US)}_$includeAdult"
            val now = System.currentTimeMillis()
            searchCache[cacheKey]?.let { if (it.expiresAt > now) return@withContext it.value }

            val gql = """
                query (${'$'}search: String, ${'$'}isAdult: Boolean) {
                  Page(page: 1, perPage: 12) {
                    media(search: ${'$'}search, type: ANIME, isAdult: ${'$'}isAdult, sort: POPULARITY_DESC) {
                      id
                      title { romaji english }
                      format
                      status
                      episodes
                      duration
                      seasonYear
                      averageScore
                      description(asHtml: false)
                      coverImage { large extraLarge }
                      bannerImage
                      trailer { id site }
                      studios(isMain: true) { nodes { name } }
                      nextAiringEpisode { episode timeUntilAiring }
                    }
                  }
                }
            """.trimIndent()

            val variables = JSONObject().apply {
                put("search", trimmed)
                put("isAdult", includeAdult)
            }
            val responseJson = executeGraphQl(gql, variables) ?: return@withContext emptyList()
            val mediaArray = responseJson
                .optJSONObject("data")
                ?.optJSONObject("Page")
                ?.optJSONArray("media") ?: JSONArray()

            val results = mutableListOf<RemoteMediaResult>()
            for (i in 0 until mediaArray.length()) {
                val item = mediaArray.optJSONObject(i) ?: continue
                results.add(parseMediaObject(item))
            }

            searchCache[cacheKey] = CacheEntry(results, now + cacheTtlMs)
            results
        }

    /**
     * Fetches a public AniList user's anime library directly via GraphQL MediaListCollection.
     */
    suspend fun fetchUserWatchlistByUsername(
        username: String,
        includeAdult: Boolean = false
    ): List<LibraryItemDoc> = withContext(Dispatchers.IO) {
        val cleanUser = username.trim().take(64)
        if (cleanUser.length < 2) return@withContext emptyList()

        val gql = """
            query (${'$'}userName: String) {
              MediaListCollection(userName: ${'$'}userName, type: ANIME) {
                lists {
                  entries {
                    status
                    progress
                    score(format: POINT_10)
                    repeat
                    media {
                      id
                      isAdult
                      format
                      episodes
                      duration
                      seasonYear
                      averageScore
                      description(asHtml: false)
                      title { romaji english }
                      coverImage { large extraLarge }
                      bannerImage
                      trailer { id site }
                      studios(isMain: true) { nodes { name } }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val variables = JSONObject().apply { put("userName", cleanUser) }
        val responseJson = executeGraphQl(gql, variables) ?: return@withContext emptyList()
        val lists = responseJson
            .optJSONObject("data")
            ?.optJSONObject("MediaListCollection")
            ?.optJSONArray("lists") ?: return@withContext emptyList()

        val imported = mutableListOf<LibraryItemDoc>()
        for (l in 0 until lists.length()) {
            val entries = lists.optJSONObject(l)?.optJSONArray("entries") ?: continue
            for (e in 0 until entries.length()) {
                if (imported.size >= 80) break
                val entry = entries.optJSONObject(e) ?: continue
                val media = entry.optJSONObject("media") ?: continue
                if (!includeAdult && media.optBoolean("isAdult", false)) continue

                val parsed = parseMediaObject(media)
                val status = when (entry.optString("status").uppercase(Locale.US)) {
                    "CURRENT", "REPEATING" -> WatchStatus.WATCHING.name
                    "COMPLETED" -> WatchStatus.COMPLETED.name
                    "PAUSED" -> WatchStatus.ON_HOLD.name
                    "DROPPED" -> WatchStatus.DROPPED.name
                    else -> WatchStatus.PLAN_TO_WATCH.name
                }
                val progress = entry.optInt("progress", 0).coerceIn(0, 5000)
                val rating = entry.optDouble("score", 0.0).toInt().coerceIn(0, 10)
                val rewatches = entry.optInt("repeat", 0).coerceIn(0, 500)

                imported.add(
                    LibraryItemDoc(
                        externalId = parsed.externalId,
                        source = "anilist",
                        title = parsed.title,
                        mediaType = MediaType.ANIME.name,
                        watchStatus = status,
                        posterUrl = parsed.posterUrl,
                        backdropUrl = parsed.backdropUrl,
                        platform = parsed.platform,
                        currentSeason = 1,
                        currentEpisode = progress,
                        totalEpisodes = parsed.totalEpisodes,
                        totalSeasons = 1,
                        episodeDurationMinutes = parsed.episodeDurationMinutes,
                        rating = rating,
                        communityRating = parsed.communityRating,
                        rewatchCount = rewatches,
                        yearsText = parsed.releaseYear,
                        studioAndCast = parsed.studioAndCast,
                        subtitleInfo = parsed.subtitleInfo,
                        synopsis = parsed.synopsis,
                        nextAirCountdown = parsed.nextAirCountdown,
                        franchiseKey = parsed.franchiseKey,
                        trailerYoutubeId = parsed.trailerYoutubeId,
                        trackSequels = true
                    )
                )
            }
        }
        imported.distinctBy { it.externalId }
    }

    suspend fun discoverSequelsForAnime(
        parentMediaId: String,
        parentTitle: String,
        externalAniListId: Int? = null,
        includeAdult: Boolean = false
    ): List<DiscoveredSequel> = withContext(Dispatchers.IO) {
        val cacheKey = "${externalAniListId ?: parentTitle.lowercase(Locale.US)}_$includeAdult"
        val now = System.currentTimeMillis()
        relationCache[cacheKey]?.let { if (it.expiresAt > now) return@withContext it.value }

        val gql = if (externalAniListId != null && externalAniListId > 0) {
            """
                query (${'$'}id: Int) {
                  Media(id: ${'$'}id, type: ANIME) {
                    id
                    title { romaji english }
                    relations {
                      edges {
                        relationType
                        node {
                          id
                          type
                          isAdult
                          format
                          status
                          season
                          seasonYear
                          title { romaji english }
                          coverImage { large }
                          nextAiringEpisode { episode timeUntilAiring }
                        }
                      }
                    }
                  }
                }
            """.trimIndent()
        } else {
            """
                query (${'$'}search: String, ${'$'}isAdult: Boolean) {
                  Media(search: ${'$'}search, type: ANIME, isAdult: ${'$'}isAdult) {
                    id
                    title { romaji english }
                    relations {
                      edges {
                        relationType
                        node {
                          id
                          type
                          isAdult
                          format
                          status
                          season
                          seasonYear
                          title { romaji english }
                          coverImage { large }
                          nextAiringEpisode { episode timeUntilAiring }
                        }
                      }
                    }
                  }
                }
            """.trimIndent()
        }

        val variables = JSONObject().apply {
            if (externalAniListId != null && externalAniListId > 0) {
                put("id", externalAniListId)
            } else {
                put("search", parentTitle)
                put("isAdult", includeAdult)
            }
        }

        val responseJson = executeGraphQl(gql, variables) ?: return@withContext emptyList()
        val mediaObj = responseJson.optJSONObject("data")?.optJSONObject("Media") ?: return@withContext emptyList()
        val edges = mediaObj.optJSONObject("relations")?.optJSONArray("edges") ?: JSONArray()
        val allowedRelations = setOf("SEQUEL", "SIDE_STORY", "SPIN_OFF", "ALTERNATIVE")

        val discovered = mutableListOf<DiscoveredSequel>()
        for (i in 0 until edges.length()) {
            val edge = edges.optJSONObject(i) ?: continue
            val relType = edge.optString("relationType")
            if (relType !in allowedRelations) continue
            val node = edge.optJSONObject("node") ?: continue
            if (node.optString("type") != "ANIME") continue
            if (!includeAdult && node.optBoolean("isAdult", false)) continue

            val status = node.optString("status")
            if (status !in setOf("NOT_YET_RELEASED", "RELEASING", "FINISHED")) continue
            if (status == "FINISHED" && relType != "SEQUEL") continue

            val nodeId = node.optInt("id", 0)
            if (nodeId <= 0) continue
            val titleObj = node.optJSONObject("title")
            val relTitle = titleObj?.optString("english").takeIf { !it.isNullOrBlank() }
                ?: titleObj?.optString("romaji").orEmpty()
            if (relTitle.isBlank()) continue

            val format = node.optString("format")
            val season = node.optString("season")
            val year = node.optInt("seasonYear", 0)
            val nextEp = node.optJSONObject("nextAiringEpisode")
            val timeUntil = nextEp?.optLong("timeUntilAiring", 0L) ?: 0L

            val releaseWindow = when {
                timeUntil > 0L -> formatCountdown(timeUntil)
                year > 0 && season.isNotBlank() -> "${season.lowercase(Locale.US).replaceFirstChar { it.uppercase() }} $year"
                year > 0 -> year.toString()
                status == "NOT_YET_RELEASED" -> "TBA"
                else -> "Now Streaming"
            }

            val category = when (status) {
                "RELEASING" -> RadarFilter.RELEASING_SOON
                "NOT_YET_RELEASED" -> if (year > 0) RadarFilter.CONFIRMED else RadarFilter.JUST_ANNOUNCED
                else -> RadarFilter.OTT_DROPS
            }

            val statusBadge = when (status) {
                "RELEASING" -> "Airing Now"
                "NOT_YET_RELEASED" -> if (year > 0) "Confirmed" else "Announced"
                else -> "Available"
            }

            val mappedRelation = when {
                format == "MOVIE" -> "movie"
                relType == "SPIN_OFF" -> "spin_off"
                relType == "SIDE_STORY" -> "side_story"
                else -> "sequel"
            }

            val posterUrl = NetworkSanitizer.sanitizeHttpsUrl(
                node.optJSONObject("coverImage")?.optString("large")
            )

            discovered.add(
                DiscoveredSequel(
                    id = NetworkSanitizer.toSafeDocId("anilist_${parentMediaId}_$nodeId"),
                    parentMediaId = parentMediaId,
                    sequelMediaId = "anilist_$nodeId",
                    title = relTitle.take(200),
                    sequelTo = "Sequel to: $parentTitle".take(200),
                    relationType = mappedRelation,
                    statusBadge = statusBadge.take(60),
                    source = "AniList",
                    oldDate = null,
                    releaseWindow = releaseWindow.take(80),
                    posterUrl = posterUrl,
                    category = category
                )
            )
        }

        relationCache[cacheKey] = CacheEntry(discovered, now + cacheTtlMs)
        discovered
    }

    private fun executeGraphQl(query: String, variables: JSONObject): JSONObject? {
        return try {
            val payload = JSONObject().apply {
                put("query", query)
                put("variables", variables)
            }
            val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url("https://graphql.anilist.co")
                .header("Accept", "application/json")
                .post(body)
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w("AniListClient", "AniList HTTP ${response.code}")
                    return null
                }
                val text = response.body?.string().orEmpty()
                if (text.isBlank()) null else JSONObject(text)
            }
        } catch (e: Exception) {
            Log.w("AniListClient", "AniList request failed: ${e.message}")
            null
        }
    }

    private fun parseMediaObject(item: JSONObject): RemoteMediaResult {
        val id = item.optInt("id", 0)
        val titleObj = item.optJSONObject("title")
        val title = titleObj?.optString("english").takeIf { !it.isNullOrBlank() }
            ?: titleObj?.optString("romaji").orEmpty().ifBlank { "Untitled Anime" }
        val coverObj = item.optJSONObject("coverImage")
        val poster = NetworkSanitizer.sanitizeHttpsUrl(
            coverObj?.optString("extraLarge").takeIf { !it.isNullOrBlank() }
                ?: coverObj?.optString("large")
        )
        val banner = NetworkSanitizer.sanitizeHttpsUrl(item.optString("bannerImage")).ifBlank { poster }
        val year = item.optInt("seasonYear", 0).let { if (it > 0) it.toString() else "TBA" }
        val score = (item.optInt("averageScore", 0) / 10.0).coerceIn(0.0, 10.0)
        val format = item.optString("format")
        val isMovie = format == "MOVIE"
        val episodes = item.optInt("episodes", if (isMovie) 1 else 12).coerceAtLeast(1)
        val duration = item.optInt("duration", if (isMovie) 105 else 24).coerceAtLeast(1)
        val studioName = item.optJSONObject("studios")
            ?.optJSONArray("nodes")
            ?.optJSONObject(0)
            ?.optString("name")
            .orEmpty()
            .ifBlank { "Anime Studio" }
        val nextEp = item.optJSONObject("nextAiringEpisode")
        val countdown = if (nextEp != null && nextEp.optLong("timeUntilAiring", 0L) > 0L) {
            "Ep ${nextEp.optInt("episode")} in ${formatCountdown(nextEp.optLong("timeUntilAiring"))}"
        } else {
            item.optString("status").replace('_', ' ').lowercase(Locale.US)
                .replaceFirstChar { it.uppercase() }
        }
        val trailerObj = item.optJSONObject("trailer")
        val trailerId = if (trailerObj?.optString("site").equals("youtube", ignoreCase = true)) {
            NetworkSanitizer.sanitizeYoutubeId(trailerObj?.optString("id"))
        } else {
            ""
        }
        val synopsis = NetworkSanitizer.stripHtmlTags(item.optString("description")).take(1000)

        return RemoteMediaResult(
            externalId = id.toString(),
            source = "anilist",
            title = title.take(200),
            mediaType = MediaType.ANIME,
            posterUrl = poster,
            backdropUrl = banner,
            releaseYear = year,
            communityRating = score,
            platform = "Crunchyroll",
            totalEpisodes = episodes,
            totalSeasons = 1,
            episodeDurationMinutes = duration,
            studioAndCast = studioName.take(180),
            subtitleInfo = "${if (isMovie) "Anime Film" else "Anime Series"} · $studioName".take(150),
            synopsis = synopsis.ifBlank { "Tracked via AniList." },
            nextAirCountdown = countdown.take(70),
            franchiseKey = title.lowercase(Locale.US).take(60),
            trailerYoutubeId = trailerId
        )
    }

    private fun formatCountdown(seconds: Long): String {
        val days = seconds / 86400
        val hours = (seconds % 86400) / 3600
        val mins = (seconds % 3600) / 60
        return when {
            days > 0 -> "${days}d ${hours}h"
            hours > 0 -> "${hours}h ${mins}m"
            else -> "${mins}m"
        }
    }
}
