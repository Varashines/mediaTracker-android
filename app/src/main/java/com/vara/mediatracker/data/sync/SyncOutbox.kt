package com.vara.mediatracker.data.sync

import com.vara.mediatracker.data.db.AppDatabase
import com.vara.mediatracker.data.db.MediaDao
import com.vara.mediatracker.data.model.CollectionEntity
import com.vara.mediatracker.data.model.CollectionItemEntity
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.Taste
import com.vara.mediatracker.data.model.WatchCycleEntity
import com.vara.mediatracker.data.model.WatchEventEntity
import com.vara.mediatracker.util.WireTime
import java.util.concurrent.ConcurrentHashMap

/**
 * Marks selected rows dirty, uploads a fresh revision, and clears only that revision on success.
 * A newer local edit therefore remains in the durable outbox after the POST completes.
 */
internal class SyncOutbox(
    private val db: AppDatabase,
    private val mediaDao: MediaDao,
    private val transport: CloudSyncTransport,
    private val syncKey: String,
    private val lastBatchPush: ConcurrentHashMap<String, Long>
) {
    /** Upserts collection rows in a single POST — used by the Collections UI. */
    suspend fun pushCollections(collections: List<CollectionEntity>) {
        if (collections.isEmpty()) return
        val dao = db.collectionDao()
        collections.mapNotNull { dao.getCollection(it.id) }.filterNot { it.syncDirty }
            .forEach { dao.markCollectionDirty(it.id) }
        val prepared = collections.mapNotNull { dao.getCollection(it.id) }
        val now = isoNow()
        val payload = prepared.map { c ->
            RemoteCollection(
                user_id = syncKey,
                collection_id = c.id,
                name = c.name,
                system_image = c.systemImage,
                notes = c.notes,
                is_pinned = c.isPinned,
                is_smart = c.isSmart,
                smart_rules = c.smartRules,
                completed_item_ids = c.completedItemIds,
                is_deleted = c.isDeleted,
                updated_at = now
            )
        }
        transport.postCollections(payload)
        prepared.forEach { dao.clearCollectionDirty(it.id, it.syncRevision) }
    }

    /** Upserts collection membership rows in a single POST — used by the Library. */
    suspend fun pushCollectionItems(items: List<CollectionItemEntity>) {
        if (items.isEmpty()) return
        val dao = db.collectionDao()
        val collectionIds = items.map { it.collectionId }.distinct()
        val requestedKeys = items.mapTo(HashSet()) { it.collectionId to it.mediaId }
        val initial = dao.getCollectionItemsByCollections(collectionIds)
            .filter { (it.collectionId to it.mediaId) in requestedKeys }
        initial.filterNot { it.syncDirty }.forEach {
            dao.markCollectionItemDirty(it.collectionId, it.mediaId)
        }
        val prepared = dao.getCollectionItemsByCollections(collectionIds)
            .filter { (it.collectionId to it.mediaId) in requestedKeys }
        val now = isoNow()
        val payload = prepared.map { i ->
            RemoteCollectionItem(
                user_id = syncKey,
                collection_id = i.collectionId,
                media_id = i.mediaId,
                is_deleted = i.isDeleted,
                updated_at = now
            )
        }
        transport.postCollectionItems(payload)
        prepared.forEach { dao.clearCollectionItemDirty(it.collectionId, it.mediaId, it.syncRevision) }
    }

    /** Upserts many media rows in a single POST — used by Library multi-select. */
    suspend fun pushMediaBatch(items: List<MediaItemEntity>) {
        if (items.isEmpty()) return
        val ids = items.map { it.id }
        mediaDao.getMediaByIds(ids).filterNot { it.syncDirty }.forEach { mediaDao.markMediaDirty(it.id) }
        // Payload and revision come from the same fresh read. If an edit lands after this read,
        // its incremented revision prevents the successful POST from clearing that newer edit.
        val prepared = mediaDao.getMediaByIds(ids).associateBy { it.id }
        val now = isoNow()
        val payload = prepared.values.map { item ->
            RemoteMediaPush(
                user_id = syncKey,
                media_id = item.id,
                type = item.type,
                state = item.state,
                taste = Taste.normalize(item.taste),
                // Must be sent: without it a soft-delete would be pushed as a live row and
                // the delete would never propagate.
                is_soft_deleted = item.isSoftDeleted,
                last_interaction_date = item.lastInteractionDate ?: now,
                last_state_change_date = item.lastStateChangeDate ?: now,
                date_added = item.dateAdded,
                updated_at = now
            )
        }
        transport.postMediaBatch(payload)
        prepared.values.forEach { mediaDao.clearMediaDirty(it.id, it.syncRevision) }
        val stampedAt = System.currentTimeMillis()
        prepared.keys.forEach { lastBatchPush[it] = stampedAt }
    }

    /**
     * Tombstones titles in the cloud so a delete propagates to the other device.
     * (A plain state push now carries `is_soft_deleted` like every other field, so this is only
     * about the rows the caller chose to tombstone.)
     */
    suspend fun pushMediaDeletes(items: List<MediaItemEntity>) {
        if (items.isEmpty()) return
        val ids = items.map { it.id }
        mediaDao.getMediaByIds(ids).filterNot { it.syncDirty }.forEach { mediaDao.markMediaDirty(it.id) }
        val prepared = mediaDao.getMediaByIds(ids).associateBy { it.id }
        val now = isoNow()
        val payload = prepared.values.map { item ->
            RemoteMediaPush(
                user_id = syncKey,
                media_id = item.id,
                type = item.type,
                state = item.state,
                taste = Taste.normalize(item.taste),
                is_soft_deleted = true,
                last_interaction_date = now,
                last_state_change_date = now,
                date_added = item.dateAdded,
                updated_at = now
            )
        }
        transport.postMediaBatch(payload)
        prepared.values.forEach { mediaDao.clearMediaDirty(it.id, it.syncRevision) }
    }

    suspend fun pushEpisodeBatch(episodes: List<EpisodeEntity>) {
        if (episodes.isEmpty()) return
        val ids = episodes.map { it.uniqueId }
        mediaDao.getEpisodesByIds(ids).filterNot { it.syncDirty }.forEach { mediaDao.markEpisodeDirty(it.uniqueId) }
        val prepared = mediaDao.getEpisodesByIds(ids).associateBy { it.uniqueId }
        val now = isoNow()
        val payload = prepared.values.map { ep ->
            val canonicalShowId = MediaIds.tvShowKey(ep.showId)
            RemoteEpisode(
                user_id = syncKey,
                episode_id = MediaIds.buildCloudEpisodeId(canonicalShowId, ep.seasonNumber, ep.episodeNumber),
                show_id = canonicalShowId,
                season_number = ep.seasonNumber,
                episode_number = ep.episodeNumber,
                is_watched = ep.isWatched,
                watched_date = ep.watchedDate ?: if (ep.isWatched) now else null,
                updated_at = now
            )
        }
        transport.postEpisodeBatch(payload)
        prepared.values.forEach { mediaDao.clearEpisodeDirty(it.uniqueId, it.syncRevision) }
    }

    /** Pushes a local episode toggle directly to the cloud. */
    suspend fun pushEpisodeWatch(showId: String, season: Int, episode: Int, watched: Boolean) = runCatching {
        val now = isoNow()
        val canonicalShowId = MediaIds.tvShowKey(showId)
        val epId = MediaIds.buildCloudEpisodeId(canonicalShowId, season, episode)
        val uniqueId = MediaIds.buildEpisodeUniqueId(canonicalShowId, season, episode)
        mediaDao.getEpisodeByUniqueId(uniqueId)?.takeIf { !it.syncDirty }?.let {
            mediaDao.markEpisodeDirty(uniqueId)
        }
        val local = mediaDao.getEpisodeByUniqueId(uniqueId)
        val pushedRevision = local?.syncRevision
        val payload = RemoteEpisode(
            user_id = syncKey,
            episode_id = epId,
            show_id = canonicalShowId,
            season_number = season,
            episode_number = episode,
            is_watched = local?.isWatched ?: watched,
            watched_date = if (local != null) local.watchedDate else if (watched) now else null,
            updated_at = now
        )

        transport.postEpisode(payload)
        pushedRevision?.let { mediaDao.clearEpisodeDirty(uniqueId, it) }
    }

    /** Pushes a state or taste change after the manager's batch de-duplication check. */
    suspend fun pushMediaUpdate(
        mediaId: String,
        type: String,
        state: String,
        taste: String,
        isStateChange: Boolean,
        dateAdded: String?
    ): Unit? {
        val now = isoNow()
        // The poster and the palette are the Mac's to author. Neither is in the push payload, so
        // this device cannot clear them: a nullable property at its default would otherwise be
        // serialized as an explicit null, which PostgREST writes as "clear this column" —
        // exactly how a phone that had never received the poster erased it.
        mediaDao.getMediaById(mediaId)?.takeIf { !it.syncDirty }?.let {
            mediaDao.markMediaDirty(mediaId)
        }
        val existing = mediaDao.getMediaById(mediaId)
        val payload = RemoteMediaPush(
            user_id = syncKey,
            media_id = mediaId,
            type = existing?.type ?: type,
            state = existing?.state ?: state,
            taste = Taste.normalize(existing?.taste ?: taste),
            is_soft_deleted = existing?.isSoftDeleted ?: false,
            // The row's own edit times, not `now`.
            //
            // Stamping the push time here rewrote the cloud's `last_interaction_date` on every
            // push. The pull then adopted it locally, which made the title look edited since
            // the last sync, so the next sync pushed it again — one title per sync, cycling through
            // whichever was written most recently. `updated_at` is the write time and is the only
            // thing a push should advance.
            last_interaction_date = existing?.lastInteractionDate ?: now,
            last_state_change_date = if (isStateChange) {
                existing?.lastStateChangeDate ?: now
            } else {
                existing?.lastStateChangeDate
            },
            date_added = dateAdded ?: existing?.dateAdded,
            updated_at = now
        )

        transport.postMedia(payload)
        return existing?.let { mediaDao.clearMediaDirty(mediaId, it.syncRevision) }
    }

    suspend fun pushWatchCycles(cycles: List<WatchCycleEntity>) {
        if (cycles.isEmpty()) return
        val dao = db.watchHistoryDao()
        val ids = cycles.map { it.id }
        dao.getCyclesByIds(ids).filterNot { it.syncDirty }.forEach { dao.markCycleDirty(it.id) }
        val prepared = dao.getCyclesByIds(ids)
        val now = isoNow()
        val payload = prepared.map { c ->
            RemoteWatchCycle(
                user_id = syncKey,
                cycle_id = c.id,
                media_id = c.mediaId,
                kind = c.kind,
                started_at = c.startedAt,
                completed_at = c.completedAt,
                state = c.state,
                is_rewatch = c.isRewatch,
                is_complete = c.isComplete,
                scope_episode_ids = c.scopeEpisodeIds,
                is_backfilled = c.isBackfilled,
                updated_at = now
            )
        }
        transport.postWatchCycles(payload)
        prepared.forEach { dao.clearCycleDirty(it.id, it.syncRevision) }
    }

    suspend fun pushWatchEvents(events: List<WatchEventEntity>) {
        if (events.isEmpty()) return
        val dao = db.watchHistoryDao()
        val ids = events.map { it.id }
        dao.getEventsByIds(ids).filterNot { it.syncDirty }.forEach { dao.markEventDirty(it.id) }
        val prepared = dao.getEventsByIds(ids)
        val now = isoNow()
        val payload = prepared.map { e ->
            RemoteWatchEvent(
                user_id = syncKey,
                event_id = e.id,
                cycle_id = e.cycleId,
                media_id = e.mediaId,
                episode_id = e.episodeId,
                watched_at = e.watchedAt,
                source = e.source,
                timezone_identifier = e.timezoneIdentifier,
                runtime_minutes = e.runtimeMinutes,
                voided_at = e.voidedAt,
                deduplication_key = e.deduplicationKey,
                is_backfilled = e.isBackfilled,
                updated_at = now
            )
        }
        transport.postWatchEvents(payload)
        prepared.forEach { dao.clearEventDirty(it.id, it.syncRevision) }
    }

    private fun isoNow(): String = WireTime.now()
}
