package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SeedData
import com.example.data.cloud.CinePulseCloudRepository
import com.example.data.cloud.UserProfileDoc
import com.example.data.io.WatchlistImportExport
import com.example.data.model.CalendarReleaseEntity
import com.example.data.model.CustomCollectionItem
import com.example.data.model.EpisodeEntity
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
import com.example.data.remote.AniListClient
import com.example.data.remote.EpisodeRecapEngine
import com.example.data.remote.EpisodeRecapResult
import com.example.data.remote.JikanClient
import com.example.data.remote.OttSyncEngine
import com.example.data.remote.RemoteMediaResult
import com.example.data.remote.RssNewsAggregator
import com.example.data.remote.SequelRadarEngine
import com.example.data.remote.TmdbClient
import com.example.data.util.AlertDispatcher
import com.example.data.util.TonightPicker
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface EpisodeRecapUiState {
    data object Idle : EpisodeRecapUiState
    data object Loading : EpisodeRecapUiState
    data class Success(val recap: EpisodeRecapResult) : EpisodeRecapUiState
    data class Error(val message: String) : EpisodeRecapUiState
}

data class UndoEpisodeAction(
    val mediaId: String,
    val previousEpisode: Int,
    val totalEpisodes: Int,
    val message: String
)

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

enum class LibrarySortOption(val label: String) {
    RECENTLY_UPDATED("Recently Updated"),
    HIGHEST_RATED("Highest Rated"),
    TITLE_AZ("Title A–Z"),
    PROGRESS_DESC("Progress %")
}

data class CinePulseUiState(
    val userDisplayName: String = "CinePulse Member",
    val userEmail: String = "",
    val allMedia: List<MediaItemEntity> = emptyList(),
    val allEpisodes: List<EpisodeEntity> = emptyList(),
    val sequelAlerts: List<SequelAlertEntity> = emptyList(),
    val newsArticles: List<NewsArticleEntity> = emptyList(),
    val calendarReleases: List<CalendarReleaseEntity> = emptyList(),
    val customCollections: List<CustomCollectionItem> = emptyList(),
    val notifications: List<UserNotificationItem> = emptyList(),
    val spoilerSafeMode: Boolean = true,
    val includeAdultAnime: Boolean = false,
    val watchlistOnlyCalendar: Boolean = true,
    val darkThemeEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val skipFillerDefault: Boolean = false,
    val onboardingCompleted: Boolean = true,
    val favoriteGenres: List<String> = emptyList(),
    val preferredPlatforms: List<String> = emptyList(),
    val preferredRegion: String = "US",
    val alertsEnabled: Boolean = true,
    val showOnboardingSheet: Boolean = false,
    val selectedMoodFilter: MoodFilter? = null,
    val tonightPickMediaId: String = "spider_verse",
    val tonightReason: String = "",
    val libraryStatusFilter: WatchStatus = WatchStatus.WATCHING,
    val libraryTypeFilter: MediaType? = null,
    val librarySortOption: LibrarySortOption = LibrarySortOption.RECENTLY_UPDATED,
    val selectedCollectionId: String? = null,
    val isLibraryGrid: Boolean = true,
    val selectedRadarFilter: RadarFilter = RadarFilter.RELEASING_SOON,
    val isScanningRadar: Boolean = false,
    val isSyncingOtt: Boolean = false,
    val isImportingAniList: Boolean = false,
    val selectedNewsTab: NewsTab = NewsTab.FOR_YOU,
    val selectedNewsRegion: NewsRegionFilter = NewsRegionFilter.ALL,
    val isLoadingNews: Boolean = false,
    val activeReaderArticle: NewsArticleEntity? = null,
    val searchQuery: String = "",
    val searchTypeFilter: MediaType? = null,
    val remoteSearchResults: List<RemoteMediaResult> = emptyList(),
    val isSearchingRemote: Boolean = false,
    val tmdbConfigured: Boolean = false,
    val revealedEpisodeIds: Set<String> = emptySet(),
    val recapStates: Map<String, EpisodeRecapUiState> = emptyMap(),
    val seasonCompletePromptMedia: MediaItemEntity? = null,
    val undoAction: UndoEpisodeAction? = null,
    val statusMessage: String? = null,
    val cloudError: String? = null
)

