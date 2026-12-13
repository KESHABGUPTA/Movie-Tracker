package com.example.data

import com.example.data.model.CalendarReleaseEntity
import com.example.data.model.EpisodeEntity
import com.example.data.model.MediaItemEntity
import com.example.data.model.MediaType
import com.example.data.model.MoodFilter
import com.example.data.model.NewsArticleEntity
import com.example.data.model.NewsRegionFilter
import com.example.data.model.NewsTab
import com.example.data.model.RadarFilter
import com.example.data.model.SequelAlertEntity
import com.example.data.model.WatchStatus

object SeedData {
    const val POSTER_SEVERANCE =
        "https://lh3.googleusercontent.com/aida/ALJJyrA6Y4qdqawwpMeVeMEEgUvr3CiytxrtfbL_s_1MQcZUFnsJx5hsWUVIjJxYpX0NE_-TptHAJE7dyZ1YQBbaqTgHHJjldtGPnDcgVL1rQopzRixQBN-WRDjEr6rusEe58HRZd3LWfA2Uj4__SLaiD71r4QKkOQSt5v7W28Qv_2fhComwirnKKEmsqTNWE9KjID7dx8mBUxlVlKGM0NTlucvLusbE803Z7B9eRt5SHuqypfAfWFW1liw7t3B8"
    const val POSTER_SOLO_LEVELING =
        "https://lh3.googleusercontent.com/aida/ALJJyrDYGg8z0gd6CxhH-KT1DOLgfKYK-vK6b9MX2en3Th3tX_3TTHOMF72M5G1pI5ocsohCDhbGHHtxlkl25p8mayPexi_366rMjomyr-0aLJ64JxnCY0moIaHYqXH6H3YeiSW8t3tFu5S35uBxYa6y84kplKAdIwnBnIXNE583AU_UeW-omLmcY6f97s_DVAGJRoEtXiP7MAsS7GRz0U6PZMxo_-cqiKE06LVtvC7j5-_idDPC5XIr7nXWbVKh_Ys_9w"
    const val POSTER_SPIDERVERSE =
        "https://lh3.googleusercontent.com/aida/ALJJyrBQcO_hPm6VA8HkUbr8S1NvY5o0-dLln4wrvGqm00O6cFjOdlF2nHZsDUg0qPkPj4I9vsbEBIzbCthgsctTA3c0IUPWnQ3alNJaKk3xKdj-CWrpzBQPQGC7Ukrok4LSwg2WTULfRtfj5Zpoa3Xyf0TvxODWBCoWnXPDZui2rvDYoX0UxxKdIhAOMp9SL-FvbIpNSQgJAFoQa3YAPG8IqgveeaFv09uGR7QWUz4ENtGQOi2mJsR9cAw1I56itQ"
    const val POSTER_DUNE_MESSIAH =
        "https://lh3.googleusercontent.com/aida/ALJJyrANSUKsNKF-ajTsyzebrwVf1Ck1zszu5f-XzTvbB_bEUy0J4FcIptqgIufiVWcwCJkrdDj5QfF1YVWsdz3AYCoLjAyFeBj-q6frQWqoQ7STKV-1GZMM_o4pWIwGPWgawbdE_GZgPdJ36_lMrkvO1ECbJGoegxejJDqJpYdVGSz6VtZnvPh6HN-FLAVp07i-lIo69enB6LxmKuHFQklaEXN73CqYRo6i74fvcFtukkNGqhROeGBgY1tDeBv7wrq8"
    const val POSTER_FRIEREN =
        "https://lh3.googleusercontent.com/aida/ALJJyrDEBbiXyc-857G1ospKe9N-7ttDY9fSsETGN8fVmEoYtVzLLBvmR2awmuvu6OaLioAnS8MAJBk7rimwPui0JbEf7mo0EURoBhu7gpkb3Pomox-DVRuHm9Z1cg2ii_s_xfcfRPyiQeVpHhYRoFrhJcwLf-sKZ8SyKfj2nS1bAe3GLOkXYoHjcFBObbvd0i8nkqtxlrU4x95ckE4-GWucI1ZHvkHWdpOtLKoQdButCTRcod9jZjtNQbuiRA"
    const val NEWS_THUMB_1 =
        "https://lh3.googleusercontent.com/aida/ALJJyrCSwGZaMjoPh0rtboeXpQ6wHM5e5VJG_zs14w7yzbV0PUk-dsN_lw9EGyygZlX0iilbU6jFAyHLGGCdxwgk6m6jJhW1OTLWBp4AT-CpBvZ9IE1MW6bj4LrrEHOyl8xH5GesAzi4_hxWUeq7nGr3E-npUI4ekXqPJOejkJRCF0dLfQ_v3VGlXAeLH1O1StxRQh_mJAB7bN-HAMRDqMkUTTJX3Q5lfphaDhGWaXodJTw5ARKiU6B-Gw"

