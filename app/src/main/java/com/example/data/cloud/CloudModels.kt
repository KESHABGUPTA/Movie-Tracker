package com.example.data.cloud

import androidx.annotation.Keep
import com.example.data.model.CustomCollectionItem
import com.example.data.model.MediaItemEntity
import com.example.data.model.MediaType
import com.example.data.model.MoodFilter
import com.example.data.model.NewsArticleEntity
import com.example.data.model.NewsRegionFilter
import com.example.data.model.NewsTab
import com.example.data.model.RadarFilter
import com.example.data.model.SequelAlertEntity
import com.example.data.model.UserNotificationItem
import com.example.data.model.WatchStatus
import com.example.data.remote.EpisodeRecapResult
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Locale

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "CinePulse Member",
    val spoilerSafeMode: Boolean = true,
    val includeAdultAnime: Boolean = false,
    val watchlistOnlyCalendar: Boolean = true,
    val darkThemeEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val favoriteGenres: List<String> = emptyList(),
    val preferredPlatforms: List<String> = emptyList(),
    val preferredRegion: String = "US",
    val alertsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid.take(128),
        "displayName" to displayName.ifBlank { "CinePulse Member" }.take(80),
        "spoilerSafeMode" to spoilerSafeMode,
        "includeAdultAnime" to includeAdultAnime,
        "watchlistOnlyCalendar" to watchlistOnlyCalendar,
        "darkThemeEnabled" to darkThemeEnabled,
        "onboardingCompleted" to onboardingCompleted,
        "favoriteGenres" to favoriteGenres.filter { it.isNotBlank() }.take(10),
        "preferredPlatforms" to preferredPlatforms.filter { it.isNotBlank() }.take(10),
        "preferredRegion" to preferredRegion.uppercase(Locale.US).take(4).ifBlank { "US" },
        "alertsEnabled" to alertsEnabled,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class LibraryItemDoc(
    @DocumentId val id: String = "",
    val externalId: String = "",
    val source: String = "seed",
    val title: String = "",
    val mediaType: String = MediaType.SERIES.name,
    val watchStatus: String = WatchStatus.WATCHING.name,
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val platform: String = "",
    val currentSeason: Int = 1,
    val currentEpisode: Int = 0,
    val totalEpisodes: Int = 1,
    val totalSeasons: Int = 1,
    val episodeDurationMinutes: Int = 30,
    val rating: Int = 0,
    val communityRating: Double = 0.0,
    val rewatchCount: Int = 0,
    val notes: String = "",
    val yearsText: String = "",
    val studioAndCast: String = "",
    val subtitleInfo: String = "",
    val synopsis: String = "",
    val nextAirCountdown: String = "",
    val franchiseKey: String = "",
    val trailerYoutubeId: String = "",
    val streamingProviders: List<String> = emptyList(),
    val trackSequels: Boolean = true,
    val customTags: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toMediaItemEntity(): MediaItemEntity {
        val type = runCatching { MediaType.valueOf(mediaType) }.getOrDefault(MediaType.SERIES)
        val status = runCatching { WatchStatus.valueOf(watchStatus) }.getOrDefault(WatchStatus.WATCHING)
        val mood = when {
            type == MediaType.MOVIE -> MoodFilter.WEEKEND_MOVIE
            episodeDurationMinutes <= 30 -> MoodFilter.UNDER_30M
            else -> MoodFilter.BINGE_SERIES
        }
        val airingToday = nextAirCountdown.contains("h", ignoreCase = true) && !nextAirCountdown.contains("d", ignoreCase = true)
        return MediaItemEntity(
            id = id,
            title = title,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl.ifBlank { posterUrl },
            mediaType = type,
            watchStatus = status,
            platform = platform.ifBlank { "Streaming" },
            currentSeason = currentSeason.coerceIn(0, 200),
            currentEpisode = currentEpisode.coerceIn(0, 5000),
            totalEpisodes = totalEpisodes.coerceIn(0, 5000),
            episodeDurationMinutes = episodeDurationMinutes.coerceIn(0, 600),
            nextAirCountdown = nextAirCountdown.ifBlank { if (status == WatchStatus.COMPLETED) "Completed" else "Tracked" },
            airingTodayTitle = if (airingToday) "$title · Ep ${currentEpisode + 1}" else null,
            airingTodaySubtitle = if (airingToday) "${platform.ifBlank { "Simulcast" }} Drop" else null,
            airingTodayCountdown = if (airingToday) nextAirCountdown else null,
            yearsText = yearsText.ifBlank { "TBA" },
            communityRating = communityRating.coerceIn(0.0, 10.0),
            userRating = rating.coerceIn(0, 10),
            studioAndCast = studioAndCast.ifBlank { "CinePulse Verified" },
            subtitleInfo = subtitleInfo.ifBlank { "${type.label} · ${platform.ifBlank { "OTT" }}" },
            radarEnabled = trackSequels,
            personalNotes = notes,
            moodTag = mood,
            synopsis = synopsis,
            externalId = externalId.ifBlank { id },
            source = source,
            totalSeasons = totalSeasons.coerceIn(1, 200),
            rewatchCount = rewatchCount.coerceIn(0, 500),
            franchiseKey = franchiseKey,
            customTags = customTags.take(10),
            trailerYoutubeId = trailerYoutubeId,
            streamingProviders = streamingProviders.take(10)
        )
    }

    fun toCreateMap(): Map<String, Any> {
        val validSource = if (source in setOf("tmdb_movie", "tmdb_tv", "anilist", "seed")) source else "seed"
        val validType = if (mediaType in setOf("SERIES", "ANIME", "MOVIE")) mediaType else "SERIES"
        val validStatus = if (watchStatus in setOf("WATCHING", "COMPLETED", "PLAN_TO_WATCH", "ON_HOLD", "DROPPED")) watchStatus else "PLAN_TO_WATCH"

        val map = mutableMapOf<String, Any>(
            "externalId" to externalId.ifBlank { "ext_${System.currentTimeMillis()}" }.take(64),
            "source" to validSource,
            "title" to title.ifBlank { "Untitled" }.take(200),
            "mediaType" to validType,
            "watchStatus" to validStatus,
            "currentSeason" to currentSeason.coerceIn(0, 200),
            "currentEpisode" to currentEpisode.coerceIn(0, 5000),
            "totalEpisodes" to totalEpisodes.coerceIn(0, 5000),
            "totalSeasons" to totalSeasons.coerceIn(0, 200),
            "episodeDurationMinutes" to episodeDurationMinutes.coerceIn(0, 600),
            "rating" to rating.coerceIn(0, 10),
            "communityRating" to communityRating.coerceIn(0.0, 10.0),
            "rewatchCount" to rewatchCount.coerceIn(0, 500),
            "trackSequels" to trackSequels,
            "customTags" to customTags.filter { it.isNotBlank() }.take(10),
            "streamingProviders" to streamingProviders.filter { it.isNotBlank() }.distinct().take(10),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (posterUrl.isNotBlank()) map["posterUrl"] = posterUrl.take(600)
        if (backdropUrl.isNotBlank()) map["backdropUrl"] = backdropUrl.take(600)
        if (platform.isNotBlank()) map["platform"] = platform.take(100)
        if (notes.isNotBlank()) map["notes"] = notes.take(2000)
        if (yearsText.isNotBlank()) map["yearsText"] = yearsText.take(40)
        if (studioAndCast.isNotBlank()) map["studioAndCast"] = studioAndCast.take(200)
        if (subtitleInfo.isNotBlank()) map["subtitleInfo"] = subtitleInfo.take(160)
        if (synopsis.isNotBlank()) map["synopsis"] = synopsis.take(2000)
        if (nextAirCountdown.isNotBlank()) map["nextAirCountdown"] = nextAirCountdown.take(80)
        if (franchiseKey.isNotBlank()) map["franchiseKey"] = franchiseKey.take(120)
        if (trailerYoutubeId.isNotBlank()) map["trailerYoutubeId"] = trailerYoutubeId.take(32)
        return map
    }
}

@Keep
@IgnoreExtraProperties
data class SequelRelationDoc(
    @DocumentId val id: String = "",
    val parentMediaId: String = "",
    val sequelMediaId: String = "",
    val title: String = "",
    val sequelTo: String = "",
    val relationType: String = "sequel",
    val statusBadge: String = "Confirmed",
    val source: String = "AniList",
    val oldDate: String? = null,
    val releaseWindow: String = "TBA",
    val posterUrl: String = "",
    val category: String = RadarFilter.RELEASING_SOON.name,
    val addedToPlan: Boolean = false,
    val muted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toSequelAlertEntity(): SequelAlertEntity {
        val radarCat = runCatching { RadarFilter.valueOf(category) }.getOrDefault(RadarFilter.RELEASING_SOON)
        return SequelAlertEntity(
            id = id,
            linkedMediaId = parentMediaId,
            title = title,
            sequelTo = sequelTo,
            statusBadge = statusBadge,
            source = source,
            oldDate = oldDate?.takeIf { it.isNotBlank() },
            releaseWindow = releaseWindow,
            posterUrl = posterUrl,
            category = radarCat,
            isAddedToPlan = addedToPlan,
            isMuted = muted,
            sequelMediaId = sequelMediaId,
            relationType = relationType
        )
    }

    fun toCreateMap(): Map<String, Any> {
        val validRel = if (relationType in setOf("sequel", "new_season", "spin_off", "movie", "side_story")) relationType else "sequel"
        val validCat = if (category in setOf("RELEASING_SOON", "CONFIRMED", "JUST_ANNOUNCED", "OTT_DROPS")) category else "RELEASING_SOON"
        val map = mutableMapOf<String, Any>(
            "parentMediaId" to parentMediaId.ifBlank { "unknown" }.take(128),
            "sequelMediaId" to sequelMediaId.ifBlank { "seq_unknown" }.take(128),
            "title" to title.ifBlank { "Upcoming Sequel" }.take(200),
            "sequelTo" to sequelTo.ifBlank { "Tracked Title" }.take(200),
            "relationType" to validRel,
            "statusBadge" to statusBadge.ifBlank { "Confirmed" }.take(60),
            "source" to source.ifBlank { "TMDB" }.take(40),
            "releaseWindow" to releaseWindow.take(80),
            "category" to validCat,
            "addedToPlan" to addedToPlan,
            "muted" to muted,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!oldDate.isNullOrBlank()) map["oldDate"] = oldDate.take(40)
        if (posterUrl.isNotBlank()) map["posterUrl"] = posterUrl.take(600)
        return map
    }
}

@Keep
@IgnoreExtraProperties
data class SequelDateHistoryDoc(
    @DocumentId val id: String = "",
    val sequelId: String = "",
    val sequelTitle: String = "",
    val previousDate: String = "",
    val newDate: String = "",
    val source: String = "TMDB",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "sequelId" to sequelId.ifBlank { "unknown" }.take(128),
        "sequelTitle" to sequelTitle.ifBlank { "Sequel" }.take(200),
        "previousDate" to previousDate.ifBlank { "TBA" }.take(60),
        "newDate" to newDate.ifBlank { "TBA" }.take(60),
        "source" to source.ifBlank { "TMDB" }.take(40),
        "createdAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class EpisodeRecapCacheDoc(
    @DocumentId val id: String = "",
    val mediaId: String = "",
    val season: Int = 1,
    val episode: Int = 0,
    val bullets: List<String> = emptyList(),
    val spoilerGuardLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toResult(): EpisodeRecapResult = EpisodeRecapResult(
        mediaId = mediaId,
        season = season,
        episode = episode,
        bullets = bullets,
        fromCache = true,
        spoilerGuardLabel = spoilerGuardLabel.ifBlank { "Spoiler-safe through S${season}E${episode}" }
    )

    fun toCreateMap(): Map<String, Any> = mapOf(
        "mediaId" to mediaId.ifBlank { "unknown" }.take(128),
        "season" to season.coerceIn(0, 200),
        "episode" to episode.coerceIn(0, 5000),
        "bullets" to bullets.filter { it.isNotBlank() }.take(5),
        "spoilerGuardLabel" to spoilerGuardLabel.ifBlank { "Spoiler-safe recap" }.take(100),
        "createdAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class CustomCollectionDoc(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val mediaIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): CustomCollectionItem = CustomCollectionItem(
        id = id,
        name = name,
        description = description,
        mediaIds = mediaIds
    )

    fun toCreateMap(): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "name" to name.ifBlank { "My List" }.take(80),
            "mediaIds" to mediaIds.distinct().take(100),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (description.isNotBlank()) map["description"] = description.take(300)
        return map
    }
}