class CinePulseViewModel(
    private val cloudRepo: CinePulseCloudRepository,
    private val aniListClient: AniListClient,
    private val jikanClient: JikanClient,
    private val tmdbClient: TmdbClient,
    private val rssAggregator: RssNewsAggregator,
    private val sequelRadarEngine: SequelRadarEngine,
    private val ottSyncEngine: OttSyncEngine,
    private val episodeRecapEngine: EpisodeRecapEngine,
    private val alertDispatcher: AlertDispatcher,
    private val currentUserId: String,
    private val initialDisplayName: String?,
    private val userEmail: String?
) : ViewModel() {

    private data class LocalUiPrefs(
        val selectedMoodFilter: MoodFilter? = null,
        val tonightPickMediaId: String = "spider_verse",
        val libraryStatusFilter: WatchStatus = WatchStatus.WATCHING,
        val libraryTypeFilter: MediaType? = null,
        val librarySortOption: LibrarySortOption = LibrarySortOption.RECENTLY_UPDATED,
        val selectedCollectionId: String? = null,
        val isLibraryGrid: Boolean = true,
        val selectedRadarFilter: RadarFilter = RadarFilter.RELEASING_SOON,
        val isScanningRadar: Boolean = false,
        val isSyncingOtt: Boolean = false,
        val isImportingAniList: Boolean = false,
        val selectedNewsTab: NewsTab = NewsTab.FOR_YOU,
        val selectedNewsRegion: NewsRegionFilter = NewsRegionFilter.ALL,
        val isLoadingNews: Boolean = false,
        val activeReaderArticleId: String? = null,
        val searchQuery: String = "",
        val searchTypeFilter: MediaType? = null,
        val remoteSearchResults: List<RemoteMediaResult> = emptyList(),
        val isSearchingRemote: Boolean = false,
        val revealedEpisodeIds: Set<String> = emptySet(),
        val recapStates: Map<String, EpisodeRecapUiState> = emptyMap(),
        val themeModeOverride: ThemeMode? = null,
        val skipFillerDefault: Boolean = false,
        val seasonCompletePromptMediaId: String? = null,
        val undoAction: UndoEpisodeAction? = null,
        val statusMessage: String? = null,
        val cloudError: String? = null,
        val forceShowOnboarding: Boolean = false,
        val onboardingDismissedThisSession: Boolean = false
    )

    private val localPrefs = MutableStateFlow(LocalUiPrefs())
    private val liveRssArticles = MutableStateFlow<List<NewsArticleEntity>>(emptyList())

    private var undoDismissJob: Job? = null
    private var messageDismissJob: Job? = null
    private var searchDebounceJob: Job? = null

    private fun unwrapFirestoreError(err: Throwable): String {
        val fsErr = generateSequence(err) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return when (fsErr?.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Cloud sync permission denied. Please sign in again."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Offline mode: showing cached watchlist."
            else -> err.message ?: "Unable to sync with cloud."
        }
    }

    private val profileFlow = cloudRepo.observeProfile(currentUserId)
        .catch { err ->
            Log.e("CinePulseVM", "Profile stream error", err)
            localPrefs.update { it.copy(cloudError = unwrapFirestoreError(err)) }
            emit(UserProfileDoc(id = currentUserId, userId = currentUserId, displayName = initialDisplayName ?: "CinePulse Member"))
        }

    private val libraryFlow = cloudRepo.observeLibrary(currentUserId)
        .catch { err ->
            Log.e("CinePulseVM", "Library stream error", err)
            localPrefs.update { it.copy(cloudError = unwrapFirestoreError(err)) }
            emit(emptyList())
        }

    private val sequelsFlow = cloudRepo.observeSequels(currentUserId)
        .catch { err ->
            Log.e("CinePulseVM", "Sequels stream error", err)
            emit(emptyList())
        }

    private val collectionsFlow = cloudRepo.observeCollections(currentUserId)
        .catch { err ->
            Log.e("CinePulseVM", "Collections stream error", err)
            emit(emptyList())
        }

    private val bookmarksFlow = cloudRepo.observeBookmarks(currentUserId)
        .catch { err ->
            Log.e("CinePulseVM", "Bookmarks stream error", err)
            emit(emptyList())
        }

    private val notificationsFlow = cloudRepo.observeNotifications(currentUserId)
        .catch { err ->
            Log.e("CinePulseVM", "Notifications stream error", err)
            emit(emptyList())
        }

    private val cloudBundleFlow = combine(
        profileFlow,
        libraryFlow,
        sequelsFlow,
        collectionsFlow,
        bookmarksFlow
    ) { profile, library, sequels, collections, bookmarks ->
        CloudBundle(profile, library, sequels, collections, bookmarks)
    }

    private data class CloudBundle(
        val profile: UserProfileDoc,
        val library: List<MediaItemEntity>,
        val sequels: List<SequelAlertEntity>,
        val collections: List<CustomCollectionItem>,
        val bookmarks: List<NewsArticleEntity>
    )

    val uiState: StateFlow<CinePulseUiState> = combine(
        cloudBundleFlow,
        notificationsFlow,
        liveRssArticles,
        localPrefs
    ) { bundle, notifications, rssList, p ->
        val bookmarkedIds = bundle.bookmarks.map { it.id }.toSet()
        val mergedNews = buildMergedNews(rssList, bundle.bookmarks, bookmarkedIds)
        val episodes = buildEpisodesForLibrary(bundle.library)
        val calendar = buildCalendarReleases(bundle.library, bundle.sequels)
        val tonightRec = TonightPicker.pick(
            library = bundle.library,
            mood = p.selectedMoodFilter,
            preferredPlatforms = bundle.profile.preferredPlatforms,
            preferredId = p.tonightPickMediaId
        )
        val shouldShowOnboarding = p.forceShowOnboarding ||
            (bundle.profile.createdAt != null && !bundle.profile.onboardingCompleted && !p.onboardingDismissedThisSession)

        val resolvedThemeMode = p.themeModeOverride ?: if (bundle.profile.darkThemeEnabled) ThemeMode.DARK else ThemeMode.LIGHT

        CinePulseUiState(
            userDisplayName = bundle.profile.displayName.ifBlank { initialDisplayName ?: "CinePulse Member" },
            userEmail = userEmail.orEmpty(),
            allMedia = bundle.library,
            allEpisodes = episodes,
            sequelAlerts = bundle.sequels,
            newsArticles = mergedNews,
            calendarReleases = calendar,
            customCollections = bundle.collections,
            notifications = notifications,
            spoilerSafeMode = bundle.profile.spoilerSafeMode,
            includeAdultAnime = bundle.profile.includeAdultAnime,
            watchlistOnlyCalendar = bundle.profile.watchlistOnlyCalendar,
            darkThemeEnabled = bundle.profile.darkThemeEnabled,
            themeMode = resolvedThemeMode,
            skipFillerDefault = p.skipFillerDefault,
            onboardingCompleted = bundle.profile.onboardingCompleted,
            favoriteGenres = bundle.profile.favoriteGenres,
            preferredPlatforms = bundle.profile.preferredPlatforms,
            preferredRegion = bundle.profile.preferredRegion.ifBlank { tmdbClient.defaultRegion() },
            alertsEnabled = bundle.profile.alertsEnabled,
            showOnboardingSheet = shouldShowOnboarding,
            selectedMoodFilter = p.selectedMoodFilter,
            tonightPickMediaId = tonightRec?.media?.id ?: p.tonightPickMediaId,
            tonightReason = tonightRec?.reason.orEmpty(),
            libraryStatusFilter = p.libraryStatusFilter,
            libraryTypeFilter = p.libraryTypeFilter,
            librarySortOption = p.librarySortOption,
            selectedCollectionId = p.selectedCollectionId,
            isLibraryGrid = p.isLibraryGrid,
            selectedRadarFilter = p.selectedRadarFilter,
            isScanningRadar = p.isScanningRadar,
            isSyncingOtt = p.isSyncingOtt,
            isImportingAniList = p.isImportingAniList,
            selectedNewsTab = p.selectedNewsTab,
            selectedNewsRegion = p.selectedNewsRegion,
            isLoadingNews = p.isLoadingNews,
            activeReaderArticle = mergedNews.firstOrNull { it.id == p.activeReaderArticleId },
            searchQuery = p.searchQuery,
            searchTypeFilter = p.searchTypeFilter,
            remoteSearchResults = p.remoteSearchResults,
            isSearchingRemote = p.isSearchingRemote,
            tmdbConfigured = tmdbClient.isConfigured,
            revealedEpisodeIds = p.revealedEpisodeIds,
            recapStates = p.recapStates,
            seasonCompletePromptMedia = bundle.library.firstOrNull { it.id == p.seasonCompletePromptMediaId },
            undoAction = p.undoAction,
            statusMessage = p.statusMessage,
            cloudError = p.cloudError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CinePulseUiState(
            userDisplayName = initialDisplayName ?: "CinePulse Member",
            userEmail = userEmail.orEmpty(),
            tmdbConfigured = tmdbClient.isConfigured
        )
    )

    init {
        viewModelScope.launch {
            cloudRepo.ensureUserInitialized(initialDisplayName).onFailure { err ->
                localPrefs.update { it.copy(cloudError = unwrapFirestoreError(err)) }
            }
            refreshLiveNews(force = false)
        }
    }

    private fun buildMergedNews(
        rss: List<NewsArticleEntity>,
        bookmarks: List<NewsArticleEntity>,
        bookmarkedIds: Set<String>
    ): List<NewsArticleEntity> {
        val base = if (rss.isNotEmpty()) {
            rss.map { it.copy(isBookmarked = bookmarkedIds.contains(it.id)) }
        } else {
            SeedData.newsArticles.map { it.copy(isBookmarked = bookmarkedIds.contains(it.id)) }
        }
        val baseIds = base.map { it.id }.toSet()
        val extraBookmarks = bookmarks.filter { it.id !in baseIds }
        return base + extraBookmarks
    }

    private fun buildEpisodesForLibrary(library: List<MediaItemEntity>): List<EpisodeEntity> {
        val result = mutableListOf<EpisodeEntity>()
        library.forEach { item ->
            val seeded = SeedData.episodes.filter { it.mediaId == item.id }
            if (seeded.isNotEmpty()) {
                seeded.forEach { ep ->
                    val watched = ep.seasonNumber < item.currentSeason ||
                        (ep.seasonNumber == item.currentSeason && ep.episodeNumber <= item.currentEpisode)
                    result.add(ep.copy(isWatched = watched, isSpoilerProtected = !watched))
                }
            } else if (item.mediaType != MediaType.MOVIE && item.totalEpisodes > 0) {
                val count = minOf(item.totalEpisodes, 24)
                for (epNum in 1..count) {
                    val watched = epNum <= item.currentEpisode
                    result.add(
                        EpisodeEntity(
                            id = "${item.id}_s${item.currentSeason}_e$epNum",
                            mediaId = item.id,
                            seasonNumber = item.currentSeason.coerceAtLeast(1),
                            episodeNumber = epNum,
                            code = "E${epNum.toString().padStart(2, '0')}",
                            title = "Episode $epNum",
                            tag = "Canon",
                            durationOrCountdown = if (watched) "${item.episodeDurationMinutes}m" else "Upcoming",
                            stillUrl = item.backdropUrl.ifBlank { item.posterUrl },
                            isWatched = watched,
                            isSpoilerProtected = !watched
                        )
                    )
                }
            }
        }
        return result
    }

    private fun buildCalendarReleases(
        library: List<MediaItemEntity>,
        sequels: List<SequelAlertEntity>
    ): List<CalendarReleaseEntity> {
        val dynamic = mutableListOf<CalendarReleaseEntity>()
        library.filter { it.watchStatus == WatchStatus.WATCHING }.take(4).forEachIndexed { idx, item ->
            dynamic.add(
                CalendarReleaseEntity(
                    id = "cal_lib_${item.id}",
                    mediaId = item.id,
                    dayLabel = item.nextAirCountdown.take(14).ifBlank { "This Week" },
                    titleLabel = "${item.title} · Next Ep ${item.currentEpisode + 1}",
                    isHighlightAmber = idx % 2 == 1,
                    inWatchlist = true
                )
            )
        }
        sequels.filter { !it.isMuted }.take(4).forEach { seq ->
            dynamic.add(
                CalendarReleaseEntity(
                    id = "cal_seq_${seq.id}",
                    mediaId = seq.linkedMediaId,
                    dayLabel = seq.releaseWindow.take(14),
                    titleLabel = "${seq.title} (${seq.statusBadge})",
                    isHighlightAmber = true,
                    inWatchlist = seq.isAddedToPlan
                )
            )
        }
        return if (dynamic.isNotEmpty()) dynamic else SeedData.calendarReleases
    }

    fun dismissCloudError() {
        localPrefs.update { it.copy(cloudError = null) }
    }

    fun toggleSpoilerSafeMode() {
        val next = !uiState.value.spoilerSafeMode
        if (next) localPrefs.update { it.copy(revealedEpisodeIds = emptySet()) }
        viewModelScope.launch {
            cloudRepo.updateProfilePreference("spoilerSafeMode", next)
        }
    }

    fun toggleIncludeAdultAnime() {
        val next = !uiState.value.includeAdultAnime
        viewModelScope.launch {
            cloudRepo.updateProfilePreference("includeAdultAnime", next)
            showStatusMessage(if (next) "Adult anime enabled in search" else "Safe anime filter enabled")
        }
    }

    fun toggleDarkTheme() {
        val next = !uiState.value.darkThemeEnabled
        localPrefs.update { it.copy(themeModeOverride = if (next) ThemeMode.DARK else ThemeMode.LIGHT) }
        viewModelScope.launch {
            cloudRepo.updateProfilePreference("darkThemeEnabled", next)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        localPrefs.update { it.copy(themeModeOverride = mode) }
        if (mode != ThemeMode.SYSTEM) {
            viewModelScope.launch {
                cloudRepo.updateProfilePreference("darkThemeEnabled", mode == ThemeMode.DARK)
            }
        }
    }

    fun toggleSkipFillerDefault() {
        val next = !localPrefs.value.skipFillerDefault
        localPrefs.update { it.copy(skipFillerDefault = next) }
        showStatusMessage(if (next) "Skip Filler enabled by default" else "Showing all episodes by default")
    }

    fun togglePreferredPlatform(platform: String) {
        val current = uiState.value.preferredPlatforms.toMutableList()
        if (current.any { it.equals(platform, ignoreCase = true) }) {
            current.removeAll { it.equals(platform, ignoreCase = true) }
        } else {
            current.add(platform)
        }
        viewModelScope.launch {
            cloudRepo.updateProfilePreference("preferredPlatforms", current.distinct().take(10))
        }
    }

    fun toggleCalendarWatchlistOnly() {
        val next = !uiState.value.watchlistOnlyCalendar
        viewModelScope.launch {
            cloudRepo.updateProfilePreference("watchlistOnlyCalendar", next)
        }
    }

    fun setPreferredRegion(region: String) {
        val clean = region.uppercase().take(2).ifBlank { "US" }
        viewModelScope.launch {
            cloudRepo.updateProfilePreference("preferredRegion", clean).onSuccess {
                showStatusMessage("OTT streaming region set to $clean")
            }
        }
    }

    fun toggleAlertsEnabled() {
        val next = !uiState.value.alertsEnabled
        viewModelScope.launch {
            cloudRepo.updateProfilePreference("alertsEnabled", next).onSuccess {
                showStatusMessage(if (next) "Sequel & OTT alerts enabled" else "Local alerts paused")
            }
        }
    }

    fun openOnboarding() {
        localPrefs.update { it.copy(forceShowOnboarding = true) }
    }

    fun dismissOnboarding() {
        localPrefs.update { it.copy(forceShowOnboarding = false, onboardingDismissedThisSession = true) }
        if (!uiState.value.onboardingCompleted) {
            viewModelScope.launch {
                cloudRepo.updateProfilePreference("onboardingCompleted", true)
            }
        }
    }

    fun completeOnboarding(genres: List<String>, platforms: List<String>) {
        localPrefs.update { it.copy(forceShowOnboarding = false, onboardingDismissedThisSession = true) }
        viewModelScope.launch {
            cloudRepo.completeOnboarding(genres, platforms).onSuccess {
                showStatusMessage("Preferences saved to cloud")
            }
        }
    }

    fun toggleEpisodeSpoilerReveal(episodeId: String) {
        localPrefs.update { state ->
            val next = state.revealedEpisodeIds.toMutableSet()
            if (next.contains(episodeId)) next.remove(episodeId) else next.add(episodeId)
            state.copy(revealedEpisodeIds = next)
        }
    }

    fun selectMoodFilter(mood: MoodFilter) {
        val currentMedia = uiState.value.allMedia
        val match = currentMedia.firstOrNull { it.moodTag == mood }
        localPrefs.update {
            it.copy(
                selectedMoodFilter = if (it.selectedMoodFilter == mood) null else mood,
                tonightPickMediaId = match?.id ?: it.tonightPickMediaId
            )
        }
    }

    fun pickRandomTonightWatch() {
        val pool = uiState.value.allMedia
        if (pool.isEmpty()) return
        val currentId = localPrefs.value.tonightPickMediaId
        val candidates = pool.filter { it.id != currentId }.ifEmpty { pool }
        val chosen = candidates.random()
        localPrefs.update { it.copy(tonightPickMediaId = chosen.id, selectedMoodFilter = chosen.moodTag) }
    }

    fun incrementEpisode(media: MediaItemEntity) {
        if (media.mediaType == MediaType.MOVIE) {
            updateWatchStatus(media.id, WatchStatus.COMPLETED)
            return
        }
        if (media.totalEpisodes > 0 && media.currentEpisode >= media.totalEpisodes) {
            showStatusMessage("${media.title} already completed")
            return
        }
        val prev = media.currentEpisode
        val next = if (media.totalEpisodes > 0) (prev + 1).coerceAtMost(media.totalEpisodes) else prev + 1
        viewModelScope.launch {
            cloudRepo.updateEpisodeCount(media.id, next, media.totalEpisodes).onSuccess {
                val label = if (media.mediaType == MediaType.SERIES) {
                    "Logged S${media.currentSeason.toString().padStart(2, '0')}E${next.toString().padStart(2, '0')}"
                } else {
                    "Logged Ep $next"
                }
                showUndo(UndoEpisodeAction(media.id, prev, media.totalEpisodes, label))
                if (media.totalEpisodes > 0 && next >= media.totalEpisodes) {
                    localPrefs.update { it.copy(seasonCompletePromptMediaId = media.id) }
                }
            }.onFailure {
                showStatusMessage("Failed to save episode")
            }
        }
    }

    fun dismissSeasonCompletePrompt() {
        localPrefs.update { it.copy(seasonCompletePromptMediaId = null) }
    }

    fun confirmSeasonCompleteRating(media: MediaItemEntity, rating: Int) {
        localPrefs.update { it.copy(seasonCompletePromptMediaId = null) }
        viewModelScope.launch {
            cloudRepo.updateWatchStatus(media.id, WatchStatus.COMPLETED, media.totalEpisodes)
            if (rating in 1..10) {
                cloudRepo.updateRatingNotesRewatch(
                    mediaId = media.id,
                    rating = rating,
                    notes = media.personalNotes,
                    rewatchCount = media.rewatchCount,
                    customTags = media.customTags
                )
            }
            showStatusMessage("Marked ${media.title} Completed · Rated $rating/10")
        }
    }

    fun undoLastEpisodeLog() {
        val action = localPrefs.value.undoAction ?: return
        undoDismissJob?.cancel()
        localPrefs.update { it.copy(undoAction = null) }
        viewModelScope.launch {
            cloudRepo.updateEpisodeCount(action.mediaId, action.previousEpisode, action.totalEpisodes)
        }
    }

    private fun showUndo(action: UndoEpisodeAction) {
        undoDismissJob?.cancel()
        localPrefs.update { it.copy(undoAction = action) }
        undoDismissJob = viewModelScope.launch {
            delay(5000)
            localPrefs.update { it.copy(undoAction = null) }
        }
    }

    fun showStatusMessage(message: String) {
        messageDismissJob?.cancel()
        localPrefs.update { it.copy(statusMessage = message) }
        messageDismissJob = viewModelScope.launch {
            delay(3200)
            localPrefs.update { it.copy(statusMessage = null) }
        }
    }

    fun setLibraryStatusFilter(status: WatchStatus) {
        localPrefs.update { it.copy(libraryStatusFilter = status, selectedCollectionId = null) }
    }

    fun setLibraryTypeFilter(type: MediaType?) {
        localPrefs.update { it.copy(libraryTypeFilter = type) }
    }

    fun setLibrarySortOption(option: LibrarySortOption) {
        localPrefs.update { it.copy(librarySortOption = option) }
    }

    fun selectCollectionFilter(collectionId: String?) {
        localPrefs.update { it.copy(selectedCollectionId = collectionId) }
    }

    fun toggleLibraryViewMode() {
        localPrefs.update { it.copy(isLibraryGrid = !it.isLibraryGrid) }
    }

    fun setRadarFilter(filter: RadarFilter) {
        localPrefs.update { it.copy(selectedRadarFilter = filter) }
    }

    fun scanSequelRadar() {
        if (localPrefs.value.isScanningRadar) return
        viewModelScope.launch {
            localPrefs.update { it.copy(isScanningRadar = true) }
            val state = uiState.value
            val outcome = sequelRadarEngine.scanLibraryForSequels(
                library = state.allMedia,
                existingSequels = state.sequelAlerts,
                includeAdultAnime = state.includeAdultAnime,
                region = state.preferredRegion
            )
            val existingIds = state.sequelAlerts.map { it.id }.toSet()
            val result = cloudRepo.saveSequelScanOutcome(outcome, existingIds)
            localPrefs.update { it.copy(isScanningRadar = false) }
            result.onSuccess { (newCount, shiftCount) ->
                if (newCount > 0) {
                    val first = outcome.discovered.firstOrNull { it.id !in existingIds }
                    if (first != null) {
                        alertDispatcher.dispatchLocalAlert(
                            notificationId = first.id.hashCode(),
                            title = "Sequel Radar: ${first.title}",
                            body = "${first.sequelTo} · ${first.statusBadge} (${first.releaseWindow})",
                            enabledInPrefs = state.alertsEnabled
                        )
                    }
                }
                if (shiftCount > 0) {
                    val shift = outcome.dateShifts.firstOrNull()
                    if (shift != null) {
                        alertDispatcher.dispatchLocalAlert(
                            notificationId = shift.id.hashCode(),
                            title = "Release Date Shifted: ${shift.sequelTitle}",
                            body = "Moved from ${shift.previousDate} to ${shift.newDate} (${shift.source}).",
                            enabledInPrefs = state.alertsEnabled
                        )
                    }
                }
                val msg = when {
                    newCount > 0 && shiftCount > 0 -> "Found $newCount sequel(s) & $shiftCount date shift(s)!"
                    newCount > 0 -> "Discovered $newCount new sequel alert${if (newCount > 1) "s" else ""}!"
                    shiftCount > 0 -> "Logged $shiftCount release-date shift${if (shiftCount > 1) "s" else ""}!"
                    !tmdbClient.isConfigured -> "AniList scanned. Add TMDB token/key in Secrets for movie/TV radar."
                    else -> "Sequel Radar up to date"
                }
                showStatusMessage(msg)
            }.onFailure {
                showStatusMessage("Radar scan failed to save")
            }
        }
    }

    fun syncOttWatchProviders() {
        if (localPrefs.value.isSyncingOtt) return
        if (!tmdbClient.isConfigured) {
            showStatusMessage("Add TMDB_API_READ_TOKEN or TMDB_API_KEY in Secrets to sync OTT drops.")
            return
        }
        viewModelScope.launch {
            localPrefs.update { it.copy(isSyncingOtt = true) }
            val state = uiState.value
            val drops = ottSyncEngine.syncWatchProviders(
                library = state.allMedia,
                region = state.preferredRegion
            )
            val result = cloudRepo.saveOttSyncResults(drops)
            localPrefs.update { it.copy(isSyncingOtt = false) }
            result.onSuccess { newDropCount ->
                if (newDropCount > 0) {
                    val firstDrop = drops.firstOrNull { it.isNewFlatrateDrop }
                    if (firstDrop != null) {
                        alertDispatcher.dispatchLocalAlert(
                            notificationId = firstDrop.mediaId.hashCode(),
                            title = "OTT Drop: ${firstDrop.title}",
                            body = "Now streaming on ${firstDrop.providers.take(2).joinToString(" & ")} (${firstDrop.region}).",
                            enabledInPrefs = state.alertsEnabled
                        )
                    }
                    showStatusMessage("Detected $newDropCount new OTT drop${if (newDropCount > 1) "s" else ""} in ${state.preferredRegion}!")
                } else {
                    showStatusMessage("Streaming availability checked for ${state.preferredRegion}")
                }
            }.onFailure {
                showStatusMessage("OTT provider sync failed")
            }
        }
    }

    fun enrichMediaDetails(media: MediaItemEntity) {
        if (media.trailerYoutubeId.isNotBlank() && media.streamingProviders.isNotEmpty()) return
        if (media.source != "tmdb_movie" && media.source != "tmdb_tv") return
        if (!tmdbClient.isConfigured) return
        viewModelScope.launch {
            val enrichment = tmdbClient.fetchMediaEnrichment(
                source = media.source,
                externalId = media.externalId,
                region = uiState.value.preferredRegion
            ) ?: return@launch
            cloudRepo.saveMediaEnrichment(
                mediaId = media.id,
                trailerYoutubeId = enrichment.trailerYoutubeId,
                streamingProviders = enrichment.streamingProviders
            )
        }
    }

    fun recapKey(mediaId: String, season: Int, episode: Int): String = "${mediaId}_s${season}_e${episode}"

    fun loadSpoilerSafeRecap(media: MediaItemEntity, forceRegenerate: Boolean = false) {
        val season = media.currentSeason.coerceAtLeast(1)
        val episode = media.currentEpisode.coerceAtLeast(0)
        val key = recapKey(media.id, season, episode)
        if (!forceRegenerate && localPrefs.value.recapStates[key] is EpisodeRecapUiState.Loading) return

        viewModelScope.launch {
            localPrefs.update { it.copy(recapStates = it.recapStates + (key to EpisodeRecapUiState.Loading)) }
            try {
                if (!forceRegenerate) {
                    val cached = cloudRepo.getCachedEpisodeRecap(media.id, season, episode)
                    if (cached != null) {
                        localPrefs.update {
                            it.copy(recapStates = it.recapStates + (key to EpisodeRecapUiState.Success(cached)))
                        }
                        return@launch
                    }
                }

                val generated = episodeRecapEngine.generateSpoilerSafeRecap(
                    media = media,
                    season = season,
                    episode = episode
                )
                cloudRepo.saveEpisodeRecapCache(generated)
                localPrefs.update {
                    it.copy(recapStates = it.recapStates + (key to EpisodeRecapUiState.Success(generated)))
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("CinePulseVM", "Spoiler-safe recap timed out", e)
                localPrefs.update {
                    it.copy(
                        recapStates = it.recapStates + (
                            key to EpisodeRecapUiState.Error("Recap generation timed out. Please tap retry.")
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CinePulseVM", "Spoiler-safe recap generation failed", e)
                localPrefs.update {
                    it.copy(
                        recapStates = it.recapStates + (
                            key to EpisodeRecapUiState.Error(e.localizedMessage ?: "Unable to generate spoiler-safe recap.")
                        )
                    )
                }
            }
        }
    }

    fun toggleSequelPlan(alert: SequelAlertEntity) {
        viewModelScope.launch {
            cloudRepo.toggleSequelPlan(alert).onSuccess {
                showStatusMessage(
                    if (!alert.isAddedToPlan) "Added ${alert.title} to Plan to Watch"
                    else "Removed ${alert.title} from Plan"
                )
            }
        }
    }

    fun toggleSequelMute(alert: SequelAlertEntity) {
        viewModelScope.launch {
            cloudRepo.toggleSequelMute(alert).onSuccess {
                showStatusMessage(
                    if (!alert.isMuted) "Muted ${alert.title} alerts"
                    else "Unmuted ${alert.title} alerts"
                )
            }
        }
    }

    fun refreshLiveNews(force: Boolean = true) {
        if (localPrefs.value.isLoadingNews) return
        viewModelScope.launch {
            localPrefs.update { it.copy(isLoadingNews = true) }
            val state = uiState.value
            val bookmarkedIds = state.newsArticles.filter { it.isBookmarked }.map { it.id }.toSet()
            val articles = rssAggregator.fetchLiveNews(
                library = state.allMedia,
                sequels = state.sequelAlerts,
                bookmarkedIds = bookmarkedIds,
                forceRefresh = force
            )
            if (articles.isNotEmpty()) {
                liveRssArticles.value = articles
                if (force) showStatusMessage("Refreshed ${articles.size} live articles")
            } else if (force) {
                showStatusMessage("Using cached headlines (feeds offline)")
            }
            localPrefs.update { it.copy(isLoadingNews = false) }
        }
    }

    fun setNewsTab(tab: NewsTab) {
        localPrefs.update { it.copy(selectedNewsTab = tab) }
    }

    fun setNewsRegion(region: NewsRegionFilter) {
        localPrefs.update { it.copy(selectedNewsRegion = region) }
    }

    fun openReader(article: NewsArticleEntity) {
        localPrefs.update { it.copy(activeReaderArticleId = article.id) }
    }

    fun closeReader() {
        localPrefs.update { it.copy(activeReaderArticleId = null) }
    }

    fun toggleNewsBookmark(article: NewsArticleEntity) {
        viewModelScope.launch {
            cloudRepo.toggleBookmark(article, article.isBookmarked).onSuccess {
                showStatusMessage(if (!article.isBookmarked) "Saved to Cloud Bookmarks" else "Removed from Saved")
            }
        }
    }

    fun updateSearchQuery(query: String) {
        localPrefs.update { it.copy(searchQuery = query) }
        triggerRemoteSearch(query, localPrefs.value.searchTypeFilter)
    }

    fun setSearchTypeFilter(type: MediaType?) {
        localPrefs.update { it.copy(searchTypeFilter = type) }
        triggerRemoteSearch(localPrefs.value.searchQuery, type)
    }

    private fun triggerRemoteSearch(query: String, typeFilter: MediaType?) {
        searchDebounceJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            localPrefs.update { it.copy(remoteSearchResults = emptyList(), isSearchingRemote = false) }
            return
        }
        searchDebounceJob = viewModelScope.launch {
            delay(350)
            localPrefs.update { it.copy(isSearchingRemote = true) }
            val includeAdult = uiState.value.includeAdultAnime
            val results = mutableListOf<RemoteMediaResult>()

            if (typeFilter == null || typeFilter == MediaType.ANIME) {
                val ani = aniListClient.searchAnime(trimmed, includeAdult)
                if (ani.isNotEmpty()) {
                    results.addAll(ani)
                } else {
                    results.addAll(jikanClient.searchAnimeFallback(trimmed, includeAdult))
                }
            }
            if (typeFilter == null || typeFilter == MediaType.MOVIE || typeFilter == MediaType.SERIES) {
                val tmdbFilter = if (typeFilter == MediaType.ANIME) null else typeFilter
                results.addAll(tmdbClient.searchMoviesAndSeries(trimmed, tmdbFilter))
            }

            localPrefs.update {
                it.copy(
                    remoteSearchResults = results.distinctBy { r -> "${r.source}_${r.externalId}" },
                    isSearchingRemote = false
                )
            }
        }
    }

    fun addRemoteToLibrary(remote: RemoteMediaResult, status: WatchStatus) {
        viewModelScope.launch {
            cloudRepo.addRemoteMediaToLibrary(remote, status).onSuccess {
                showStatusMessage("Added ${remote.title} to ${status.label}")
            }.onFailure {
                showStatusMessage("Failed to add ${remote.title}")
            }
        }
    }

    fun updateWatchStatus(mediaId: String, status: WatchStatus) {
        val item = uiState.value.allMedia.firstOrNull { it.id == mediaId }
        viewModelScope.launch {
            cloudRepo.updateWatchStatus(mediaId, status, item?.totalEpisodes ?: 0).onSuccess {
                showStatusMessage("Status updated to ${status.label}")
            }
        }
    }

    fun updateRatingNotesRewatch(
        mediaId: String,
        rating: Int,
        notes: String,
        rewatchCount: Int,
        customTags: List<String>? = null
    ) {
        viewModelScope.launch {
            cloudRepo.updateRatingNotesRewatch(mediaId, rating, notes, rewatchCount, customTags).onSuccess {
                showStatusMessage("Saved rating, tags & notes")
            }
        }
    }

    fun toggleRadarEnabled(mediaId: String) {
        val current = uiState.value.allMedia.firstOrNull { it.id == mediaId }?.radarEnabled ?: true
        viewModelScope.launch {
            cloudRepo.toggleTrackSequels(mediaId, !current).onSuccess {
                showStatusMessage(if (!current) "Sequel Radar enabled" else "Sequel Radar paused")
            }
        }
    }

    fun toggleEpisodeWatched(episode: EpisodeEntity) {
        val item = uiState.value.allMedia.firstOrNull { it.id == episode.mediaId } ?: return
        val nextCount = if (episode.isWatched) {
            (episode.episodeNumber - 1).coerceAtLeast(0)
        } else {
            episode.episodeNumber
        }
        viewModelScope.launch {
            cloudRepo.updateEpisodeCount(item.id, nextCount, item.totalEpisodes)
        }
    }

    fun createCollection(name: String, description: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            cloudRepo.createCollection(name, description).onSuccess {
                showStatusMessage("Created collection \"$name\"")
            }
        }
    }

    fun renameCollection(collectionId: String, name: String, description: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            cloudRepo.renameCollection(collectionId, name, description).onSuccess {
                showStatusMessage("Renamed list to \"$name\"")
            }
        }
    }

    fun toggleMediaInCollection(collection: CustomCollectionItem, mediaId: String) {
        viewModelScope.launch {
            cloudRepo.toggleMediaInCollection(collection, mediaId).onSuccess {
                val added = !collection.mediaIds.contains(mediaId)
                showStatusMessage(if (added) "Added to ${collection.name}" else "Removed from ${collection.name}")
            }
        }
    }

    fun deleteCollection(collectionId: String) {
        if (localPrefs.value.selectedCollectionId == collectionId) {
            localPrefs.update { it.copy(selectedCollectionId = null) }
        }
        viewModelScope.launch {
            cloudRepo.deleteCollection(collectionId).onSuccess {
                showStatusMessage("Deleted collection")
            }
        }
    }

    fun markNotificationRead(notifId: String) {
        viewModelScope.launch {
            cloudRepo.markNotificationRead(notifId)
        }
    }

    fun markAllNotificationsRead() {
        val unreadIds = uiState.value.notifications.filter { !it.read }.map { it.id }
        if (unreadIds.isEmpty()) return
        viewModelScope.launch {
            cloudRepo.markAllNotificationsRead(unreadIds).onSuccess {
                showStatusMessage("Marked all alerts as read")
            }
        }
    }

    fun deleteNotification(notifId: String) {
        viewModelScope.launch {
            cloudRepo.deleteNotification(notifId)
        }
    }

    fun buildExportJson(): String = WatchlistImportExport.exportToJson(uiState.value.allMedia)

    fun buildExportCsv(): String = WatchlistImportExport.exportToCsv(uiState.value.allMedia)

    fun importWatchlistContent(rawContent: String) {
        viewModelScope.launch {
            val parsed = WatchlistImportExport.parseImportPayload(rawContent)
            if (parsed.isEmpty()) {
                showStatusMessage("No valid MAL XML or JSON entries found")
                return@launch
            }
            cloudRepo.upsertImportedItems(parsed).onSuccess { count ->
                showStatusMessage("Imported $count title${if (count > 1) "s" else ""} to cloud library")
            }.onFailure {
                showStatusMessage("Import failed")
            }
        }
    }

    fun importAniListByUsername(username: String) {
        val clean = username.trim()
        if (clean.length < 2 || localPrefs.value.isImportingAniList) return
        viewModelScope.launch {
            localPrefs.update { it.copy(isImportingAniList = true) }
            val items = aniListClient.fetchUserWatchlistByUsername(
                username = clean,
                includeAdult = uiState.value.includeAdultAnime
            )
            if (items.isEmpty()) {
                localPrefs.update { it.copy(isImportingAniList = false) }
                showStatusMessage("No public AniList entries found for \"$clean\"")
                return@launch
            }
            cloudRepo.upsertImportedItems(items).onSuccess { count ->
                showStatusMessage("Imported $count anime from AniList @$clean")
            }.onFailure {
                showStatusMessage("AniList import failed")
            }
            localPrefs.update { it.copy(isImportingAniList = false) }
        }
    }
}