    val mediaItems = listOf(
        MediaItemEntity(
            id = "severance",
            title = "Severance",
            posterUrl = POSTER_SEVERANCE,
            backdropUrl = NEWS_THUMB_1,
            mediaType = MediaType.SERIES,
            watchStatus = WatchStatus.WATCHING,
            platform = "Apple TV+",
            currentSeason = 2,
            currentEpisode = 8,
            totalEpisodes = 10,
            episodeDurationMinutes = 47,
            nextAirCountdown = "Next in 2d 14h",
            airingTodayTitle = null,
            airingTodaySubtitle = null,
            airingTodayCountdown = null,
            yearsText = "2022–Present",
            communityRating = 8.7,
            userRating = 9,
            studioAndCast = "Ben Stiller · Adam Scott",
            subtitleInfo = "Returning Series · Apple TV+",
            radarEnabled = true,
            personalNotes = "Rewatch S01E09 before watching the Season 2 finale.",
            moodTag = MoodFilter.BINGE_SERIES,
            synopsis = "Mark leads a team of office workers whose memories have been surgically divided between their work and personal lives."
        ),
        MediaItemEntity(
            id = "solo_leveling",
            title = "Solo Leveling",
            posterUrl = POSTER_SOLO_LEVELING,
            backdropUrl = POSTER_SOLO_LEVELING,
            mediaType = MediaType.ANIME,
            watchStatus = WatchStatus.WATCHING,
            platform = "Crunchyroll",
            currentSeason = 2,
            currentEpisode = 10,
            totalEpisodes = 13,
            episodeDurationMinutes = 24,
            nextAirCountdown = "Next in 4h 20m",
            airingTodayTitle = "Solo Leveling: Arise · Ep 11",
            airingTodaySubtitle = "Crunchyroll Simulcast",
            airingTodayCountdown = "In 4h 20m",
            yearsText = "2024–Present",
            communityRating = 8.7,
            userRating = 9,
            studioAndCast = "A-1 Pictures · Taito Ban",
            subtitleInfo = "Simulcast Anime · Crunchyroll",
            radarEnabled = true,
            personalNotes = "Jeju Island arc animation peak — check episode 11 simulcast tonight.",
            moodTag = MoodFilter.UNDER_30M,
            synopsis = "In a world where hunters battle deadly monsters, E-rank Sung Jinwoo awakens an unprecedented leveling system."
        ),
        MediaItemEntity(
            id = "spider_verse",
            title = "Across the Spider-Verse",
            posterUrl = POSTER_SPIDERVERSE,
            backdropUrl = POSTER_SPIDERVERSE,
            mediaType = MediaType.MOVIE,
            watchStatus = WatchStatus.PLAN_TO_WATCH,
            platform = "Netflix",
            currentSeason = 1,
            currentEpisode = 0,
            totalEpisodes = 1,
            episodeDurationMinutes = 140,
            nextAirCountdown = "OTT Fri 18",
            airingTodayTitle = null,
            airingTodaySubtitle = null,
            airingTodayCountdown = null,
            yearsText = "2023",
            communityRating = 8.9,
            userRating = 0,
            studioAndCast = "Sony Animation · Shameik Moore",
            subtitleInfo = "Feature Film · Netflix",
            radarEnabled = true,
            personalNotes = "Queue on OLED TV with HDR enabled for the weekend watch.",
            moodTag = MoodFilter.WEEKEND_MOVIE,
            synopsis = "Miles Morales catapults across the Multiverse, encountering a team of Spider-People charged with protecting its existence."
        ),
        MediaItemEntity(
            id = "dune_messiah",
            title = "Dune: Messiah",
            posterUrl = POSTER_DUNE_MESSIAH,
            backdropUrl = NEWS_THUMB_1,
            mediaType = MediaType.MOVIE,
            watchStatus = WatchStatus.PLAN_TO_WATCH,
            platform = "Theaters / Max",
            currentSeason = 1,
            currentEpisode = 0,
            totalEpisodes = 1,
            episodeDurationMinutes = 165,
            nextAirCountdown = "Mar 2027",
            airingTodayTitle = null,
            airingTodaySubtitle = null,
            airingTodayCountdown = null,
            yearsText = "2027",
            communityRating = 9.1,
            userRating = 0,
            studioAndCast = "Denis Villeneuve · Timothée Chalamet",
            subtitleInfo = "In Production · Legendary",
            radarEnabled = true,
            personalNotes = "Direct sequel to Dune: Part Two. Track IMAX release dates.",
            moodTag = MoodFilter.WEEKEND_MOVIE,
            synopsis = "Twelve years into his reign as Emperor, Paul Muad'Dib Atreides confronts conspiracies across the Imperium."
        ),
        MediaItemEntity(
            id = "frieren_s2",
            title = "Frieren: Season 2",
            posterUrl = POSTER_FRIEREN,
            backdropUrl = POSTER_FRIEREN,
            mediaType = MediaType.ANIME,
            watchStatus = WatchStatus.COMPLETED,
            platform = "Crunchyroll",
            currentSeason = 1,
            currentEpisode = 28,
            totalEpisodes = 28,
            episodeDurationMinutes = 24,
            nextAirCountdown = "In 34d 11h",
            airingTodayTitle = null,
            airingTodaySubtitle = null,
            airingTodayCountdown = null,
            yearsText = "2023–2026",
            communityRating = 9.3,
            userRating = 10,
            studioAndCast = "Madhouse · Atsumi Tanezaki",
            subtitleInfo = "Returning Anime · Madhouse",
            radarEnabled = true,
            personalNotes = "Adapting Golden Land & Northern Plateau arcs next season.",
            moodTag = MoodFilter.UNDER_30M,
            synopsis = "After the Hero Party's decade-long quest, elven mage Frieren embarks on a new journey to understand humanity."
        ),
        MediaItemEntity(
            id = "arcane_s2",
            title = "Arcane",
            posterUrl = POSTER_SPIDERVERSE,
            backdropUrl = NEWS_THUMB_1,
            mediaType = MediaType.SERIES,
            watchStatus = WatchStatus.COMPLETED,
            platform = "Netflix",
            currentSeason = 2,
            currentEpisode = 9,
            totalEpisodes = 9,
            episodeDurationMinutes = 42,
            nextAirCountdown = "Completed",
            airingTodayTitle = null,
            airingTodaySubtitle = null,
            airingTodayCountdown = null,
            yearsText = "2021–2024",
            communityRating = 9.0,
            userRating = 9,
            studioAndCast = "Fortiche · Hailee Steinfeld",
            subtitleInfo = "Completed Series · Netflix",
            radarEnabled = false,
            personalNotes = "Incredible visual direction in Act 3.",
            moodTag = MoodFilter.BINGE_SERIES,
            synopsis = "Amid the stark discord of twin cities Piltover and Zaun, two sisters fight on rival sides of a war."
        )
    )

