package com.vara.mediatracker.data.sync

import com.vara.mediatracker.data.db.AppDatabase
import com.vara.mediatracker.data.db.MediaDao
import com.vara.mediatracker.data.model.CollectionEntity
import com.vara.mediatracker.data.model.CollectionItemEntity
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.WatchCycleEntity
import com.vara.mediatracker.data.model.WatchEventEntity
import com.vara.mediatracker.util.WireTime
import java.util.Date

internal data class CloudSyncReconcile(
    val outgoingMedia: List<MediaItemEntity>,
    val incomingMedia: List<MediaItemEntity>,
    val outgoingEpisodes: List<EpisodeEntity>,
    val incomingEpisodes: List<EpisodeEntity>,
    val conflictTitles: List<String>,
    val outgoingCollections: List<CollectionEntity> = emptyList(),
    val incomingCollections: List<CollectionEntity> = emptyList(),
    val outgoingCollectionItems: List<CollectionItemEntity> = emptyList(),
    val incomingCollectionItems: List<CollectionItemEntity> = emptyList(),
    val outgoingCycles: List<WatchCycleEntity> = emptyList(),
    val incomingCycles: List<WatchCycleEntity> = emptyList(),
    val outgoingWatchEvents: List<WatchEventEntity> = emptyList(),
    val incomingWatchEvents: List<WatchEventEntity> = emptyList(),
    /** The independent positions this read observed, before any rows are applied. */
    val checkpoints: SyncCheckpoints = SyncCheckpoints.EMPTY
)

