package com.example.data.cloud

import com.example.data.SeedData
import com.example.data.model.CustomCollectionItem
import com.example.data.model.MediaItemEntity
import com.example.data.model.NewsArticleEntity
import com.example.data.model.SequelAlertEntity
import com.example.data.model.UserNotificationItem
import com.example.data.model.WatchStatus
import com.example.data.remote.DiscoveredSequel
import com.example.data.remote.EpisodeRecapResult
import com.example.data.remote.NetworkSanitizer
import com.example.data.remote.OttDropResult
import com.example.data.remote.RemoteMediaResult
import com.example.data.remote.SequelScanOutcome
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CinePulseCloudRepository(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in to access CinePulse cloud data.")

    private fun userDocRef(uid: String) = firestore.collection("users").document(uid)
    private fun libraryCol(uid: String) = userDocRef(uid).collection("library")
    private fun sequelsCol(uid: String) = userDocRef(uid).collection("sequels")
    private fun sequelDateHistoryCol(uid: String) = userDocRef(uid).collection("sequelDateHistory")
    private fun episodeRecapsCol(uid: String) = userDocRef(uid).collection("episodeRecaps")
    private fun collectionsCol(uid: String) = userDocRef(uid).collection("collections")
    private fun bookmarksCol(uid: String) = userDocRef(uid).collection("bookmarks")
    private fun notificationsCol(uid: String) = userDocRef(uid).collection("notifications")

    fun observeProfile(uid: String): Flow<UserProfileDoc> {
        val path = "users/$uid"
        return userDocRef(uid)
            .snapshots()
            .map { snap ->
                snap.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: UserProfileDoc(id = uid, userId = uid)
            }
            .catch { err ->
                if (err is Exception) handleFirestoreError(err, OperationType.GET, path)
                throw err
            }
    }

    fun observeLibrary(uid: String): Flow<List<MediaItemEntity>> {
        val path = "users/$uid/library"
        return libraryCol(uid)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(LibraryItemDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toMediaItemEntity()
                }
            }
            .catch { err ->
                if (err is Exception) handleFirestoreError(err, OperationType.LIST, path)
                throw err
            }
    }

    fun observeSequels(uid: String): Flow<List<SequelAlertEntity>> {
        val path = "users/$uid/sequels"
        return sequelsCol(uid)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(SequelRelationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toSequelAlertEntity()
                }
            }
            .catch { err ->
                if (err is Exception) handleFirestoreError(err, OperationType.LIST, path)
                throw err
            }
    }

    fun observeCollections(uid: String): Flow<List<CustomCollectionItem>> {
        val path = "users/$uid/collections"
        return collectionsCol(uid)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(CustomCollectionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }
            }
            .catch { err ->
                if (err is Exception) handleFirestoreError(err, OperationType.LIST, path)
                throw err
            }
    }

    fun observeBookmarks(uid: String): Flow<List<NewsArticleEntity>> {
        val path = "users/$uid/bookmarks"
        return bookmarksCol(uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(ArticleBookmarkDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toNewsArticleEntity()
                }
            }
            .catch { err ->
                if (err is Exception) handleFirestoreError(err, OperationType.LIST, path)
                throw err
            }
    }

    fun observeNotifications(uid: String): Flow<List<UserNotificationItem>> {
        val path = "users/$uid/notifications"
        return notificationsCol(uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(40)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(UserNotificationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }
            }
            .catch { err ->
                if (err is Exception) handleFirestoreError(err, OperationType.LIST, path)
                throw err
            }
    }

    /**
     * Ensures user profile document exists and bootstraps starter titles on very first sign-in
     * so the cloud-synced dashboard is immediately rich and usable.
     */
    suspend fun ensureUserInitialized(displayName: String?): Result<Unit> = runCloudWrite("users") {
        val uid = requireUserId()
        val profileRef = userDocRef(uid)
        val profileSnap = profileRef.get().await()
        if (!profileSnap.exists()) {
            val profile = UserProfileDoc(
                userId = uid,
                displayName = displayName?.takeIf { it.isNotBlank() }?.take(80) ?: "CinePulse Member"
            )
            profileRef.set(profile.toCreateMap(uid)).await()

            val batch = firestore.batch()
            SeedData.mediaItems.forEach { item ->
                val docId = NetworkSanitizer.toSafeDocId(item.id)
                val doc = LibraryItemDoc(
                    externalId = item.id,
                    source = "seed",
                    title = item.title,
                    mediaType = item.mediaType.name,
                    watchStatus = item.watchStatus.name,
                    posterUrl = item.posterUrl,
                    backdropUrl = item.backdropUrl,
                    platform = item.platform,
                    currentSeason = item.currentSeason,
                    currentEpisode = item.currentEpisode,
                    totalEpisodes = item.totalEpisodes,
                    totalSeasons = maxOf(item.currentSeason, 1),
                    episodeDurationMinutes = item.episodeDurationMinutes,
                    rating = item.userRating,
                    communityRating = item.communityRating,
                    rewatchCount = 0,
                    notes = item.personalNotes,
                    yearsText = item.yearsText,
                    studioAndCast = item.studioAndCast,
                    subtitleInfo = item.subtitleInfo,
                    synopsis = item.synopsis,
                    nextAirCountdown = item.nextAirCountdown,
                    franchiseKey = item.title.substringBefore(":").lowercase().trim(),
                    trackSequels = item.radarEnabled,
                    customTags = emptyList()
                )
                batch.set(libraryCol(uid).document(docId), doc.toCreateMap())
            }

            SeedData.sequelAlerts.forEach { seq ->
                val docId = NetworkSanitizer.toSafeDocId(seq.id)
                val doc = SequelRelationDoc(
                    parentMediaId = seq.linkedMediaId,
                    sequelMediaId = seq.id,
                    title = seq.title,
                    sequelTo = seq.sequelTo,
                    relationType = "sequel",
                    statusBadge = seq.statusBadge,
                    source = seq.source,
                    oldDate = seq.oldDate,
                    releaseWindow = seq.releaseWindow,
                    posterUrl = seq.posterUrl,
                    category = seq.category.name,
                    addedToPlan = seq.isAddedToPlan,
                    muted = seq.isMuted
                )
                batch.set(sequelsCol(uid).document(docId), doc.toCreateMap())
            }

            val starterCollection = CustomCollectionDoc(
                name = "Weekend Binge & Thrillers",
                description = "High-tension sci-fi series and prestige anime queued for the weekend.",
                mediaIds = listOf("severance", "solo_leveling", "spider_verse")
            )
            batch.set(collectionsCol(uid).document("weekend_binge"), starterCollection.toCreateMap())

            val welcomeNotif = UserNotificationDoc(
                type = "sequel_announced",
                title = "Sequel Radar Active",
                body = "Tracking Dune: Messiah, Frieren Season 2, and Beyond the Spider-Verse across devices.",
                deepLinkMediaId = "frieren_s2",
                read = false
            )
            batch.set(notificationsCol(uid).document("welcome_radar"), welcomeNotif.toCreateMap())
            batch.commit().await()
        }
    }

    suspend fun updateProfilePreference(field: String, value: Any): Result<Unit> = runCloudWrite("users") {
        val uid = requireUserId()
        userDocRef(uid).update(
            mapOf(
                field to value,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun completeOnboarding(
        favoriteGenres: List<String>,
        preferredPlatforms: List<String>
    ): Result<Unit> = runCloudWrite("users") {
        val uid = requireUserId()
        userDocRef(uid).update(
            mapOf(
                "onboardingCompleted" to true,
                "favoriteGenres" to favoriteGenres.filter { it.isNotBlank() }.distinct().take(10),
                "preferredPlatforms" to preferredPlatforms.filter { it.isNotBlank() }.distinct().take(10),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun addRemoteMediaToLibrary(
        remote: RemoteMediaResult,
        status: WatchStatus
    ): Result<String> = try {
        val uid = requireUserId()
        val docId = NetworkSanitizer.toSafeDocId("${remote.source}_${remote.externalId}")
        val docRef = libraryCol(uid).document(docId)
        val existing = docRef.get().await()
        if (existing.exists()) {
            docRef.update(
                mapOf(
                    "watchStatus" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            val doc = LibraryItemDoc(
                externalId = remote.externalId,
                source = remote.source,
                title = remote.title,
                mediaType = remote.mediaType.name,
                watchStatus = status.name,
                posterUrl = remote.posterUrl,
                backdropUrl = remote.backdropUrl,
                platform = remote.platform,
                currentSeason = 1,
                currentEpisode = if (status == WatchStatus.COMPLETED) remote.totalEpisodes else 0,
                totalEpisodes = remote.totalEpisodes,
                totalSeasons = remote.totalSeasons,
                episodeDurationMinutes = remote.episodeDurationMinutes,
                rating = 0,
                communityRating = remote.communityRating,
                rewatchCount = 0,
                notes = "",
                yearsText = remote.releaseYear,
                studioAndCast = remote.studioAndCast,
                subtitleInfo = remote.subtitleInfo,
                synopsis = remote.synopsis,
                nextAirCountdown = remote.nextAirCountdown,
                franchiseKey = remote.franchiseKey,
                trailerYoutubeId = remote.trailerYoutubeId,
                streamingProviders = remote.streamingProviders,
                trackSequels = true,
                customTags = emptyList()
            )
            docRef.set(doc.toCreateMap()).await()
        }
        Result.success(docId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val path = "users/${auth.currentUser?.uid}/library"
        runCatching { handleFirestoreError(e, OperationType.WRITE, path) }
        Result.failure(e)
    }

    suspend fun upsertImportedItems(items: List<LibraryItemDoc>): Result<Int> = try {
        val uid = requireUserId()
        val existingSnap = libraryCol(uid).get().await()
        val existingIds = existingSnap.documents.map { it.id }.toSet()
        var imported = 0
        items.chunked(40).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { doc ->
                val docId = NetworkSanitizer.toSafeDocId("${doc.source}_${doc.externalId}_${doc.title.take(24)}")
                val docRef = libraryCol(uid).document(docId)
                if (docId in existingIds) {
                    batch.update(
                        docRef,
                        mapOf(
                            "watchStatus" to doc.watchStatus,
                            "currentEpisode" to doc.currentEpisode.coerceIn(0, 5000),
                            "rating" to doc.rating.coerceIn(0, 10),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.set(docRef, doc.toCreateMap())
                }
                imported++
            }
            batch.commit().await()
        }
        Result.success(imported)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val path = "users/${auth.currentUser?.uid}/library"
        runCatching { handleFirestoreError(e, OperationType.WRITE, path) }
        Result.failure(e)
    }

    suspend fun updateEpisodeCount(mediaId: String, newEpisode: Int, totalEpisodes: Int): Result<Unit> =
        runCloudWrite("library/$mediaId") {
            val uid = requireUserId()
            val clamped = newEpisode.coerceIn(0, 5000)
            val updates = mutableMapOf<String, Any>(
                "currentEpisode" to clamped,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (totalEpisodes > 0 && clamped >= totalEpisodes) {
                updates["watchStatus"] = WatchStatus.COMPLETED.name
            }
            libraryCol(uid).document(mediaId).update(updates).await()
        }

    suspend fun updateWatchStatus(mediaId: String, status: WatchStatus, totalEpisodes: Int): Result<Unit> =
        runCloudWrite("library/$mediaId") {
            val uid = requireUserId()
            val updates = mutableMapOf<String, Any>(
                "watchStatus" to status.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (status == WatchStatus.COMPLETED && totalEpisodes > 0) {
                updates["currentEpisode"] = totalEpisodes
            }
            libraryCol(uid).document(mediaId).update(updates).await()
        }

    suspend fun updateRatingNotesRewatch(
        mediaId: String,
        rating: Int,
        notes: String,
        rewatchCount: Int,
        customTags: List<String>? = null
    ): Result<Unit> = runCloudWrite("library/$mediaId") {
        val uid = requireUserId()
        val updates = mutableMapOf<String, Any>(
            "rating" to rating.coerceIn(0, 10),
            "notes" to notes.take(2000),
            "rewatchCount" to rewatchCount.coerceIn(0, 500),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (customTags != null) {
            updates["customTags"] = customTags.filter { it.isNotBlank() }.distinct().take(10)
        }
        libraryCol(uid).document(mediaId).update(updates).await()
    }

    suspend fun toggleTrackSequels(mediaId: String, enabled: Boolean): Result<Unit> =
        runCloudWrite("library/$mediaId") {
            val uid = requireUserId()
            libraryCol(uid).document(mediaId).update(
                mapOf(
                    "trackSequels" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun saveMediaEnrichment(
        mediaId: String,
        trailerYoutubeId: String,
        streamingProviders: List<String>
    ): Result<Unit> = runCloudWrite("library/$mediaId") {
        val uid = requireUserId()
        val updates = mutableMapOf<String, Any>(
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (trailerYoutubeId.isNotBlank()) {
            updates["trailerYoutubeId"] = trailerYoutubeId.take(32)
        }
        if (streamingProviders.isNotEmpty()) {
            updates["streamingProviders"] = streamingProviders.distinct().take(10)
            updates["platform"] = streamingProviders.first().take(100)
        }
        if (updates.size > 1) {
            libraryCol(uid).document(mediaId).update(updates).await()
        }
    }

    suspend fun deleteLibraryItem(mediaId: String): Result<Unit> = runCloudWrite("library/$mediaId") {
        val uid = requireUserId()
        libraryCol(uid).document(mediaId).delete().await()
    }

    /**
     * Upserts discovered sequels, logs release-date shifts to sequelDateHistory,
     * and creates smart user notifications for new continuations and date shifts.
     */
    suspend fun saveSequelScanOutcome(
        outcome: SequelScanOutcome,
        existingIds: Set<String>
    ): Result<Pair<Int, Int>> = try {
        val uid = requireUserId()
        val newItems = outcome.discovered.filter { it.id !in existingIds }
        val shiftedById = outcome.dateShifts.associateBy { it.sequelId }
        val updatedShifted = outcome.discovered.filter { it.id in existingIds && it.id in shiftedById }

        if (newItems.isEmpty() && updatedShifted.isEmpty()) {
            return Result.success(0 to 0)
        }

        val batch = firestore.batch()
        newItems.take(20).forEach { seq ->
            val doc = SequelRelationDoc(
                parentMediaId = seq.parentMediaId,
                sequelMediaId = seq.sequelMediaId,
                title = seq.title,
                sequelTo = seq.sequelTo,
                relationType = seq.relationType,
                statusBadge = seq.statusBadge,
                source = seq.source,
                oldDate = seq.oldDate,
                releaseWindow = seq.releaseWindow,
                posterUrl = seq.posterUrl,
                category = seq.category.name,
                addedToPlan = false,
                muted = false
            )
            batch.set(sequelsCol(uid).document(seq.id), doc.toCreateMap())

            val notifDoc = UserNotificationDoc(
                type = "sequel_announced",
                title = "New Continuation Found: ${seq.title}".take(160),
                body = "${seq.sequelTo} · ${seq.statusBadge} (${seq.releaseWindow}) via ${seq.source}".take(500),
                deepLinkMediaId = seq.parentMediaId,
                read = false
            )
            val notifId = NetworkSanitizer.toSafeDocId("notif_${seq.id}")
            batch.set(notificationsCol(uid).document(notifId), notifDoc.toCreateMap())
        }

        updatedShifted.take(15).forEach { seq ->
            val shift = shiftedById[seq.id] ?: return@forEach
            batch.update(
                sequelsCol(uid).document(seq.id),
                mapOf(
                    "oldDate" to shift.previousDate.take(40),
                    "releaseWindow" to shift.newDate.take(80),
                    "statusBadge" to seq.statusBadge.take(60),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val historyDoc = SequelDateHistoryDoc(
                sequelId = seq.id,
                sequelTitle = seq.title,
                previousDate = shift.previousDate,
                newDate = shift.newDate,
                source = shift.source
            )
            batch.set(sequelDateHistoryCol(uid).document(shift.id), historyDoc.toCreateMap())

            val shiftNotif = UserNotificationDoc(
                type = "release_date",
                title = "Release Date Shifted: ${seq.title}".take(160),
                body = "Moved from ${shift.previousDate} to ${shift.newDate} (${shift.source}).".take(500),
                deepLinkMediaId = seq.parentMediaId,
                read = false
            )
            val shiftNotifId = NetworkSanitizer.toSafeDocId("notif_${shift.id}")
            batch.set(notificationsCol(uid).document(shiftNotifId), shiftNotif.toCreateMap())
        }

        batch.commit().await()
        Result.success(newItems.size to updatedShifted.size)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val path = "users/${auth.currentUser?.uid}/sequels"
        runCatching { handleFirestoreError(e, OperationType.WRITE, path) }
        Result.failure(e)
    }

    /**
     * Persists batched TMDB watch/providers sync results and fires ott_drop notifications
     * for newly detected flatrate streaming drops.
     */
    suspend fun saveOttSyncResults(drops: List<OttDropResult>): Result<Int> = try {
        val uid = requireUserId()
        if (drops.isEmpty()) return Result.success(0)

        var newDropsCount = 0
        drops.take(25).chunked(12).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { drop ->
                batch.update(
                    libraryCol(uid).document(drop.mediaId),
                    mapOf(
                        "platform" to drop.primaryProvider.take(100),
                        "streamingProviders" to drop.providers.distinct().take(10),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (drop.isNewFlatrateDrop) {
                    newDropsCount++
                    val notifId = NetworkSanitizer.toSafeDocId("ott_${drop.mediaId}_${drop.primaryProvider}")
                    val notifDoc = UserNotificationDoc(
                        type = "ott_drop",
                        title = "OTT Drop: ${drop.title}".take(160),
                        body = "Now streaming on ${drop.providers.take(2).joinToString(" & ")} (${drop.region}).".take(500),
                        deepLinkMediaId = drop.mediaId,
                        read = false
                    )
                    batch.set(notificationsCol(uid).document(notifId), notifDoc.toCreateMap())
                }
            }
            batch.commit().await()
        }
        Result.success(newDropsCount)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val path = "users/${auth.currentUser?.uid}/library"
        runCatching { handleFirestoreError(e, OperationType.WRITE, path) }
        Result.failure(e)
    }

    suspend fun getCachedEpisodeRecap(
        mediaId: String,
        season: Int,
        episode: Int
    ): EpisodeRecapResult? = try {
        val uid = requireUserId()
        val key = NetworkSanitizer.toSafeDocId("${mediaId}_s${season}_e${episode}")
        val snap = episodeRecapsCol(uid).document(key).get().await()
        if (!snap.exists()) {
            null
        } else {
            snap.toObject(EpisodeRecapCacheDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.takeIf { it.bullets.isNotEmpty() }
                ?.toResult()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val path = "users/${auth.currentUser?.uid}/episodeRecaps"
        runCatching { handleFirestoreError(e, OperationType.GET, path) }
        null
    }

    suspend fun saveEpisodeRecapCache(recap: EpisodeRecapResult): Result<Unit> =
        runCloudWrite("episodeRecaps") {
            val uid = requireUserId()
            val key = NetworkSanitizer.toSafeDocId("${recap.mediaId}_s${recap.season}_e${recap.episode}")
            val doc = EpisodeRecapCacheDoc(
                mediaId = recap.mediaId,
                season = recap.season,
                episode = recap.episode,
                bullets = recap.bullets,
                spoilerGuardLabel = recap.spoilerGuardLabel
            )
            episodeRecapsCol(uid).document(key).set(doc.toCreateMap()).await()
        }

    suspend fun toggleSequelPlan(alert: SequelAlertEntity): Result<Unit> =
        runCloudWrite("sequels/${alert.id}") {
            val uid = requireUserId()
            val nextAdded = !alert.isAddedToPlan
            sequelsCol(uid).document(alert.id).update(
                mapOf(
                    "addedToPlan" to nextAdded,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (nextAdded) {
                val targetId = NetworkSanitizer.toSafeDocId(alert.sequelMediaId.ifBlank { alert.id })
                val libRef = libraryCol(uid).document(targetId)
                val snap = libRef.get().await()
                if (!snap.exists()) {
                    val doc = LibraryItemDoc(
                        externalId = targetId.take(64),
                        source = if (alert.source.equals("AniList", ignoreCase = true)) "anilist" else "seed",
                        title = alert.title,
                        mediaType = if (alert.source.equals("AniList", ignoreCase = true)) "ANIME" else if (alert.relationType == "movie") "MOVIE" else "SERIES",
                        watchStatus = WatchStatus.PLAN_TO_WATCH.name,
                        posterUrl = alert.posterUrl,
                        backdropUrl = alert.posterUrl,
                        platform = if (alert.source.equals("AniList", ignoreCase = true)) "Crunchyroll" else "Streaming / Theaters",
                        currentSeason = 1,
                        currentEpisode = 0,
                        totalEpisodes = if (alert.relationType == "movie") 1 else 12,
                        totalSeasons = 1,
                        episodeDurationMinutes = if (alert.relationType == "movie") 125 else 24,
                        rating = 0,
                        communityRating = 0.0,
                        rewatchCount = 0,
                        notes = alert.sequelTo,
                        yearsText = alert.releaseWindow.take(40),
                        studioAndCast = alert.source,
                        subtitleInfo = "${alert.statusBadge} · ${alert.releaseWindow}",
                        synopsis = "${alert.sequelTo}. Added directly from Sequel Radar.",
                        nextAirCountdown = alert.releaseWindow,
                        franchiseKey = alert.title.substringBefore(":").lowercase().trim(),
                        trackSequels = true
                    )
                    libRef.set(doc.toCreateMap()).await()
                }
            }
        }

    suspend fun toggleSequelMute(alert: SequelAlertEntity): Result<Unit> =
        runCloudWrite("sequels/${alert.id}") {
            val uid = requireUserId()
            sequelsCol(uid).document(alert.id).update(
                mapOf(
                    "muted" to !alert.isMuted,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun createCollection(name: String, description: String, initialMediaIds: List<String> = emptyList()): Result<Unit> =
        runCloudWrite("collections") {
            val uid = requireUserId()
            val id = NetworkSanitizer.toSafeDocId("col_${name}_${System.currentTimeMillis() % 10000}")
            val doc = CustomCollectionDoc(
                name = name.trim().take(80),
                description = description.trim().take(300),
                mediaIds = initialMediaIds.distinct().take(100)
            )
            collectionsCol(uid).document(id).set(doc.toCreateMap()).await()
        }

    suspend fun toggleMediaInCollection(collection: CustomCollectionItem, mediaId: String): Result<Unit> =
        runCloudWrite("collections/${collection.id}") {
            val uid = requireUserId()
            val nextIds = if (collection.mediaIds.contains(mediaId)) {
                collection.mediaIds - mediaId
            } else {
                (collection.mediaIds + mediaId).distinct().take(100)
            }
            collectionsCol(uid).document(collection.id).update(
                mapOf(
                    "mediaIds" to nextIds,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun renameCollection(collectionId: String, name: String, description: String): Result<Unit> =
        runCloudWrite("collections/$collectionId") {
            val uid = requireUserId()
            val updates = mutableMapOf<String, Any>(
                "name" to name.trim().take(80),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (description.isNotBlank()) {
                updates["description"] = description.trim().take(300)
            }
            collectionsCol(uid).document(collectionId).update(updates).await()
        }

    suspend fun deleteCollection(collectionId: String): Result<Unit> =
        runCloudWrite("collections/$collectionId") {
            val uid = requireUserId()
            collectionsCol(uid).document(collectionId).delete().await()
        }

    suspend fun toggleBookmark(article: NewsArticleEntity, currentlyBookmarked: Boolean): Result<Unit> =
        runCloudWrite("bookmarks/${article.id}") {
            val uid = requireUserId()
            val safeId = NetworkSanitizer.toSafeDocId(article.id)
            val ref = bookmarksCol(uid).document(safeId)
            if (currentlyBookmarked) {
                ref.delete().await()
            } else {
                val doc = ArticleBookmarkDoc(
                    title = article.headline,
                    summary = article.summary,
                    url = article.articleUrl,
                    imageUrl = article.imageUrl,
                    sourceName = article.sourceName,
                    category = article.category,
                    relatedBadge = article.relatedBadge,
                    relatedMediaId = article.relatedMediaId,
                    publishedAtText = article.sourceAndTime
                )
                ref.set(doc.toCreateMap()).await()
            }
        }

    suspend fun markNotificationRead(notifId: String): Result<Unit> =
        runCloudWrite("notifications/$notifId") {
            val uid = requireUserId()
            notificationsCol(uid).document(notifId).update("read", true).await()
        }

    suspend fun markAllNotificationsRead(notifIds: List<String>): Result<Unit> =
        runCloudWrite("notifications") {
            val uid = requireUserId()
            if (notifIds.isEmpty()) return@runCloudWrite
            notifIds.chunked(40).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { id ->
                    batch.update(notificationsCol(uid).document(id), "read", true)
                }
                batch.commit().await()
            }
        }

    suspend fun deleteNotification(notifId: String): Result<Unit> =
        runCloudWrite("notifications/$notifId") {
            val uid = requireUserId()
            notificationsCol(uid).document(notifId).delete().await()
        }

    private suspend fun runCloudWrite(subPath: String, block: suspend () -> Unit): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val fullPath = "users/${auth.currentUser?.uid}/$subPath"
        runCatching { handleFirestoreError(e, OperationType.WRITE, fullPath) }
        Result.failure(e)
    }
}