    val episodes = listOf(
        // Severance Season 2
        EpisodeEntity("sev_s2_e7", "severance", 2, 7, "E07", "Chikhai Bardo", "Canon", "50m", NEWS_THUMB_1, isWatched = true, isSpoilerProtected = false),
        EpisodeEntity("sev_s2_e8", "severance", 2, 8, "E08", "Sweet Vitriol", "Canon", "47m", NEWS_THUMB_1, isWatched = true, isSpoilerProtected = false),
        EpisodeEntity("sev_s2_e9", "severance", 2, 9, "E09", "The After Hours", "Mixed", "2d 14h", NEWS_THUMB_1, isWatched = false, isSpoilerProtected = true),
        EpisodeEntity("sev_s2_e10", "severance", 2, 10, "E10", "Cold Harbor", "Canon", "9d 14h", NEWS_THUMB_1, isWatched = false, isSpoilerProtected = true),
        // Severance Season 1
        EpisodeEntity("sev_s1_e8", "severance", 1, 8, "E08", "What's for Dinner?", "Canon", "48m", NEWS_THUMB_1, isWatched = true, isSpoilerProtected = false),
        EpisodeEntity("sev_s1_e9", "severance", 1, 9, "E09", "The We We Are", "Canon", "40m", NEWS_THUMB_1, isWatched = true, isSpoilerProtected = false),
        // Solo Leveling Season 2
        EpisodeEntity("solo_s2_e8", "solo_leveling", 2, 8, "E08", "Recap: Arise Chronicles", "Filler", "24m", POSTER_SOLO_LEVELING, isWatched = true, isSpoilerProtected = false),
        EpisodeEntity("solo_s2_e9", "solo_leveling", 2, 9, "E09", "It Was All Worth It", "Canon", "24m", POSTER_SOLO_LEVELING, isWatched = true, isSpoilerProtected = false),
        EpisodeEntity("solo_s2_e10", "solo_leveling", 2, 10, "E10", "We Need a Hero", "Canon", "24m", POSTER_SOLO_LEVELING, isWatched = true, isSpoilerProtected = false),
        EpisodeEntity("solo_s2_e11", "solo_leveling", 2, 11, "E11", "It's Going to Get Even More Intense", "Canon", "4h 20m", POSTER_SOLO_LEVELING, isWatched = false, isSpoilerProtected = true),
        // Frieren
        EpisodeEntity("fri_s1_e27", "frieren_s2", 1, 27, "E27", "An Era of Humans", "Canon", "24m", POSTER_FRIEREN, isWatched = true, isSpoilerProtected = false),
        EpisodeEntity("fri_s1_e28", "frieren_s2", 1, 28, "E28", "It Would Be Embarrassing When We Met Again", "Canon", "24m", POSTER_FRIEREN, isWatched = true, isSpoilerProtected = false)
    )