/** Fetches the cloud and diffs it against the local library. Pure read. */
internal class CloudSyncReconciler(
    private val db: AppDatabase,
    private val mediaDao: MediaDao,
    private val transport: CloudSyncTransport
) {
    suspend fun reconcile(checkpoints: SyncCheckpoints): CloudSyncReconcile {
        val mediaPage = transport.fetchRemoteMediaPage(checkpoints.media)
        val episodePage = transport.fetchRemoteEpisodesPage(checkpoints.episodes)
        val collectionPage = transport.fetchRemoteCollectionsPage(checkpoints.collections)
        val collectionItemPage = transport.fetchRemoteCollectionItemsPage(checkpoints.collectionItems)
        val cyclePage = transport.fetchRemoteWatchCyclesPage(checkpoints.cycles)
        val eventPage = transport.fetchRemoteWatchEventsPage(checkpoints.events)

        val media = SyncReconciler.reconcileMedia(
            mediaDao.getAllMediaList(), mediaPage.rows, checkpoints.media
        )
        val episodes = SyncReconciler.reconcileEpisodes(
            mediaDao.getAllEpisodesList(), episodePage.rows, checkpoints.episodes
        )
        val collections = reconcileCollections(
            collectionPage.rows, collectionItemPage.rows, checkpoints.collections, checkpoints.collectionItems
        )
        val history = reconcileWatchHistory(
            cyclePage.rows, eventPage.rows, checkpoints.cycles, checkpoints.events
        )
        return CloudSyncReconcile(
            media.outgoing, media.incoming, episodes.outgoing, episodes.incoming, media.conflicts,
            outgoingCollections = collections.outgoingCollections,
            incomingCollections = collections.incomingCollections,
            outgoingCollectionItems = collections.outgoingItems,
            incomingCollectionItems = collections.incomingItems,
            outgoingCycles = history.outgoingCycles,
            incomingCycles = history.incomingCycles,
            outgoingWatchEvents = history.outgoingEvents,
            incomingWatchEvents = history.incomingEvents,
            checkpoints = SyncCheckpoints(
                media = mediaPage.watermark,
                episodes = episodePage.watermark,
                collections = collectionPage.watermark,
                collectionItems = collectionItemPage.watermark,
                cycles = cyclePage.watermark,
                events = eventPage.watermark
            )
        )
    }

    /**
     * True when [stamp] is newer than [watermark] — or when there is no watermark, i.e. the
     * last sync was a full pull, where "absent remotely" genuinely means "missing".
     *
     * Compares parsed instants, not the raw strings: the watermark comes from
     * `Instant.toString()` (which omits trailing zero fractions) while local stamps carry
     * millis, so a lexicographic compare is wrong.
     */
    private fun changedSince(stamp: String?, watermark: String?): Boolean =
        SyncReconciler.changedSince(stamp, watermark)

    private suspend fun reconcileWatchHistory(
        remoteCycles: List<RemoteWatchCycle>,
        remoteEvents: List<RemoteWatchEvent>,
        cycleSince: String?,
        eventSince: String?
    ): WatchHistoryReconcile {
        val localCycles = db.watchHistoryDao().getAllCycles()
        val localEvents = db.watchHistoryDao().getAllEvents()

        val remoteCycleById = remoteCycles.associateBy { it.cycle_id }
        val remoteEventById = remoteEvents.associateBy { it.event_id }
        val localEventById = localEvents.associateBy { it.id }
        val localCycleIds = localCycles.mapTo(HashSet()) { it.id }

        val outgoingCycles = mutableListOf<WatchCycleEntity>()
        val incomingCycles = mutableListOf<WatchCycleEntity>()
        for (local in localCycles) {
            if (local.syncDirty) {
                outgoingCycles.add(local)
                continue
            }
            val remote = remoteCycleById[local.id]
            if (remote == null) {
                if (changedSince(local.updatedAt, cycleSince)) outgoingCycles.add(local)
                continue
            }
            // A cycle only progresses (started -> completed), so completedAt ?? startedAt
            // orders it well enough — it has no modified timestamp of its own.
            val localTime = cycleChangeTime(local.startedAt, local.completedAt)
            val remoteTime = cycleChangeTime(remote.started_at, remote.completed_at)
            if (remoteTime != null && (localTime == null || remoteTime > localTime)) {
                incomingCycles.add(
                    local.copy(
                        state = remote.state,
                        completedAt = remote.completed_at,
                        isComplete = remote.is_complete,
                        updatedAt = remote.updated_at
                    )
                )
            } else if (localTime != null && (remoteTime == null || localTime > remoteTime)) {
                // The other half of the rule, which was missing: a cycle *completed* here is the
                // newer one, so it has to go up. Without this a show finished on the phone stayed
                // open on the Mac forever, because only cycle *creation* was ever pushed.
                outgoingCycles.add(local)
            }
        }
        for (remote in remoteCycles) {
            if (!localCycleIds.contains(remote.cycle_id)) {
                incomingCycles.add(
                    WatchCycleEntity(
                        id = remote.cycle_id,
                        mediaId = remote.media_id,
                        kind = remote.kind,
                        startedAt = remote.started_at,
                        completedAt = remote.completed_at,
                        state = remote.state,
                        isRewatch = remote.is_rewatch,
                        isComplete = remote.is_complete,
                        scopeEpisodeIds = remote.scope_episode_ids,
                        isBackfilled = true,
                        updatedAt = remote.updated_at
                    )
                )
            }
        }

        // Events are decided by the reconciler (shared with the JVM scenario tests).
        val events = SyncReconciler.reconcileEvents(localEvents, remoteEvents, eventSince)

        return WatchHistoryReconcile(outgoingCycles, incomingCycles, events.outgoing, events.incoming)
    }

    /**
     * True when the ledger already holds this viewing.
     *
     * Episode ids are compared *canonically* ([com.vara.mediatracker.data.model.MediaIds.canonicalEpisodeIdOrNull]): the legacy
     * `{show}_{s}_{e}` and the `tv_…` spellings used to be compared literally, so the same
     * watch — recorded here and pulled back from the Mac — counted as two. Stamps are compared as
     * instants rather than by their date prefix, because a stamp written from local wall-clock
     * time can cross midnight, which is how one viewing came to appear on two days in Year in
     * Review.
     */
    private data class WatchHistoryReconcile(
        val outgoingCycles: List<WatchCycleEntity>,
        val incomingCycles: List<WatchCycleEntity>,
        val outgoingEvents: List<WatchEventEntity>,
        val incomingEvents: List<WatchEventEntity>
    )

    private fun cycleChangeTime(startedAt: String?, completedAt: String?): Date? =
        WireTime.parseInstant(completedAt) ?: WireTime.parseInstant(startedAt)

    /** Collections + membership diff. Newest-wins per row; membership uses tombstones. */
    private suspend fun reconcileCollections(
        remoteCollections: List<RemoteCollection>,
        remoteItems: List<RemoteCollectionItem>,
        collectionSince: String?,
        itemSince: String?
    ): CollectionReconcile {
        val localCollections = db.collectionDao().getAllCollections()
        val localItems = db.collectionDao().getAllCollectionItems()

        val remoteById = remoteCollections.associateBy { it.collection_id }
        val localById = localCollections.associateBy { it.id }

        val outgoingCollections = mutableListOf<CollectionEntity>()
        val incomingCollections = mutableListOf<CollectionEntity>()

        for (local in localCollections) {
            if (local.syncDirty) {
                outgoingCollections.add(local)
                continue
            }
            val remote = remoteById[local.id]
            if (remote == null) {
                // Same watermark subtlety as the media loop: absent means "unchanged", so only
                // push a collection this device actually edited since the last sync.
                if (changedSince(local.updatedAt, collectionSince)) outgoingCollections.add(local)
                continue
            }
            val localTime = WireTime.parseInstant(local.updatedAt)
            val remoteTime = WireTime.parseInstant(remote.updated_at)
            val remoteWins = remoteTime != null && (localTime == null || remoteTime > localTime)
            val differs = local.isDeleted != remote.is_deleted ||
                local.name != remote.name ||
                local.systemImage != remote.system_image ||
                (local.notes ?: "") != (remote.notes ?: "") ||
                local.isPinned != remote.is_pinned ||
                local.completedItemIds != remote.completed_item_ids ||
                (local.smartRules ?: "") != (remote.smart_rules ?: "")
            if (differs) {
                if (remoteWins) incomingCollections.add(fromRemoteCollection(remote, local))
                else outgoingCollections.add(local)
            }
        }
        for (remote in remoteCollections) {
            if (!localById.containsKey(remote.collection_id) && !remote.is_deleted) {
                incomingCollections.add(fromRemoteCollection(remote, null))
            }
        }

        // Membership: for each (collection, media) either side knows about, newest wins.
        //
        // "Live" means live *here or in the cloud*: the collection rows are only written to
        // Room after this reconcile returns, so on the first sync none of the imported
        // collections are local yet. Requiring a local collection meant their membership was
        // never pulled — the collections arrived with no titles.
        val liveCollectionIDs = (
            localById.values.filter { !it.isDeleted }.map { it.id } +
                remoteCollections.filter { !it.is_deleted }.map { it.collection_id }
            ).toSet()
        val localByKey = localItems.associateBy { "${it.collectionId}|${it.mediaId}" }
        val remoteByKey = remoteItems.associateBy { "${it.collection_id}|${it.media_id}" }
        val outgoingItems = mutableListOf<CollectionItemEntity>()
        val incomingItems = mutableListOf<CollectionItemEntity>()

        for (key in localByKey.keys + remoteByKey.keys) {
            val local = localByKey[key]
            val remote = remoteByKey[key]
            if (local?.syncDirty == true) {
                outgoingItems.add(local)
                continue
            }
            when {
                local == null && remote != null -> {
                    // Pull a new member into any collection that is live on either side, and
                    // never pull a tombstone for a membership we never had.
                    if (!remote.is_deleted && liveCollectionIDs.contains(remote.collection_id)) {
                        incomingItems.add(
                            CollectionItemEntity(remote.collection_id, remote.media_id, false, remote.updated_at)
                        )
                    }
                }
                local != null && remote == null -> {
                    // Absent from a watermarked fetch = unchanged, not "missing from the cloud".
                    if (liveCollectionIDs.contains(local.collectionId) && changedSince(local.updatedAt, itemSince)) {
                        outgoingItems.add(local)
                    }
                }
                local != null && remote != null && local.isDeleted != remote.is_deleted -> {
                    val localTime = WireTime.parseInstant(local.updatedAt)
                    val remoteTime = WireTime.parseInstant(remote.updated_at)
                    if (remoteTime != null && (localTime == null || remoteTime > localTime)) {
                        incomingItems.add(local.copy(isDeleted = remote.is_deleted, updatedAt = remote.updated_at))
                    } else {
                        outgoingItems.add(local)
                    }
                }
            }
        }

        return CollectionReconcile(outgoingCollections, incomingCollections, outgoingItems, incomingItems)
    }

    private data class CollectionReconcile(
        val outgoingCollections: List<CollectionEntity>,
        val incomingCollections: List<CollectionEntity>,
        val outgoingItems: List<CollectionItemEntity>,
        val incomingItems: List<CollectionItemEntity>
    )

    private fun fromRemoteCollection(remote: RemoteCollection, existing: CollectionEntity?): CollectionEntity =
        CollectionEntity(
            id = remote.collection_id,
            name = remote.name,
            systemImage = remote.system_image,
            notes = remote.notes,
            isPinned = remote.is_pinned,
            isSmart = remote.is_smart,
            smartRules = remote.smart_rules,
            completedItemIds = remote.completed_item_ids,
            isDeleted = remote.is_deleted,
            updatedAt = remote.updated_at,
            syncDirty = existing?.syncDirty ?: false,
            syncRevision = existing?.syncRevision ?: 0
        )
}
