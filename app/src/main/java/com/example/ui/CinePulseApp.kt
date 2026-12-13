package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.auth.OnboardingSheet
import com.example.ui.components.CinePulseBottomNav
import com.example.ui.components.CinePulseNavigationRail
import com.example.ui.components.CinePulseSearchFab
import com.example.ui.components.MainTab
import com.example.ui.components.SeasonCompleteDialog
import com.example.ui.components.UndoToastBanner
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ItemDetailScreen
import com.example.ui.screens.MyListScreen
import com.example.ui.screens.NewsScreen
import com.example.ui.screens.RadarScreen
import com.example.ui.screens.SearchScreen

object CinePulseRoutes {
    const val HOME = "home"
    const val MY_LIST = "my_list"
    const val RADAR = "radar"
    const val NEWS = "news"
    const val CALENDAR = "calendar"
    const val SEARCH = "search"
    const val DETAIL = "detail/{mediaId}"

    fun detail(mediaId: String): String = "detail/$mediaId"
}

@Composable
fun CinePulseApp(
    viewModel: CinePulseViewModel,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    var sidebarExpanded by rememberSaveable { mutableStateOf(true) }

    val radarBadgeCount = uiState.sequelAlerts.count { !it.isMuted }
    val showChrome = currentRoute != CinePulseRoutes.SEARCH
    val showSearchFab = currentRoute in setOf(
        CinePulseRoutes.HOME,
        CinePulseRoutes.MY_LIST,
        CinePulseRoutes.RADAR,
        CinePulseRoutes.NEWS,
        CinePulseRoutes.CALENDAR
    )

    val navigateToTab: (MainTab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val activeTabRoute = if (currentRoute == CinePulseRoutes.DETAIL) {
        CinePulseRoutes.MY_LIST
    } else {
        currentRoute
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp
        val allowExpandedSidebar = maxWidth >= 840.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavigationRail && showChrome) {
                CinePulseNavigationRail(
                    currentRoute = activeTabRoute,
                    onNavigate = navigateToTab,
                    onSearchClick = { navController.navigate(CinePulseRoutes.SEARCH) },
                    radarBadgeCount = radarBadgeCount,
                    userDisplayName = uiState.userDisplayName,
                    isOffline = uiState.cloudError != null,
                    allowExpandedSidebar = allowExpandedSidebar,
                    expanded = sidebarExpanded,
                    onToggleExpanded = { sidebarExpanded = !sidebarExpanded }
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = CinePulseRoutes.HOME,
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable(CinePulseRoutes.HOME) {
                        HomeScreen(
                            uiState = uiState,
                            onToggleSpoilerSafe = viewModel::toggleSpoilerSafeMode,
                            onOpenProfile = { navigateToTab(MainTab.CALENDAR) },
                            onOpenRadar = { navigateToTab(MainTab.RADAR) },
                            onOpenNews = { article ->
                                viewModel.openReader(article)
                                navigateToTab(MainTab.NEWS)
                            },
                            onOpenDetail = { mediaId ->
                                navController.navigate(CinePulseRoutes.detail(mediaId))
                            },
                            onSelectMood = viewModel::selectMoodFilter,
                            onRandomMood = viewModel::pickRandomTonightWatch,
                            onIncrementEpisode = viewModel::incrementEpisode,
                            onMarkNotificationRead = viewModel::markNotificationRead,
                            onMarkAllNotificationsRead = viewModel::markAllNotificationsRead,
                            onDeleteNotification = viewModel::deleteNotification
                        )
                    }

                    composable(CinePulseRoutes.MY_LIST) {
                        MyListScreen(
                            uiState = uiState,
                            onSelectStatus = viewModel::setLibraryStatusFilter,
                            onSelectMediaType = viewModel::setLibraryTypeFilter,
                            onSelectSort = viewModel::setLibrarySortOption,
                            onSelectCollection = viewModel::selectCollectionFilter,
                            onCreateCollection = viewModel::createCollection,
                            onRenameCollection = viewModel::renameCollection,
                            onDeleteCollection = viewModel::deleteCollection,
                            onToggleViewMode = viewModel::toggleLibraryViewMode,
                            onOpenProfile = { navigateToTab(MainTab.CALENDAR) },
                            onOpenDetail = { mediaId ->
                                navController.navigate(CinePulseRoutes.detail(mediaId))
                            },
                            onExportJson = viewModel::buildExportJson,
                            onExportCsv = viewModel::buildExportCsv,
                            onImportContent = viewModel::importWatchlistContent,
                            onImportAniListUsername = viewModel::importAniListByUsername
                        )
                    }

                    composable(CinePulseRoutes.RADAR) {
                        RadarScreen(
                            uiState = uiState,
                            onSelectFilter = viewModel::setRadarFilter,
                            onScanRadar = viewModel::scanSequelRadar,
                            onSyncOtt = viewModel::syncOttWatchProviders,
                            onTogglePlan = viewModel::toggleSequelPlan,
                            onToggleMute = viewModel::toggleSequelMute,
                            onOpenDetail = { mediaId ->
                                navController.navigate(CinePulseRoutes.detail(mediaId))
                            }
                        )
                    }

                    composable(CinePulseRoutes.NEWS) {
                        NewsScreen(
                            uiState = uiState,
                            onSelectTab = viewModel::setNewsTab,
                            onSelectRegion = viewModel::setNewsRegion,
                            onRefreshNews = { viewModel.refreshLiveNews(force = true) },
                            onOpenReader = viewModel::openReader,
                            onCloseReader = viewModel::closeReader,
                            onToggleBookmark = viewModel::toggleNewsBookmark,
                            onOpenDetail = { mediaId ->
                                if (mediaId.isNotBlank()) {
                                    navController.navigate(CinePulseRoutes.detail(mediaId))
                                }
                            }
                        )
                    }

                    composable(CinePulseRoutes.CALENDAR) {
                        CalendarScreen(
                            uiState = uiState,
                            onToggleWatchlistOnly = viewModel::toggleCalendarWatchlistOnly,
                            onSelectThemeMode = viewModel::setThemeMode,
                            onToggleSkipFillerDefault = viewModel::toggleSkipFillerDefault,
                            onTogglePreferredPlatform = viewModel::togglePreferredPlatform,
                            onToggleIncludeAdultAnime = viewModel::toggleIncludeAdultAnime,
                            onSelectRegion = viewModel::setPreferredRegion,
                            onToggleAlertsEnabled = viewModel::toggleAlertsEnabled,
                            onOpenOnboarding = viewModel::openOnboarding,
                            onSignOut = onSignOut,
                            onOpenDetail = { mediaId ->
                                navController.navigate(CinePulseRoutes.detail(mediaId))
                            }
                        )
                    }

                    composable(
                        route = CinePulseRoutes.DETAIL,
                        arguments = listOf(navArgument("mediaId") { type = NavType.StringType })
                    ) { entry ->
                        val mediaId = entry.arguments?.getString("mediaId") ?: "severance"
                        ItemDetailScreen(
                            mediaId = mediaId,
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onToggleSpoilerSafe = viewModel::toggleSpoilerSafeMode,
                            onToggleEpisodeSpoilerReveal = viewModel::toggleEpisodeSpoilerReveal,
                            onIncrementEpisode = viewModel::incrementEpisode,
                            onUpdateWatchStatus = viewModel::updateWatchStatus,
                            onUpdateRatingNotesRewatch = { id, rating, notes, rewatches, tags ->
                                viewModel.updateRatingNotesRewatch(id, rating, notes, rewatches, tags)
                            },
                            onToggleRadar = viewModel::toggleRadarEnabled,
                            onToggleEpisodeWatched = viewModel::toggleEpisodeWatched,
                            onToggleCollectionMembership = viewModel::toggleMediaInCollection,
                            onToggleSequelPlan = viewModel::toggleSequelPlan,
                            onSelectRegion = viewModel::setPreferredRegion,
                            onEnrichMedia = viewModel::enrichMediaDetails,
                            onGenerateRecap = { media, force -> viewModel.loadSpoilerSafeRecap(media, force) }
                        )
                    }

                    composable(CinePulseRoutes.SEARCH) {
                        SearchScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onQueryChange = viewModel::updateSearchQuery,
                            onSelectType = viewModel::setSearchTypeFilter,
                            onUpdateWatchStatus = viewModel::updateWatchStatus,
                            onAddRemoteToLibrary = viewModel::addRemoteToLibrary,
                            onOpenDetail = { mediaId ->
                                navController.navigate(CinePulseRoutes.detail(mediaId))
                            },
                            onImportContent = viewModel::importWatchlistContent
                        )
                    }
                }

                // Floating Undo / Status Toast
                UndoToastBanner(
                    undoAction = uiState.undoAction,
                    statusMessage = uiState.statusMessage ?: uiState.cloudError,
                    onUndo = viewModel::undoLastEpisodeLog,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(
                            start = 16.dp,
                            end = if (!useNavigationRail && showSearchFab) 84.dp else 16.dp,
                            bottom = if (!useNavigationRail && showChrome) 84.dp else 20.dp
                        )
                )

                // Floating Search FAB on compact screens
                if (!useNavigationRail && showSearchFab) {
                    CinePulseSearchFab(
                        onClick = { navController.navigate(CinePulseRoutes.SEARCH) },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(end = 16.dp, bottom = 80.dp)
                    )
                }

                // Bottom Navigation Bar on compact screens
                if (!useNavigationRail && showChrome) {
                    CinePulseBottomNav(
                        currentRoute = activeTabRoute,
                        onNavigate = navigateToTab,
                        radarBadgeCount = radarBadgeCount,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }

    if (uiState.showOnboardingSheet) {
        OnboardingSheet(
            initialGenres = uiState.favoriteGenres,
            initialPlatforms = uiState.preferredPlatforms,
            onComplete = viewModel::completeOnboarding,
            onJumpToImport = { navigateToTab(MainTab.MY_LIST) },
            onSkip = viewModel::dismissOnboarding
        )
    }

    val seasonCompleteMedia = uiState.seasonCompletePromptMedia
    if (seasonCompleteMedia != null) {
        SeasonCompleteDialog(
            media = seasonCompleteMedia,
            onDismiss = viewModel::dismissSeasonCompletePrompt,
            onConfirm = { rating -> viewModel.confirmSeasonCompleteRating(seasonCompleteMedia, rating) }
        )
    }
}