    val sequelAlerts = listOf(
        SequelAlertEntity(
            id = "radar_dune",
            linkedMediaId = "dune_messiah",
            title = "Dune: Messiah",
            sequelTo = "Sequel to: Dune: Part Two",
            statusBadge = "Delayed",
            source = "TMDB",
            oldDate = "Dec 2026",
            releaseWindow = "Mar 2027",
            posterUrl = POSTER_DUNE_MESSIAH,
            category = RadarFilter.CONFIRMED,
            isAddedToPlan = false,
            isMuted = false,
            relationType = "movie"
        ),
        SequelAlertEntity(
            id = "radar_frieren",
            linkedMediaId = "frieren_s2",
            title = "Frieren: Season 2",
            sequelTo = "Sequel to: Frieren",
            statusBadge = "Trailer Out",
            source = "AniList",
            oldDate = null,
            releaseWindow = "In 34d 11h",
            posterUrl = POSTER_FRIEREN,
            category = RadarFilter.RELEASING_SOON,
            isAddedToPlan = false,
            isMuted = false,
            relationType = "new_season"
        ),
        SequelAlertEntity(
            id = "radar_spiderverse",
            linkedMediaId = "spider_verse",
            title = "Beyond the Spider-Verse",
            sequelTo = "Sequel to: Across the Spider-Verse",
            statusBadge = "Confirmed",
            source = "TMDB",
            oldDate = null,
            releaseWindow = "Summer 2027",
            posterUrl = POSTER_SPIDERVERSE,
            category = RadarFilter.JUST_ANNOUNCED,
            isAddedToPlan = true,
            isMuted = false,
            relationType = "movie"
        ),
        SequelAlertEntity(
            id = "radar_ott_spiderverse",
            linkedMediaId = "spider_verse",
            title = "Across the Spider-Verse (4K HDR)",
            sequelTo = "Theatrical-to-OTT Drop · Netflix",
            statusBadge = "OTT Drop",
            source = "TMDB",
            oldDate = "Theaters",
            releaseWindow = "Netflix Fri 18",
            posterUrl = POSTER_SPIDERVERSE,
            category = RadarFilter.OTT_DROPS,
            isAddedToPlan = true,
            isMuted = false,
            relationType = "movie"
        )
    )

