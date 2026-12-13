package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.cloud.CinePulseCloudRepository
import com.example.data.remote.AniListClient
import com.example.data.remote.EpisodeRecapEngine
import com.example.data.remote.JikanClient
import com.example.data.remote.OttSyncEngine
import com.example.data.remote.RssNewsAggregator
import com.example.data.remote.SequelRadarEngine
import com.example.data.remote.TmdbClient
import com.example.data.util.AlertDispatcher
import com.example.ui.CinePulseApp
import com.example.ui.CinePulseViewModel
import com.example.ui.ThemeMode
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.GoogleAuthHelper
import com.example.ui.theme.CinePulseTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val firebaseAuth = remember { Firebase.auth }
            var currentUser by remember { mutableStateOf(firebaseAuth.currentUser) }

            DisposableEffect(firebaseAuth) {
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    currentUser = auth.currentUser
                }
                firebaseAuth.addAuthStateListener(listener)
                onDispose { firebaseAuth.removeAuthStateListener(listener) }
            }

            val user = currentUser
            if (user == null) {
                CinePulseTheme(darkTheme = true) {
                    AuthScreen()
                }
            } else {
                val uid = user.uid
                key(uid) {
                    val factory = remember(uid) {
                        val dbId = context.getString(R.string.firestore_database_id)
                        val firestore = FirebaseFirestore.getInstance(dbId)
                        val httpClient = OkHttpClient.Builder()
                            .connectTimeout(12, TimeUnit.SECONDS)
                            .readTimeout(15, TimeUnit.SECONDS)
                            .build()
                        val aniList = AniListClient(httpClient)
                        val jikan = JikanClient(httpClient)
                        val tmdb = TmdbClient(httpClient)
                        val rss = RssNewsAggregator(httpClient)
                        val radar = SequelRadarEngine(aniList, tmdb)
                        val ottSync = OttSyncEngine(tmdb)
                        val recapEngine = EpisodeRecapEngine()
                        val alertDispatcher = AlertDispatcher(context.applicationContext)
                        val cloudRepo = CinePulseCloudRepository(firestore, firebaseAuth)

                        viewModelFactory {
                            initializer {
                                CinePulseViewModel(
                                    cloudRepo = cloudRepo,
                                    aniListClient = aniList,
                                    jikanClient = jikan,
                                    tmdbClient = tmdb,
                                    rssAggregator = rss,
                                    sequelRadarEngine = radar,
                                    ottSyncEngine = ottSync,
                                    episodeRecapEngine = recapEngine,
                                    alertDispatcher = alertDispatcher,
                                    currentUserId = uid,
                                    initialDisplayName = user.displayName,
                                    userEmail = user.email
                                )
                            }
                        }
                    }

                    val cinePulseViewModel: CinePulseViewModel = viewModel(
                        key = uid,
                        factory = factory
                    )
                    val uiState by cinePulseViewModel.uiState.collectAsStateWithLifecycle()

                    val systemDark = isSystemInDarkTheme()
                    val isDarkTheme = when (uiState.themeMode) {
                        ThemeMode.DARK -> true
                        ThemeMode.LIGHT -> false
                        ThemeMode.SYSTEM -> systemDark
                    }

                    CinePulseTheme(darkTheme = isDarkTheme) {
                        CinePulseApp(
                            viewModel = cinePulseViewModel,
                            onSignOut = {
                                scope.launch {
                                    GoogleAuthHelper.signOut(context)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
