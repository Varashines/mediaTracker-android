package com.vara.mediatracker.data.sync

import androidx.room.withTransaction
import com.vara.mediatracker.data.api.TMDBClient
import com.vara.mediatracker.data.db.AppDatabase
import com.vara.mediatracker.data.db.MediaDao
import com.vara.mediatracker.data.model.CollectionEntity
import com.vara.mediatracker.data.model.CollectionItemEntity
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.Taste
import com.vara.mediatracker.data.model.WatchCycleEntity
import com.vara.mediatracker.util.WireTime
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.util.Date
import java.util.concurrent.ConcurrentHashMap

class CloudSyncManager(
    private val db: AppDatabase,
    private val mediaDao: MediaDao,
    private val supabaseUrl: String,
    private val anonKey: String,
    private val syncKey: String,
    private val tmdbApiKey: String = "",
    private val client: HttpClient = defaultClient(),
    private val checkpointStore: SyncCheckpointStore = defaultCheckpointStore()
) {
    /** One sync at a time: the worker, Settings and app start can all ask at once. */
    private val syncMutex = Mutex()

    /** media_id → when a batch last pushed it, so a single-row push can yield to the batch. */
    private val lastBatchPush = ConcurrentHashMap<String, Long>()

    private val transport = CloudSyncTransport(client, supabaseUrl, anonKey, syncKey)
    private val reconciler = CloudSyncReconciler(db, mediaDao, transport)
    private val outbox = SyncOutbox(db, mediaDao, transport, syncKey, lastBatchPush)
    private val enricher = MediaMetadataEnricher(db, mediaDao)

    companion object {
        /** Fallback for call sites outside the DI graph; prefer injecting a shared client. */
        fun defaultClient(): HttpClient = HttpClient(OkHttp) {
            install(ContentNegotiation) {
                json(Json {
                    ignoreUnknownKeys = true
                    isLenient = true
                    // Emit every property, including ones sitting at their default. Without this a
                    // batch of rows disagrees about its keys as soon as one title has a taste and
                    // another has none, and PostgREST rejects the request with PGRST102.
                    encodeDefaults = true
                })
            }
        }
    }

    /**
     * Pulls library state from Supabase and applies updates locally.
     */
    suspend fun pullFromCloud(): Result<Int> = runCatching {
        if (!supabaseUrl.startsWith("https://") || anonKey.isBlank() || syncKey.isBlank()) {
            return Result.failure(IllegalStateException("Sync credentials not configured"))
        }

        // 1. Pull Media Items (paginated — see fetchRemoteMedia).
        val remoteMediaList: List<RemoteMedia> = transport.fetchRemoteMedia()
        val tmdbClient = if (tmdbApiKey.isNotBlank()) TMDBClient(tmdbApiKey, client) else null

        // Fetch existing database cache to preserve already-fetched titles & posters
        val existingMap = mediaDao.getAllMediaList().associateBy { it.id }

        // Update states and tastes immediately without overwriting posters/titles
        val updatedEntities = remoteMediaList.map { rem ->
            val existing = existingMap[rem.media_id]
            MediaItemEntity(
                id = rem.media_id,
                title = existing?.title?.takeIf { it != rem.media_id } ?: rem.media_id,
                overview = existing?.overview ?: "",
                posterUrl = existing?.posterUrl,
                backdropUrl = existing?.backdropUrl,
                releaseDate = existing?.releaseDate,
                type = rem.type,
                state = rem.state,
                taste = Taste.normalize(rem.taste),
                // Preserve locally-derived air + discovery metadata; the remote schema
                // carries none of it, and reconstructing without these wiped the TVMaze
                // timezone/network/instant and the Discovery facets (genres/language/
                // studios/providers) on every pull.
                nextAiringInstant = existing?.nextAiringInstant,
                timezone = existing?.timezone,
                network = existing?.network,
                genres = existing?.genres,
                language = existing?.language,
                studios = existing?.studios,
                providers = existing?.providers,
                // "" is how the Mac says "reset to the network artwork"; this device stores
                // "no poster" as null, so the two are folded together before they reach the UI.
                customPosterUrl = rem.custom_poster_url?.takeIf { it.isNotBlank() },
                isSoftDeleted = rem.is_soft_deleted,
                lastInteractionDate = rem.last_interaction_date,
                lastStateChangeDate = rem.last_state_change_date,
                // Without this the rebuilt row carried a null, `upsertMedia` wrote it over the
                // local value, and "Recently added" reset itself on every pull — then the next
                // push sent the null back and cleared the cloud's copy of the same date.
                dateAdded = existing?.dateAdded ?: rem.date_added,
                updatedAt = rem.updated_at,
                // The Mac's palette, per field: a null remote never clears a colour we already hold.
                themeColorHex = rem.theme_color_hex ?: existing?.themeColorHex,
                themeMutedColorHex = rem.theme_muted_color_hex ?: existing?.themeMutedColorHex,
                themeSecondaryColorHex = rem.theme_secondary_color_hex ?: existing?.themeSecondaryColorHex,
                syncDirty = existing?.syncDirty ?: false,
                syncRevision = existing?.syncRevision ?: 0
            )
        }
        mediaDao.upsertIncomingMedia(updatedEntities)

        // Smart enrichment: ONLY query TMDB for items that don't have a poster or proper title yet!
        val itemsNeedingMetadata = if (tmdbClient != null) {
            updatedEntities.filter { it.posterUrl.isNullOrBlank() || it.title == it.id }
        } else emptyList()

        if (itemsNeedingMetadata.isNotEmpty() && tmdbClient != null) {
            enricher.enrich(itemsNeedingMetadata, tmdbClient)
        }

        // 2. Pull Episodes Progress with the same fail-closed keyset pager as a normal sync.
        val remoteEpisodes = transport.fetchRemoteEpisodes()
        val localEpisodes = remoteEpisodes.map { rem ->
            EpisodeEntity(
                uniqueId = MediaIds.parseEpisodeUniqueId(rem.episode_id)
                    ?.let { MediaIds.buildEpisodeUniqueId(it.showId, it.seasonNumber, it.episodeNumber) }
                    ?: rem.episode_id,
                showId = MediaIds.tvShowKey(rem.show_id),
                seasonNumber = rem.season_number,
                episodeNumber = rem.episode_number,
                isWatched = rem.is_watched,
                watchedDate = rem.watched_date,
                updatedAt = rem.updated_at,
                syncDirty = false,
                syncRevision = 0
            )
        }
        mediaDao.upsertIncomingEpisodes(localEpisodes)

        remoteMediaList.size + remoteEpisodes.size
    }

    /**
     * Pushes a local episode toggle directly to the cloud.
     */
    suspend fun pushEpisodeWatch(showId: String, season: Int, episode: Int, watched: Boolean) =
        outbox.pushEpisodeWatch(showId, season, episode, watched)

    /**
     * Pushes a state or taste change.
     *
     * [isStateChange] must be false for a taste-only change: `last_state_change_date` drives
     * macOS's "watched this year", so advancing it on a like would log an un-watched title as
     * watched. When false the field is omitted (kotlinx omits defaults), leaving the cloud's
     * existing value untouched.
     */
    suspend fun pushMediaUpdate(
        mediaId: String,
        type: String,
        state: String,
        taste: String,
        isStateChange: Boolean = true,
        /** Set when this push also introduces the title, so its "added" time rides along. */
        dateAdded: String? = null
    ) = runCatching {
        // A sync that pushed this row within the last couple of seconds has already said this.
        val stamp = lastBatchPush[mediaId]
        if (stamp != null && System.currentTimeMillis() - stamp < 2_000L) return@runCatching
        outbox.pushMediaUpdate(mediaId, type, state, taste, isStateChange, dateAdded)
    }

    /** Upserts collection rows in a single POST — used by the Collections UI. */
    suspend fun pushCollections(collections: List<CollectionEntity>) {
        outbox.pushCollections(collections)
    }

    /** Upserts collection membership rows in a single POST — used by the Library. */
    suspend fun pushCollectionItems(items: List<CollectionItemEntity>) {
        outbox.pushCollectionItems(items)
    }

    /** Upserts many media rows in a single POST — used by Library multi-select. */
    suspend fun pushMediaBatch(items: List<MediaItemEntity>) {
        outbox.pushMediaBatch(items)
    }

    /**
     * Tombstones titles in the cloud so a delete propagates to the other device.
     * (A plain state push now carries `is_soft_deleted` like every other field, so this is only
     * about the rows the caller chose to tombstone.)
     */
    suspend fun pushMediaDeletes(items: List<MediaItemEntity>) {
        outbox.pushMediaDeletes(items)
    }

    /** Incoming/outgoing counts for one two-way sync, for the UI indicator. */
    data class SyncSummary(
        val outgoing: Int,
        val incoming: Int,
        /** Legacy manual-sync seam; encodes all six positions rather than one shared stamp. */
        val watermark: String? = null,
        val checkpoints: SyncCheckpoints = SyncCheckpoints.EMPTY
    )

    /** Pre-sync preview: what a sync would change, without applying anything. */
    data class SyncImpact(
        val incomingTitles: List<String>,
        val outgoingTitles: List<String>,
        val conflictTitles: List<String>,
        val incomingEpisodes: Int,
        val outgoingEpisodes: Int,
        val incomingCollections: List<String> = emptyList(),
        val outgoingCollections: List<String> = emptyList(),
        val incomingCollectionItems: Int = 0,
        val outgoingCollectionItems: Int = 0,
        val incomingCycles: Int = 0,
        val outgoingCycles: Int = 0,
        val incomingEvents: Int = 0,
        val outgoingEvents: Int = 0
    ) {
        val totalIncoming: Int
            get() = incomingTitles.size + incomingEpisodes + incomingCollections.size + incomingCollectionItems +
                incomingCycles + incomingEvents
        val totalOutgoing: Int
            get() = outgoingTitles.size + outgoingEpisodes + outgoingCollections.size + outgoingCollectionItems +
                outgoingCycles + outgoingEvents
        val hasChanges: Boolean get() = totalIncoming + totalOutgoing > 0
    }

    /** Computes what a sync would change, without writing anything (macOS SyncImpact). */
    suspend fun computeImpact(since: String? = null): Result<SyncImpact> =
        syncMutex.withLock { computeImpactLocked(SyncCheckpoints.decode(since)) }

    suspend fun computeImpact(checkpoints: SyncCheckpoints): Result<SyncImpact> =
        syncMutex.withLock { computeImpactLocked(checkpoints) }

    private suspend fun computeImpactLocked(checkpoints: SyncCheckpoints): Result<SyncImpact> = runCatching {
        if (!supabaseUrl.startsWith("https://") || anonKey.isBlank() || syncKey.isBlank()) {
            return Result.failure(IllegalStateException("Sync credentials not configured"))
        }
        val r = reconciler.reconcile(checkpoints)
        SyncImpact(
            incomingTitles = r.incomingMedia.map { it.title },
            outgoingTitles = r.outgoingMedia.map { it.title },
            conflictTitles = r.conflictTitles,
            incomingEpisodes = r.incomingEpisodes.size,
            outgoingEpisodes = r.outgoingEpisodes.size,
            incomingCollections = r.incomingCollections.map { it.name },
            outgoingCollections = r.outgoingCollections.map { it.name },
            incomingCollectionItems = r.incomingCollectionItems.size,
            outgoingCollectionItems = r.outgoingCollectionItems.size,
            incomingCycles = r.incomingCycles.size,
            outgoingCycles = r.outgoingCycles.size,
            incomingEvents = r.incomingWatchEvents.size,
            outgoingEvents = r.outgoingWatchEvents.size
        )
    }

    /**
     * Two-way sync using independent table positions. Omitting checkpoints retains the old explicit
     * full-pull behaviour; the worker passes the persisted six-table value instead.
     */
    suspend fun sync(checkpoints: SyncCheckpoints? = null): Result<SyncSummary> =
        syncMutex.withLock { syncLocked(checkpoints ?: SyncCheckpoints.EMPTY) }

    /** Compatibility entry point for ManualSync's scalar `since` argument. */
    suspend fun sync(since: String?): Result<SyncSummary> =
        syncMutex.withLock { syncLocked(SyncCheckpoints.decode(since)) }

    private suspend fun syncLocked(checkpoints: SyncCheckpoints): Result<SyncSummary> = runCatching {
        if (!supabaseUrl.startsWith("https://") || anonKey.isBlank() || syncKey.isBlank()) {
            return Result.failure(IllegalStateException("Sync credentials not configured"))
        }
        val r = reconciler.reconcile(checkpoints)
        val journal = SyncCheckpointJournal(checkpoints, checkpointStore::saveBlocking)
        var incoming = 0
        var outgoing = 0

        // DAO incoming writes re-read the current row inside their transaction. A local edit that
        // landed during the network fetch keeps its data and durable outbox revision. Each table's
        // checkpoint is committed only after its own apply succeeds; later failures cannot rewind
        // or advance an earlier table's independent position.
        journal.advance(SyncTable.MEDIA, r.checkpoints.media) {
            db.withTransaction { mediaDao.upsertIncomingMedia(r.incomingMedia) }
            // Push before checkpointing: a clean local row selected for upload must enter the
            // durable outbox before its cloud absence can be hidden by an advanced position.
            outbox.pushMediaBatch(r.outgoingMedia)
        }
        incoming += r.incomingMedia.size
        outgoing += r.outgoingMedia.size

        journal.advance(SyncTable.EPISODES, r.checkpoints.episodes) {
            db.withTransaction { mediaDao.upsertIncomingEpisodes(r.incomingEpisodes) }
            outbox.pushEpisodeBatch(r.outgoingEpisodes)
        }
        incoming += r.incomingEpisodes.size
        outgoing += r.outgoingEpisodes.size

        journal.advance(SyncTable.COLLECTIONS, r.checkpoints.collections) {
            db.withTransaction { db.collectionDao().upsertIncomingCollections(r.incomingCollections) }
            outbox.pushCollections(r.outgoingCollections)
        }
        incoming += r.incomingCollections.size
        outgoing += r.outgoingCollections.size

        journal.advance(SyncTable.COLLECTION_ITEMS, r.checkpoints.collectionItems) {
            db.withTransaction { db.collectionDao().upsertIncomingCollectionItems(r.incomingCollectionItems) }
            outbox.pushCollectionItems(r.outgoingCollectionItems)
        }
        incoming += r.incomingCollectionItems.size
        outgoing += r.outgoingCollectionItems.size

        journal.advance(SyncTable.CYCLES, r.checkpoints.cycles) {
            db.withTransaction {
                db.watchHistoryDao().upsertIncomingCycles(r.incomingCycles)
                applyRewatchProjectionResets(r.incomingCycles)
            }
            outbox.pushWatchCycles(r.outgoingCycles)
        }
        incoming += r.incomingCycles.size
        outgoing += r.outgoingCycles.size

        journal.advance(SyncTable.EVENTS, r.checkpoints.events) {
            db.withTransaction { db.watchHistoryDao().upsertIncomingEvents(r.incomingWatchEvents) }
            outbox.pushWatchEvents(r.outgoingWatchEvents)
        }
        incoming += r.incomingWatchEvents.size
        outgoing += r.outgoingWatchEvents.size

        SyncSummary(
            outgoing = outgoing,
            incoming = incoming,
            watermark = journal.checkpoints.takeIf { !it.isEmpty }?.encode(),
            checkpoints = journal.checkpoints
        )
    }

    /** A just-started rewatch resets only the projection that predates it, never a dirty edit. */
    private suspend fun applyRewatchProjectionResets(cycles: List<WatchCycleEntity>) {
        val resetCutoff = Date(System.currentTimeMillis() - 48L * 3600L * 1000L)
        cycles.filter { it.isRewatch && it.state == "active" }
            .filter { cycle ->
                val applied = db.watchHistoryDao().getCyclesByIds(listOf(cycle.id)).singleOrNull()
                applied != null && !applied.syncDirty && applied.state == cycle.state &&
                    applied.completedAt == cycle.completedAt
            }
            .filter { cycle ->
                val started = WireTime.parseInstant(cycle.startedAt)
                started != null && started.after(resetCutoff)
            }
            .forEach { cycle -> mediaDao.clearEpisodeProjectionBefore(cycle.mediaId, cycle.startedAt) }
    }

    /**
     * The one-time colour pull.
     *
     * The bulk backfill that put the palette in the cloud preserved each row's `updated_at` so it
     * would not look like an edit and force a re-pull on every device. That was the right call for
     * that job, but it has a consequence: the ordinary watermarked pull — `updated_at > watermark`
     * — can never see these colours, because their stamps are older than any watermark.
     *
     * So this asks for them once, without a watermark, and writes only the three columns. Not a full
     * reconcile: state and taste have not changed, and dragging every row through the conflict rules
     * to learn a derived colour would be a great deal of work for no change.
     *
     * Returns the number of rows written, or null when the fetch failed — so a caller can tell
     * "nothing to do" from "did not reach the cloud" and only mark the job done in the first case.
     * Idempotent: a second run writes nothing.
     */
    suspend fun pullThemeColors(): Int? = runCatching {
        val remote = transport.fetchRemoteMedia(since = null)
        val byId = mediaDao.getAllMediaList().associateBy { it.id }
        val updated = remote.mapNotNull { row ->
            val primary = row.theme_color_hex ?: return@mapNotNull null
            val existing = byId[row.media_id] ?: return@mapNotNull null
            val unchanged = existing.themeColorHex == primary &&
                existing.themeMutedColorHex == row.theme_muted_color_hex &&
                existing.themeSecondaryColorHex == row.theme_secondary_color_hex
            if (unchanged) return@mapNotNull null
            existing.copy(
                themeColorHex = primary,
                themeMutedColorHex = row.theme_muted_color_hex,
                themeSecondaryColorHex = row.theme_secondary_color_hex
            )
        }
        updated.forEach { media ->
            mediaDao.updateThemeColors(
                media.id, media.themeColorHex, media.themeMutedColorHex, media.themeSecondaryColorHex
            )
        }
        updated.size
    }.getOrNull()
}
