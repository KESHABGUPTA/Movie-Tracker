package com.example.data.util

import com.example.data.model.MediaItemEntity
import com.example.data.model.MediaType
import com.example.data.model.MoodFilter
import com.example.data.model.WatchStatus
import java.util.Locale

data class TonightRecommendation(
    val media: MediaItemEntity,
    val reason: String
)

object TonightPicker {
    fun pick(
        library: List<MediaItemEntity>,
        mood: MoodFilter?,
        preferredPlatforms: List<String>,
        preferredId: String? = null
    ): TonightRecommendation? {
        if (library.isEmpty()) return null

        val explicit = preferredId?.let { id -> library.firstOrNull { it.id == id } }
        val chosen = if (explicit != null && (mood == null || explicit.moodTag == mood)) {
            explicit
        } else {
            val pool = library.filter { it.watchStatus == WatchStatus.WATCHING || it.watchStatus == WatchStatus.PLAN_TO_WATCH }
                .ifEmpty { library }

            val moodFiltered = if (mood != null) {
                pool.filter { matchesMood(it, mood) }.ifEmpty { pool }
            } else {
                pool
            }

            moodFiltered.maxByOrNull { score(it, mood, preferredPlatforms) } ?: library.first()
        }

        val platformBonus = preferredPlatforms.any { chosen.platform.contains(it, ignoreCase = true) }
        val durationPart = if (chosen.mediaType == MediaType.MOVIE) {
            "${chosen.episodeDurationMinutes}m film"
        } else {
            "${chosen.episodeDurationMinutes}m/ep"
        }
        val ratingPart = if (chosen.communityRating > 0) {
            String.format(Locale.US, "%.1f ★", chosen.communityRating)
        } else {
            chosen.mediaType.label
        }
        val platformPart = if (platformBonus) "On your ${chosen.platform}" else chosen.platform

        return TonightRecommendation(
            media = chosen,
            reason = "$durationPart · $platformPart · $ratingPart"
        )
    }

    private fun matchesMood(item: MediaItemEntity, mood: MoodFilter): Boolean = when (mood) {
        MoodFilter.UNDER_30M -> item.episodeDurationMinutes <= 30 && item.mediaType != MediaType.MOVIE
        MoodFilter.BINGE_SERIES -> item.mediaType == MediaType.SERIES || item.mediaType == MediaType.ANIME
        MoodFilter.WEEKEND_MOVIE -> item.mediaType == MediaType.MOVIE
    }

    private fun score(
        item: MediaItemEntity,
        mood: MoodFilter?,
        preferredPlatforms: List<String>
    ): Double {
        var pts = item.communityRating
        if (item.watchStatus == WatchStatus.WATCHING) pts += 2.5
        if (item.watchStatus == WatchStatus.PLAN_TO_WATCH) pts += 1.5
        if (mood != null && matchesMood(item, mood)) pts += 4.0
        if (preferredPlatforms.any { item.platform.contains(it, ignoreCase = true) }) pts += 2.0
        return pts
    }
}
