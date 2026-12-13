package com.example.data.io

import android.util.Xml
import com.example.data.cloud.LibraryItemDoc
import com.example.data.model.MediaItemEntity
import com.example.data.model.MediaType
import com.example.data.model.WatchStatus
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.util.Locale

object WatchlistImportExport {

    fun exportToJson(items: List<MediaItemEntity>): String {
        val root = JSONObject()
        root.put("app", "CinePulse")
        root.put("version", 1)
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("externalId", item.externalId)
                    put("source", item.source)
                    put("title", item.title)
                    put("mediaType", item.mediaType.name)
                    put("watchStatus", item.watchStatus.name)
                    put("platform", item.platform)
                    put("currentSeason", item.currentSeason)
                    put("currentEpisode", item.currentEpisode)
                    put("totalEpisodes", item.totalEpisodes)
                    put("userRating", item.userRating)
                    put("rewatchCount", item.rewatchCount)
                    put("notes", item.personalNotes)
                }
            )
        }
        root.put("items", arr)
        return root.toString(2)
    }

    fun exportToCsv(items: List<MediaItemEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("Title,Type,Status,Season,Episode,TotalEpisodes,Rating,Rewatches,Platform,Notes")
        items.forEach { item ->
            fun esc(s: String) = "\"${s.replace("\"", "\"\"")}\""
            sb.appendLine(
                listOf(
                    esc(item.title),
                    item.mediaType.name,
                    item.watchStatus.name,
                    item.currentSeason.toString(),
                    item.currentEpisode.toString(),
                    item.totalEpisodes.toString(),
                    item.userRating.toString(),
                    item.rewatchCount.toString(),
                    esc(item.platform),
                    esc(item.personalNotes)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    /**
     * Parses MyAnimeList XML, AniList/CinePulse JSON, IMDb CSV, Letterboxd CSV, or CinePulse CSV.
     */
    fun parseImportPayload(rawContent: String): List<LibraryItemDoc> {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) return emptyList()
        return when {
            trimmed.startsWith("<") -> parseMalXml(trimmed)
            trimmed.startsWith("{") || trimmed.startsWith("[") -> parseJsonImport(trimmed)
            trimmed.contains(",") -> parseCsvImport(trimmed)
            else -> emptyList()
        }
    }

    private fun parseCsvImport(csv: String): List<LibraryItemDoc> {
        val lines = csv.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.size < 2) return emptyList()

        val headers = splitCsvLine(lines.first()).map { it.trim().lowercase(Locale.US) }
        val isImdb = headers.any { it == "const" || it == "title type" || it == "imdb rating" }
        val isLetterboxd = headers.any { it == "letterboxd uri" || (it == "name" && headers.contains("year")) }

        val titleIdx = headers.indexOfFirst { it == "title" || it == "name" }
        if (titleIdx < 0) return emptyList()

        val yearIdx = headers.indexOfFirst { it == "year" }
        val typeIdx = headers.indexOfFirst { it == "title type" || it == "type" }
        val ratingIdx = headers.indexOfFirst { it == "your rating" || it == "rating" }
        val statusIdx = headers.indexOfFirst { it == "status" }
        val idIdx = headers.indexOfFirst { it == "const" || it == "letterboxd uri" }
        val notesIdx = headers.indexOfFirst { it == "notes" }

        val results = mutableListOf<LibraryItemDoc>()
        for (i in 1 until minOf(lines.size, 101)) {
            val cols = splitCsvLine(lines[i])
            val title = cols.getOrNull(titleIdx)?.trim().orEmpty()
            if (title.isBlank()) continue

            val rawType = cols.getOrNull(typeIdx)?.trim()?.lowercase(Locale.US).orEmpty()
            val mediaType = when {
                rawType.contains("anime") -> MediaType.ANIME
                rawType.contains("series") || rawType.contains("tv") || rawType.contains("mini") -> MediaType.SERIES
                else -> MediaType.MOVIE
            }

            val rawRating = cols.getOrNull(ratingIdx)?.trim()?.toDoubleOrNull() ?: 0.0
            // Letterboxd uses 0.5..5.0 scale; normalize to 1..10
            val rating = if (isLetterboxd && rawRating in 0.5..5.0) {
                (rawRating * 2.0).toInt().coerceIn(0, 10)
            } else {
                rawRating.toInt().coerceIn(0, 10)
            }

            val rawStatus = cols.getOrNull(statusIdx)?.trim().orEmpty()
            val watchStatus = when {
                rawStatus.isNotBlank() -> mapStatus(rawStatus)
                rating > 0 -> WatchStatus.COMPLETED.name
                else -> WatchStatus.PLAN_TO_WATCH.name
            }

            val year = cols.getOrNull(yearIdx)?.trim().orEmpty().take(12)
            val extId = cols.getOrNull(idIdx)?.trim()?.substringAfterLast("/")?.ifBlank { null }
                ?: "csv_${i}_${title.hashCode()}"
            val originLabel = when {
                isImdb -> "Imported from IMDb"
                isLetterboxd -> "Imported from Letterboxd"
                else -> "Imported CSV"
            }

            results.add(
                LibraryItemDoc(
                    externalId = extId.take(64),
                    source = "seed",
                    title = title.take(200),
                    mediaType = mediaType.name,
                    watchStatus = watchStatus,
                    platform = "Streaming",
                    currentSeason = 1,
                    currentEpisode = if (watchStatus == WatchStatus.COMPLETED.name) 1 else 0,
                    totalEpisodes = if (mediaType == MediaType.MOVIE) 1 else 10,
                    totalSeasons = 1,
                    episodeDurationMinutes = if (mediaType == MediaType.MOVIE) 120 else 45,
                    rating = rating,
                    communityRating = 0.0,
                    rewatchCount = 0,
                    notes = cols.getOrNull(notesIdx)?.trim().orEmpty().take(2000),
                    yearsText = year.ifBlank { "Imported" },
                    subtitleInfo = originLabel,
                    synopsis = "$originLabel into CinePulse.",
                    franchiseKey = title.substringBefore(":").lowercase(Locale.US).trim(),
                    trackSequels = true
                )
            )
        }
        return results
    }

    private fun splitCsvLine(line: String): List<String> {
        val cols = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var idx = 0
        while (idx < line.length) {
            val c = line[idx]
            when {
                c == '"' -> {
                    if (inQuotes && idx + 1 < line.length && line[idx + 1] == '"') {
                        current.append('"')
                        idx++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    cols.add(current.toString())
                    current.clear()
                }
                else -> current.append(c)
            }
            idx++
        }
        cols.add(current.toString())
        return cols
    }

    private fun parseMalXml(xml: String): List<LibraryItemDoc> {
        val results = mutableListOf<LibraryItemDoc>()
        try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xml))

            var inAnime = false
            var tag = ""
            var malId = ""
            var title = ""
            var totalEp = 12
            var watchedEp = 0
            var score = 0
            var status = "PLAN_TO_WATCH"

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT && results.size < 100) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val name = parser.name.lowercase(Locale.US)
                        if (name == "anime") {
                            inAnime = true
                            malId = ""
                            title = ""
                            totalEp = 12
                            watchedEp = 0
                            score = 0
                            status = "PLAN_TO_WATCH"
                        } else if (inAnime) {
                            tag = name
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inAnime) {
                            val text = parser.text.orEmpty().trim()
                            when (tag) {
                                "series_animedb_id" -> if (text.isNotEmpty()) malId = text
                                "series_title" -> if (text.isNotEmpty()) title += text
                                "series_episodes" -> totalEp = text.toIntOrNull()?.coerceAtLeast(1) ?: 12
                                "my_watched_episodes" -> watchedEp = text.toIntOrNull()?.coerceAtLeast(0) ?: 0
                                "my_score" -> score = text.toIntOrNull()?.coerceIn(0, 10) ?: 0
                                "my_status" -> status = mapStatus(text)
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val name = parser.name.lowercase(Locale.US)
                        if (name == "anime") {
                            inAnime = false
                            if (title.isNotBlank()) {
                                results.add(
                                    LibraryItemDoc(
                                        externalId = malId.ifBlank { "mal_${results.size + 1}" },
                                        source = "anilist",
                                        title = title.take(200),
                                        mediaType = MediaType.ANIME.name,
                                        watchStatus = status,
                                        platform = "Crunchyroll",
                                        currentSeason = 1,
                                        currentEpisode = watchedEp,
                                        totalEpisodes = totalEp,
                                        totalSeasons = 1,
                                        episodeDurationMinutes = 24,
                                        rating = score,
                                        communityRating = 0.0,
                                        rewatchCount = 0,
                                        subtitleInfo = "Imported from MAL XML",
                                        synopsis = "Imported from MyAnimeList export.",
                                        franchiseKey = title.substringBefore(":").lowercase(Locale.US).trim(),
                                        trackSequels = true
                                    )
                                )
                            }
                        }
                        tag = ""
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) {
        }
        return results
    }

    private fun parseJsonImport(jsonText: String): List<LibraryItemDoc> {
        val results = mutableListOf<LibraryItemDoc>()
        try {
            val array = if (jsonText.startsWith("[")) {
                JSONArray(jsonText)
            } else {
                val obj = JSONObject(jsonText)
                obj.optJSONArray("items")
                    ?: obj.optJSONArray("lists")
                    ?: obj.optJSONArray("entries")
                    ?: JSONArray()
            }
            for (i in 0 until minOf(array.length(), 100)) {
                val item = array.optJSONObject(i) ?: continue
                val title = item.optString("title")
                    .ifBlank { item.optJSONObject("media")?.optJSONObject("title")?.optString("romaji").orEmpty() }
                if (title.isBlank()) continue

                val typeRaw = item.optString("mediaType").ifBlank { "ANIME" }.uppercase(Locale.US)
                val validType = if (typeRaw in setOf("SERIES", "ANIME", "MOVIE")) typeRaw else "ANIME"
                val status = mapStatus(item.optString("watchStatus").ifBlank { item.optString("status") })
                val progress = item.optInt("currentEpisode", item.optInt("progress", 0)).coerceAtLeast(0)
                val total = item.optInt("totalEpisodes", if (validType == "MOVIE") 1 else 12).coerceAtLeast(1)
                val rating = item.optInt("userRating", item.optInt("score", 0)).coerceIn(0, 10)
                val extId = item.optString("externalId").ifBlank { item.optString("id").ifBlank { "imp_$i" } }

                results.add(
                    LibraryItemDoc(
                        externalId = extId.take(64),
                        source = item.optString("source").takeIf { it in setOf("tmdb_movie", "tmdb_tv", "anilist", "seed") } ?: "seed",
                        title = title.take(200),
                        mediaType = validType,
                        watchStatus = status,
                        platform = item.optString("platform").ifBlank { "Imported" }.take(100),
                        currentSeason = item.optInt("currentSeason", 1).coerceIn(0, 200),
                        currentEpisode = progress,
                        totalEpisodes = total,
                        totalSeasons = 1,
                        episodeDurationMinutes = if (validType == "MOVIE") 120 else 24,
                        rating = rating,
                        communityRating = 0.0,
                        rewatchCount = item.optInt("rewatchCount", 0).coerceIn(0, 500),
                        notes = item.optString("notes").take(2000),
                        subtitleInfo = "Imported JSON",
                        synopsis = "Imported into CinePulse watchlist.",
                        franchiseKey = title.substringBefore(":").lowercase(Locale.US).trim(),
                        trackSequels = true
                    )
                )
            }
        } catch (_: Exception) {
        }
        return results
    }

    private fun mapStatus(raw: String): String {
        val norm = raw.trim().lowercase(Locale.US)
        return when {
            norm.contains("watch") || norm.contains("current") -> WatchStatus.WATCHING.name
            norm.contains("complet") -> WatchStatus.COMPLETED.name
            norm.contains("hold") || norm.contains("paus") -> WatchStatus.ON_HOLD.name
            norm.contains("drop") -> WatchStatus.DROPPED.name
            else -> WatchStatus.PLAN_TO_WATCH.name
        }
    }
}