@Keep
@IgnoreExtraProperties
data class ArticleBookmarkDoc(
    @DocumentId val id: String = "",
    val title: String = "",
    val summary: String = "",
    val url: String = "",
    val imageUrl: String = "",
    val sourceName: String = "CinePulse",
    val category: String = "series",
    val relatedBadge: String = "",
    val relatedMediaId: String = "",
    val publishedAtText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toNewsArticleEntity(): NewsArticleEntity {
        val region = if (category == "anime") NewsRegionFilter.ANIME else NewsRegionFilter.ALL
        return NewsArticleEntity(
            id = id,
            relatedMediaId = relatedMediaId,
            relatedBadge = relatedBadge.ifBlank { "Saved Story" },
            sourceAndTime = if (publishedAtText.isNotBlank()) publishedAtText else sourceName,
            headline = title,
            summary = summary,
            imageUrl = imageUrl,
            tab = NewsTab.SAVED,
            regionFilter = region,
            isBookmarked = true,
            articleUrl = url,
            category = category,
            sourceName = sourceName
        )
    }

    fun toCreateMap(): Map<String, Any> {
        val validCat = if (category in setOf("movie", "series", "anime")) category else "series"
        val map = mutableMapOf<String, Any>(
            "title" to title.ifBlank { "Saved Article" }.take(300),
            "summary" to summary.take(2000),
            "url" to url.take(800),
            "sourceName" to sourceName.ifBlank { "CinePulse" }.take(80),
            "category" to validCat,
            "createdAt" to FieldValue.serverTimestamp()
        )
        if (imageUrl.isNotBlank()) map["imageUrl"] = imageUrl.take(800)
        if (relatedBadge.isNotBlank()) map["relatedBadge"] = relatedBadge.take(160)
        if (relatedMediaId.isNotBlank()) map["relatedMediaId"] = relatedMediaId.take(128)
        if (publishedAtText.isNotBlank()) map["publishedAtText"] = publishedAtText.take(60)
        return map
    }
}

