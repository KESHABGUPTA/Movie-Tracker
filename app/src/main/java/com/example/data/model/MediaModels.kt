package com.example.data.model

enum class MediaType(val label: String) {
    SERIES("Web Series"),
    ANIME("Anime"),
    MOVIE("Movies")
}

enum class WatchStatus(val label: String, val shortLabel: String) {
    WATCHING("Watching", "Watching"),
    COMPLETED("Completed", "Done"),
    PLAN_TO_WATCH("Plan to Watch", "+ Plan"),
    ON_HOLD("On Hold", "On Hold"),
    DROPPED("Dropped", "Dropped")
}

enum class MoodFilter(val label: String) {
    UNDER_30M("Under 30m"),
    BINGE_SERIES("Binge Series"),
    WEEKEND_MOVIE("Weekend Movie")
}

enum class RadarFilter(val label: String) {
    RELEASING_SOON("Releasing Soon"),
    CONFIRMED("Confirmed"),
    JUST_ANNOUNCED("Just Announced"),
    OTT_DROPS("OTT Drops")
}

enum class NewsTab(val label: String) {
    FOR_YOU("For You"),
    LAUNCHES("Launches"),
    TRAILERS("Trailers"),
    SAVED("Saved")
}

enum class NewsRegionFilter(val label: String) {
    ALL("All"),
    ANIME("Anime"),
    INDIAN_REGIONAL("Indian / Regional"),
    K_DRAMA("K-Drama")
}

data class MediaItemEntity(
    val id: String,
    val title: String,
    val posterUrl: String,
    val backdropUrl: String,
    val mediaType: MediaType,
    val watchStatus: WatchStatus,
    val platform: String,
    val currentSeason: Int,
    val currentEpisode: Int,
    val totalEpisodes: Int,
    val episodeDurationMinutes: Int,
    val nextAirCountdown: String,
    val airingTodayTitle: String?,
    val airingTodaySubtitle: String?,
    val airingTodayCountdown: String?,
    val yearsText: String,
    val communityRating: Double,
    val userRating: Int,
    val studioAndCast: String,
    val subtitleInfo: String,
    val radarEnabled: Boolean,
    val personalNotes: String,
    val moodTag: MoodFilter,
    val synopsis: String,
    val externalId: String = id,
    val source: String = "seed",
    val totalSeasons: Int = 1,
    val rewatchCount: Int = 0,
    val franchiseKey: String = "",
    val customTags: List<String> = emptyList(),
    val trailerYoutubeId: String = "",
    val streamingProviders: List<String> = emptyList()
) {
    fun formattedEpisodeTag(): String =
        if (mediaType == MediaType.SERIES) {
            "S${currentSeason.toString().padStart(2, '0')}E${currentEpisode.toString().padStart(2, '0')}"
        } else if (mediaType == MediaType.ANIME) {
            "Ep $currentEpisode/${if (totalEpisodes > 0) totalEpisodes else "?"}"
        } else {
            if (watchStatus == WatchStatus.COMPLETED) {
                if (rewatchCount > 0) "Watched ×${rewatchCount + 1}" else "Watched"
            } else {
                "${episodeDurationMinutes}m"
            }
        }

    fun formattedDetailProgress(): String =
        if (mediaType == MediaType.SERIES) {
            "S${currentSeason.toString().padStart(2, '0')}E${currentEpisode.toString().padStart(2, '0')} / ${if (totalEpisodes > 0) totalEpisodes else "?"}"
        } else if (mediaType == MediaType.ANIME) {
            "Ep $currentEpisode / ${if (totalEpisodes > 0) totalEpisodes else "?"}"
        } else {
            if (watchStatus == WatchStatus.COMPLETED) {
                "Feature Film · Completed${if (rewatchCount > 0) " (×${rewatchCount + 1})" else ""}"
            } else {
                "Feature Film · ${episodeDurationMinutes}m"
            }
        }

    fun progressFraction(): Float =
        if (totalEpisodes > 0) (currentEpisode.toFloat() / totalEpisodes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class EpisodeEntity(
    val id: String,
    val mediaId: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val code: String,
    val title: String,
    val tag: String,
    val durationOrCountdown: String,
    val stillUrl: String,
    val isWatched: Boolean,
    val isSpoilerProtected: Boolean
)

data class SequelAlertEntity(
    val id: String,
    val linkedMediaId: String,
    val title: String,
    val sequelTo: String,
    val statusBadge: String,
    val source: String,
    val oldDate: String?,
    val releaseWindow: String,
    val posterUrl: String,
    val category: RadarFilter,
    val isAddedToPlan: Boolean,
    val isMuted: Boolean,
    val sequelMediaId: String = id,
    val relationType: String = "sequel"
)

data class NewsArticleEntity(
    val id: String,
    val relatedMediaId: String,
    val relatedBadge: String,
    val sourceAndTime: String,
    val headline: String,
    val summary: String,
    val imageUrl: String,
    val tab: NewsTab,
    val regionFilter: NewsRegionFilter,
    val isBookmarked: Boolean,
    val articleUrl: String = "",
    val category: String = "series",
    val sourceName: String = "CinePulse"
)

data class CalendarReleaseEntity(
    val id: String,
    val mediaId: String,
    val dayLabel: String,
    val titleLabel: String,
    val isHighlightAmber: Boolean,
    val inWatchlist: Boolean
)

data class CustomCollectionItem(
    val id: String,
    val name: String,
    val description: String,
    val mediaIds: List<String>
)

data class UserNotificationItem(
    val id: String,
    val type: String,
    val title: String,
    val body: String,
    val deepLinkMediaId: String?,
    val read: Boolean,
    val createdAtText: String
)
