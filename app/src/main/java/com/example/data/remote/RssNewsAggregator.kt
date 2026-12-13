package com.example.data.remote

import android.util.Log
import android.util.Xml
import com.example.data.model.MediaItemEntity
import com.example.data.model.NewsArticleEntity
import com.example.data.model.NewsRegionFilter
import com.example.data.model.NewsTab
import com.example.data.model.SequelAlertEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

class RssNewsAggregator(
    private val httpClient: OkHttpClient
) {
    private data class FeedSpec(
        val name: String,
        val url: String,
        val category: String,
        val defaultRegion: NewsRegionFilter = NewsRegionFilter.ALL
    )

    private val feeds = listOf(
        FeedSpec("ANN", "https://www.animenewsnetwork.com/all/rss.xml", "anime", NewsRegionFilter.ANIME),
        FeedSpec("Anime Corner", "https://animecorner.me/feed/", "anime", NewsRegionFilter.ANIME),
        FeedSpec("Otaku USA", "https://otakuusamagazine.com/feed/", "anime", NewsRegionFilter.ANIME),
        FeedSpec("Variety", "https://variety.com/v/film/feed/", "movie", NewsRegionFilter.ALL),
        FeedSpec("Deadline", "https://deadline.com/feed/", "series", NewsRegionFilter.ALL),
        FeedSpec("Collider", "https://collider.com/feed/", "series", NewsRegionFilter.ALL),
        FeedSpec("IGN", "https://feeds.feedburner.com/ign/movies-articles", "movie", NewsRegionFilter.ALL),
        FeedSpec(
            "Bollywood Hungama",
            "https://www.bollywoodhungama.com/rss/news.xml",
            "movie",
            NewsRegionFilter.INDIAN_REGIONAL
        )
    )

    @Volatile
    private var cachedRaw: List<RssRawArticle> = emptyList()

    @Volatile
    private var cacheExpiresAt: Long = 0L

    private val cacheTtlMs = TimeUnit.MINUTES.toMillis(30)

    suspend fun fetchLiveNews(
        library: List<MediaItemEntity>,
        sequels: List<SequelAlertEntity>,
        bookmarkedIds: Set<String>,
        forceRefresh: Boolean = false
    ): List<NewsArticleEntity> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val rawArticles = if (!forceRefresh && cachedRaw.isNotEmpty() && now < cacheExpiresAt) {
            cachedRaw
        } else {
            val fetched = coroutineScope {
                feeds.map { spec ->
                    async {
                        withTimeoutOrNull(10_000L) { fetchFeed(spec) }.orEmpty()
                    }
                }.awaitAll().flatten()
            }
            val deduped = fetched
                .distinctBy { it.hashDedupe }
                .sortedByDescending { it.publishedAtMillis }
                .take(55)
            if (deduped.isNotEmpty()) {
                cachedRaw = deduped
                cacheExpiresAt = now + cacheTtlMs
            }
            deduped
        }

        mapAndMatchEntities(rawArticles, library, sequels, bookmarkedIds)
    }

    /**
     * Entity Matching Pipeline: combines exact substring matching and pg_trgm-style character
     * trigram similarity against tracked titles, franchise keys, and discovered sequels.
     */
    fun mapAndMatchEntities(
        rawArticles: List<RssRawArticle>,
        library: List<MediaItemEntity>,
        sequels: List<SequelAlertEntity>,
        bookmarkedIds: Set<String>
    ): List<NewsArticleEntity> {
        val libraryTokens = library.map { item ->
            val coreTitle = item.title.substringBefore(":").trim().lowercase(Locale.US)
            Triple(
                item.id,
                item.title,
                listOf(
                    item.title.lowercase(Locale.US),
                    coreTitle,
                    item.franchiseKey.lowercase(Locale.US)
                ).filter { it.length >= 4 }.distinct()
            )
        }
        val sequelTokens = sequels.map { seq ->
            val coreTitle = seq.title.substringBefore(":").trim().lowercase(Locale.US)
            Triple(
                seq.linkedMediaId,
                seq.title,
                listOf(seq.title.lowercase(Locale.US), coreTitle).filter { it.length >= 4 }.distinct()
            )
        }

        return rawArticles.map { raw ->
            val titleLower = raw.title.lowercase(Locale.US)
            val haystack = "$titleLower ${raw.summary.lowercase(Locale.US)}"

            val matchedLib = libraryTokens.firstOrNull { (_, _, keys) ->
                keys.any { key ->
                    haystack.contains(key) ||
                        (key.length >= 6 && NetworkSanitizer.trigramSimilarity(titleLower, key) >= 0.42)
                }
            }
            val matchedSeq = if (matchedLib == null) {
                sequelTokens.firstOrNull { (_, _, keys) ->
                    keys.any { key ->
                        haystack.contains(key) ||
                            (key.length >= 6 && NetworkSanitizer.trigramSimilarity(titleLower, key) >= 0.42)
                    }
                }
            } else null

            val relatedMediaId = matchedLib?.first ?: matchedSeq?.first ?: ""
            val relatedBadge = when {
                matchedLib != null -> "Related to: ${matchedLib.second}"
                matchedSeq != null -> "Sequel Alert: ${matchedSeq.second}"
                raw.sourceName == "Bollywood Hungama" -> "Indian / Regional Cinema"
                raw.category == "anime" -> "Global Anime Launch"
                raw.category == "movie" -> "Cinema & OTT Drop"
                else -> "Series & Streaming"
            }

            val isTrailer = haystack.contains("trailer") || haystack.contains("teaser") || haystack.contains(" pv")
            val tab = when {
                matchedLib != null || matchedSeq != null -> NewsTab.FOR_YOU
                isTrailer -> NewsTab.TRAILERS
                else -> NewsTab.LAUNCHES
            }

            val region = when {
                raw.category == "anime" -> NewsRegionFilter.ANIME
                raw.sourceName == "Bollywood Hungama" ||
                    haystack.contains("bollywood") ||
                    haystack.contains("indian") ||
                    haystack.contains("tamil") ||
                    haystack.contains("telugu") ||
                    haystack.contains("malayalam") -> NewsRegionFilter.INDIAN_REGIONAL
                haystack.contains("k-drama") || haystack.contains("korean") || haystack.contains("kdrama") -> NewsRegionFilter.K_DRAMA
                else -> NewsRegionFilter.ALL
            }

            val ageText = formatRelativeAge(raw.publishedAtMillis)
            NewsArticleEntity(
                id = raw.id,
                relatedMediaId = relatedMediaId,
                relatedBadge = relatedBadge.take(120),
                sourceAndTime = "${raw.sourceName} · $ageText",
                headline = raw.title.take(280),
                summary = raw.summary.ifBlank { "Tap Read Original Source to view the full story on ${raw.sourceName}." }.take(1500),
                imageUrl = raw.imageUrl,
                tab = tab,
                regionFilter = region,
                isBookmarked = bookmarkedIds.contains(raw.id),
                articleUrl = raw.url,
                category = raw.category,
                sourceName = raw.sourceName
            )
        }
    }

    private fun fetchFeed(spec: FeedSpec): List<RssRawArticle> {
        return try {
            val request = Request.Builder()
                .url(spec.url)
                .header("User-Agent", "CinePulseAndroid/2.0")
                .header("Accept", "application/rss+xml, application/xml, text/xml")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w("RssAggregator", "${spec.name} HTTP ${response.code}")
                    return emptyList()
                }
                val xml = response.body?.string().orEmpty()
                if (xml.isBlank()) return emptyList()
                parseRssXml(xml, spec)
            }
        } catch (e: Exception) {
            Log.w("RssAggregator", "${spec.name} fetch failed: ${e.message}")
            emptyList()
        }
    }

    private fun parseRssXml(xml: String, spec: FeedSpec): List<RssRawArticle> {
        val articles = mutableListOf<RssRawArticle>()
        try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xml))

            var insideItem = false
            var currentTag = ""
            var title = ""
            var link = ""
            var description = ""
            var pubDate = ""
            var imageUrl = ""

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT && articles.size < 10) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val name = parser.name.lowercase(Locale.US)
                        if (name == "item" || name == "entry") {
                            insideItem = true
                            title = ""
                            link = ""
                            description = ""
                            pubDate = ""
                            imageUrl = ""
                        } else if (insideItem) {
                            currentTag = name
                            if ((name == "media:thumbnail" || name == "media:content" || name == "enclosure") && imageUrl.isBlank()) {
                                val candidate = parser.getAttributeValue(null, "url")
                                val safe = NetworkSanitizer.sanitizeHttpsUrl(candidate)
                                if (safe.isNotBlank()) imageUrl = safe
                            } else if (name == "link" && link.isBlank()) {
                                val href = parser.getAttributeValue(null, "href")
                                if (!href.isNullOrBlank()) link = href
                            }
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (insideItem) {
                            val text = parser.text.orEmpty()
                            when (currentTag) {
                                "title" -> title += text
                                "link" -> if (link.isBlank()) link += text
                                "description", "summary", "content:encoded" -> if (description.length < 1800) description += text
                                "pubdate", "updated", "published" -> pubDate += text
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val name = parser.name.lowercase(Locale.US)
                        if (name == "item" || name == "entry") {
                            insideItem = false
                            val cleanTitle = NetworkSanitizer.stripHtmlTags(title)
                            val safeUrl = NetworkSanitizer.sanitizeHttpsUrl(link)
                            if (cleanTitle.isNotBlank() && safeUrl.isNotBlank()) {
                                if (imageUrl.isBlank()) {
                                    val imgMatch = Regex("""src=["'](https://[^"']+\.(?:jpg|jpeg|png|webp)[^"']*)["']""", RegexOption.IGNORE_CASE)
                                        .find(description)
                                    imageUrl = NetworkSanitizer.sanitizeHttpsUrl(imgMatch?.groupValues?.getOrNull(1))
                                }
                                val cleanSummary = NetworkSanitizer.stripHtmlTags(description)
                                val normalizedKey = cleanTitle.lowercase(Locale.US)
                                    .replace(Regex("[^a-z0-9]"), "")
                                    .take(80)
                                val hashDedupe = NetworkSanitizer.sha256Hex(normalizedKey).take(32)
                                val id = NetworkSanitizer.toSafeDocId("rss_${spec.name}_${hashDedupe.take(16)}")
                                articles.add(
                                    RssRawArticle(
                                        id = id,
                                        hashDedupe = hashDedupe,
                                        title = cleanTitle,
                                        summary = cleanSummary,
                                        url = safeUrl,
                                        imageUrl = imageUrl,
                                        sourceName = spec.name,
                                        publishedAtMillis = parseDateMillis(pubDate),
                                        category = spec.category
                                    )
                                )
                            }
                        }
                        currentTag = ""
                    }
                }
                eventType = parser.next()
            }
        } catch (e: Exception) {
            Log.w("RssAggregator", "XML parse failed for ${spec.name}: ${e.message}")
        }
        return articles
    }

    private fun parseDateMillis(raw: String): Long {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return System.currentTimeMillis()
        val formats = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        for (pattern in formats) {
            try {
                val parsed = SimpleDateFormat(pattern, Locale.US).parse(trimmed)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return System.currentTimeMillis()
    }

    private fun formatRelativeAge(timestampMs: Long): String {
        val diffMin = ((System.currentTimeMillis() - timestampMs) / 60_000L).coerceAtLeast(1L)
        return when {
            diffMin < 60L -> "${diffMin}m"
            diffMin < 1440L -> "${diffMin / 60L}h"
            else -> "${diffMin / 1440L}d"
        }
    }
}