@Keep
@IgnoreExtraProperties
data class UserNotificationDoc(
    @DocumentId val id: String = "",
    val type: String = "sequel_announced",
    val title: String = "",
    val body: String = "",
    val deepLinkMediaId: String? = null,
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toDomain(): UserNotificationItem {
        val formattedDate = createdAt?.toDate()?.let {
            SimpleDateFormat("MMM d, HH:mm", Locale.US).format(it)
        } ?: "Just now"
        return UserNotificationItem(
            id = id,
            type = type,
            title = title,
            body = body,
            deepLinkMediaId = deepLinkMediaId?.takeIf { it.isNotBlank() },
            read = read,
            createdAtText = formattedDate
        )
    }

    fun toCreateMap(): Map<String, Any> {
        val validType = if (type in setOf("sequel_announced", "release_date", "new_episode", "tracked_news", "ott_drop")) {
            type
        } else {
            "sequel_announced"
        }
        val map = mutableMapOf<String, Any>(
            "type" to validType,
            "title" to title.ifBlank { "CinePulse Alert" }.take(160),
            "body" to body.ifBlank { "Update for your watchlist." }.take(500),
            "read" to read,
            "createdAt" to FieldValue.serverTimestamp()
        )
        if (!deepLinkMediaId.isNullOrBlank()) map["deepLinkMediaId"] = deepLinkMediaId.take(128)
        return map
    }
}