    val newsArticles = listOf(
        NewsArticleEntity(
            id = "news_frieren",
            relatedMediaId = "frieren_s2",
            relatedBadge = "Related to: Frieren S2",
            sourceAndTime = "ANN · 2h",
            headline = "Madhouse Unveils Teaser Trailer for Frieren Season 2",
            summary = "Madhouse confirmed that Frieren Season 2 will adapt the Golden Land and Northern Plateau arcs, with simulcast streaming locked for Crunchyroll and Netflix.",
            imageUrl = POSTER_FRIEREN,
            tab = NewsTab.FOR_YOU,
            regionFilter = NewsRegionFilter.ANIME,
            isBookmarked = false
        ),
        NewsArticleEntity(
            id = "news_dune",
            relatedMediaId = "dune_messiah",
            relatedBadge = "Related to: Dune: Part Two Sequel",
            sourceAndTime = "Variety · 5h",
            headline = "Dune: Messiah Enters Principal Photography With Returning Cast",
            summary = "Denis Villeneuve begins filming the third installment of the Dune saga across Budapest and Jordan, targeting an IMAX-exclusive theatrical window in March 2027.",
            imageUrl = NEWS_THUMB_1,
            tab = NewsTab.LAUNCHES,
            regionFilter = NewsRegionFilter.ALL,
            isBookmarked = true
        ),
        NewsArticleEntity(
            id = "news_solo",
            relatedMediaId = "solo_leveling",
            relatedBadge = "Related to: Solo Leveling",
            sourceAndTime = "Crunchyroll · 7h",
            headline = "Solo Leveling: Arise from the Shadow Drops Episode 11 Preview Stills",
            summary = "A-1 Pictures previews the high-octane Jeju Island raid clash ahead of this week's global simulcast release.",
            imageUrl = POSTER_SOLO_LEVELING,
            tab = NewsTab.TRAILERS,
            regionFilter = NewsRegionFilter.ANIME,
            isBookmarked = false
        ),
        NewsArticleEntity(
            id = "news_regional",
            relatedMediaId = "spider_verse",
            relatedBadge = "Regional OTT Drop",
            sourceAndTime = "FilmCompanion · 1d",
            headline = "Top South Indian & K-Drama Sci-Fi Slate Confirmed for Q1 OTT Launches",
            summary = "Major regional theatrical hits and Korean mystery thrillers secure 4K Dolby Vision streaming debuts across Netflix and Prime Video this month.",
            imageUrl = POSTER_SPIDERVERSE,
            tab = NewsTab.LAUNCHES,
            regionFilter = NewsRegionFilter.INDIAN_REGIONAL,
            isBookmarked = false
        ),
        NewsArticleEntity(
            id = "news_kdrama",
            relatedMediaId = "severance",
            relatedBadge = "Thriller Spotlight",
            sourceAndTime = "Soompi · 1d",
            headline = "Sci-Fi Mystery Thrillers Surge on Global Watchlists Alongside Severance",
            summary = "Fans of corporate sci-fi mysteries are driving record binge completions across Apple TV+ and K-Drama thriller originals.",
            imageUrl = POSTER_SEVERANCE,
            tab = NewsTab.FOR_YOU,
            regionFilter = NewsRegionFilter.K_DRAMA,
            isBookmarked = false
        )
    )

    val calendarReleases = listOf(
        CalendarReleaseEntity("cal_1", "solo_leveling", "Mon 14", "Solo Leveling Ep 11", isHighlightAmber = false, inWatchlist = true),
        CalendarReleaseEntity("cal_2", "severance", "Wed 16", "Severance S02E09", isHighlightAmber = false, inWatchlist = true),
        CalendarReleaseEntity("cal_3", "spider_verse", "Fri 18", "Spider-Verse OTT", isHighlightAmber = true, inWatchlist = true),
        CalendarReleaseEntity("cal_4", "frieren_s2", "Sun 20", "Frieren S2 Special PV", isHighlightAmber = true, inWatchlist = false)
    )
}
