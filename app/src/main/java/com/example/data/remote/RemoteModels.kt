package com.example.data.remote

import com.example.data.model.MediaType
import com.example.data.model.RadarFilter
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

data class RemoteMediaResult(
    val externalId: String,
    val source: String, // tmdb_movie | tmdb_tv | anilist
    val title: String,
    val mediaType: MediaType,
    val posterUrl: String,
    val backdropUrl: String,
    val releaseYear: String,
    val communityRating: Double,
    val platform: String,
    val totalEpisodes: Int,
    val totalSeasons: Int,
    val episodeDurationMinutes: Int,
    val studioAndCast: String,
    val subtitleInfo: String,
    val synopsis: String,
    val nextAirCountdown: String,
    val franchiseKey: String,
    val trailerYoutubeId: String = "",
    val streamingProviders: List<String> = emptyList()
)

data class MediaEnrichment(
    val trailerYoutubeId: String,
    val streamingProviders: List<String>,
    val region: String
)

data class DiscoveredSequel(
    val id: String,
    val parentMediaId: String,
    val sequelMediaId: String,
    val title: String,
    val sequelTo: String,
    val relationType: String, // sequel | new_season | spin_off | movie | side_story
    val statusBadge: String,
    val source: String,
    val oldDate: String?,
    val releaseWindow: String,
    val posterUrl: String,
    val category: RadarFilter
)

data class SequelDateShift(
    val id: String,
    val sequelId: String,
    val sequelTitle: String,
    val previousDate: String,
    val newDate: String,
    val source: String
)

data class OttDropResult(
    val mediaId: String,
    val title: String,
    val region: String,
    val providers: List<String>,
    val primaryProvider: String,
    val posterUrl: String,
    val isNewFlatrateDrop: Boolean
)

data class RssRawArticle(
    val id: String,
    val hashDedupe: String,
    val title: String,
    val summary: String,
    val url: String,
    val imageUrl: String,
    val sourceName: String,
    val publishedAtMillis: Long,
    val category: String // movie | series | anime
)

data class EpisodeRecapResult(
    val mediaId: String,
    val season: Int,
    val episode: Int,
    val bullets: List<String>,
    val fromCache: Boolean,
    val spoilerGuardLabel: String
)

object NetworkSanitizer {
    private val HTML_TAG_REGEX = Regex("<[^>]*>")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val YOUTUBE_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{6,20}$")

    fun sanitizeHttpsUrl(rawUrl: String?): String {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.US)
            if (scheme == "https" && !uri.host.isNullOrBlank()) {
                trimmed.take(600)
            } else {
                ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    fun sanitizeYoutubeId(rawId: String?): String {
        val trimmed = rawId?.trim().orEmpty()
        return if (YOUTUBE_ID_REGEX.matches(trimmed)) trimmed else ""
    }

    fun stripHtmlTags(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val decoded = raw
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
        return HTML_TAG_REGEX.replace(decoded, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    fun toSafeDocId(raw: String): String {
        val cleaned = raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_\\-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
        return if (cleaned.isEmpty()) "item_${System.currentTimeMillis()}" else cleaned.take(96)
    }

    fun sha256Hex(input: String): String {
        return try {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            digest.joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            input.hashCode().toUInt().toString(16)
        }
    }

    /**
     * Lightweight pg_trgm-compatible character trigram Jaccard similarity for fuzzy title matching.
     */
    fun trigramSimilarity(a: String, b: String): Double {
        val normA = normalizeForMatch(a)
        val normB = normalizeForMatch(b)
        if (normA.length < 3 || normB.length < 3) return 0.0
        if (normA == normB) return 1.0
        val setA = trigrams("  $normA ")
        val setB = trigrams("  $normB ")
        if (setA.isEmpty() || setB.isEmpty()) return 0.0
        val intersection = setA.count { it in setB }
        val union = setA.size + setB.size - intersection
        return if (union > 0) intersection.toDouble() / union.toDouble() else 0.0
    }

    private fun normalizeForMatch(raw: String): String =
        raw.lowercase(Locale.US).replace(Regex("[^a-z0-9\\s]"), " ").replace(WHITESPACE_REGEX, " ").trim()

    private fun trigrams(s: String): Set<String> {
        if (s.length < 3) return emptySet()
        val out = HashSet<String>(s.length)
        for (i in 0..s.length - 3) {
            out.add(s.substring(i, i + 3))
        }
        return out
    }
}
