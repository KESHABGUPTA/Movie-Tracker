package com.example.data.remote

import android.util.Log
import com.example.data.model.MediaType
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

class JikanClient(
    private val httpClient: OkHttpClient
) {
    private data class CacheEntry(val value: List<RemoteMediaResult>, val expiresAt: Long)
    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val cacheTtlMs = TimeUnit.HOURS.toMillis(24)

    suspend fun searchAnimeFallback(query: String, includeAdult: Boolean = false): List<RemoteMediaResult> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.length < 2) return@withContext emptyList()
            val cacheKey = "${trimmed.lowercase(Locale.US)}_$includeAdult"
            val now = System.currentTimeMillis()
            cache[cacheKey]?.let { if (it.expiresAt > now) return@withContext it.value }

            try {
                val urlBuilder = "https://api.jikan.moe/v4/anime".toHttpUrl().newBuilder()
                    .addQueryParameter("q", trimmed)
                    .addQueryParameter("limit", "8")
                if (!includeAdult) {
                    urlBuilder.addQueryParameter("sfw", "true")
                }

                val request = Request.Builder()
                    .url(urlBuilder.build())
                    .header("Accept", "application/json")
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        Log.w("JikanClient", "Jikan HTTP ${response.code}")
                        return@withContext emptyList()
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) return@withContext emptyList()
                    val data = JSONObject(body).optJSONArray("data") ?: JSONArray()
                    val results = mutableListOf<RemoteMediaResult>()
                    for (i in 0 until data.length()) {
                        val item = data.optJSONObject(i) ?: continue
                        val malId = item.optInt("mal_id", 0)
                        if (malId <= 0) continue
                        val title = item.optString("title_english").takeIf { it.isNotBlank() }
                            ?: item.optString("title").ifBlank { "Untitled Anime" }
                        val poster = NetworkSanitizer.sanitizeHttpsUrl(
                            item.optJSONObject("images")
                                ?.optJSONObject("jpg")
                                ?.optString("large_image_url")
                        )
                        val score = item.optDouble("score", 0.0).takeIf { !it.isNaN() }?.coerceIn(0.0, 10.0) ?: 0.0
                        val episodes = item.optInt("episodes", 12).coerceAtLeast(1)
                        val year = item.optInt("year", 0).let { if (it > 0) it.toString() else "TBA" }
                        val studio = item.optJSONArray("studios")
                            ?.optJSONObject(0)
                            ?.optString("name")
                            .orEmpty()
                            .ifBlank { "MAL Anime" }
                        val synopsis = NetworkSanitizer.stripHtmlTags(item.optString("synopsis")).take(1000)

                        results.add(
                            RemoteMediaResult(
                                externalId = malId.toString(),
                                source = "anilist",
                                title = title.take(200),
                                mediaType = MediaType.ANIME,
                                posterUrl = poster,
                                backdropUrl = poster,
                                releaseYear = year,
                                communityRating = score,
                                platform = "Crunchyroll",
                                totalEpisodes = episodes,
                                totalSeasons = 1,
                                episodeDurationMinutes = 24,
                                studioAndCast = studio.take(180),
                                subtitleInfo = "Anime · MAL ${if (score > 0) String.format(Locale.US, "%.1f", score) else "Unrated"}",
                                synopsis = synopsis.ifBlank { "Fetched via MyAnimeList / Jikan." },
                                nextAirCountdown = item.optString("status").take(70),
                                franchiseKey = title.lowercase(Locale.US).take(60)
                            )
                        )
                    }
                    cache[cacheKey] = CacheEntry(results, now + cacheTtlMs)
                    results
                }
            } catch (e: Exception) {
                Log.w("JikanClient", "Jikan fallback failed: ${e.message}")
                emptyList()
            }
        }
}
