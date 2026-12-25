package com.vara.mediatracker.data.db

import androidx.room.*
import com.vara.mediatracker.data.model.CollectionConverters
import com.vara.mediatracker.data.model.CollectionEntity
import com.vara.mediatracker.data.model.CollectionItemEntity
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.FacetLogoEntity
import com.vara.mediatracker.data.model.MediaBadgeEntity
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.ReminderOverrideEntity
import com.vara.mediatracker.data.model.TVSeasonEntity
import com.vara.mediatracker.data.model.WatchCycleEntity
import com.vara.mediatracker.data.model.WatchEventEntity
import kotlinx.coroutines.flow.Flow

/**
 * The Room schema version, in one place.
 *
 * Backup validation compares against this instead of a hand-copied literal, so a
 * new migration cannot leave the importer accepting a schema it cannot read.
 */
const val MEDIA_TRACKER_DATABASE_VERSION = 18

@Dao
interface MediaDao {
    @Query("SELECT * FROM media_items WHERE isSoftDeleted = 0 ORDER BY lastInteractionDate DESC")
    fun getAllActiveMedia(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE state = :state AND isSoftDeleted = 0 ORDER BY lastInteractionDate DESC")
    fun getMediaByState(state: String): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
    suspend fun getMediaById(id: String): MediaItemEntity?

    /** Enrichment writes metadata only — never user state/taste or outbox markers. */
    @Query("UPDATE media_items SET title = :title, overview = :overview, posterUrl = :posterUrl, backdropUrl = :backdropUrl, releaseDate = :releaseDate WHERE id = :id")
    suspend fun updateEnrichedMetadata(
        id: String,
        title: String,
        overview: String,
        posterUrl: String?,
        backdropUrl: String?,
        releaseDate: String?
    )

    @Query("SELECT * FROM media_items")
    suspend fun getAllMediaList(): List<MediaItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedia(items: List<MediaItemEntity>)

    /**
     * Local inserts enter the durable outbox. Metadata-only rewrites of an existing clean row keep
     * its markers; an explicitly dirty local rewrite advances the persisted revision.
     */
    @Transaction
    suspend fun upsertMedia(items: List<MediaItemEntity>) {
        if (items.isEmpty()) return
        val current = getMediaByIds(items.map { it.id }).associateBy { it.id }
        insertMedia(items.map { item ->
            val local = current[item.id]
            when {
                local == null && !item.syncDirty -> item.copy(
                    syncDirty = true, syncRevision = item.syncRevision + 1
                )
                local == null -> item
                item.syncDirty -> item.copy(
                    syncDirty = true,
                    syncRevision = maxOf(local.syncRevision + 1, item.syncRevision)
                )
                else -> item.copy(syncDirty = local.syncDirty, syncRevision = local.syncRevision)
            }
        })
    }

    @Transaction
    suspend fun upsertMedia(item: MediaItemEntity) = upsertMedia(listOf(item))

    /**
     * Cloud writes never replace the local outbox markers, and a row edited while the pull was in
     * flight is skipped altogether. The fresh read is inside the transaction for that reason.
     */
    @Transaction
    suspend fun upsertIncomingMedia(items: List<MediaItemEntity>) {
        if (items.isEmpty()) return
        val current = getMediaByIds(items.map { it.id }).associateBy { it.id }
        val applicable = items.mapNotNull { incoming ->
            val local = current[incoming.id]
            when {
                local == null -> incoming
                local.syncDirty -> null
                else -> incoming.copy(syncDirty = local.syncDirty, syncRevision = local.syncRevision)
            }
        }
        insertMedia(applicable)
    }

    /** Metadata enrichment writes only its own columns and cannot undo a concurrent user edit. */
    @Query("UPDATE media_items SET title = :title, overview = :overview, posterUrl = :posterUrl, backdropUrl = :backdropUrl, releaseDate = :releaseDate WHERE id = :id")
    suspend fun updateMediaMetadata(id: String, title: String, overview: String, posterUrl: String?, backdropUrl: String?, releaseDate: String?)

    @Query("UPDATE media_items SET themeColorHex = :primary, themeMutedColorHex = :muted, themeSecondaryColorHex = :secondary WHERE id = :id")
    suspend fun updateThemeColors(id: String, primary: String?, muted: String?, secondary: String?)

    @Query("SELECT * FROM media_items WHERE syncDirty = 1")
    suspend fun getDirtyMedia(): List<MediaItemEntity>

    @Query("UPDATE media_items SET syncDirty = 1, syncRevision = syncRevision + 1 WHERE id = :id")
    suspend fun markMediaDirty(id: String)

    @Query("UPDATE media_items SET syncDirty = 0 WHERE id = :id AND syncRevision = :revision AND syncDirty = 1")
    suspend fun clearMediaDirty(id: String, revision: Long)

    /**
     * State change. Also stamps `lastInteractionDate` — it is the sync conflict key
     * ("last user edit"), so it must move for any user-visible tracking change.
     */
    @Query("UPDATE media_items SET state = :state, lastStateChangeDate = :now, lastInteractionDate = :now, syncDirty = 1, syncRevision = syncRevision + 1 WHERE id = :id")
    suspend fun updateState(id: String, state: String, now: String)

    /** Bulk state change for Library multi-select: one statement instead of N. */
    /** The rows behind [ids], for comparing an incoming page against what is on disk right now. */
    @Query("SELECT * FROM media_items WHERE id IN (:ids)")
    suspend fun getMediaByIds(ids: List<String>): List<MediaItemEntity>

    @Query("UPDATE media_items SET state = :state, lastStateChangeDate = :now, lastInteractionDate = :now, syncDirty = 1, syncRevision = syncRevision + 1 WHERE id IN (:ids)")
    suspend fun updateStateForIds(ids: List<String>, state: String, now: String)

    /**
     * Soft-deletes a title. Rows are kept (tombstoned) so the delete syncs across devices
     * and can be undone; every read already filters `isSoftDeleted = 0`.
     */
    @Query("UPDATE media_items SET isSoftDeleted = 1, lastStateChangeDate = :now, lastInteractionDate = :now, syncDirty = 1, syncRevision = syncRevision + 1 WHERE id = :id")
    suspend fun softDelete(id: String, now: String)

    @Query("UPDATE media_items SET isSoftDeleted = 1, lastStateChangeDate = :now, lastInteractionDate = :now, syncDirty = 1, syncRevision = syncRevision + 1 WHERE id IN (:ids)")
    suspend fun softDeleteForIds(ids: List<String>, now: String)

    /** Puts a soft-deleted row back. The counterpart to [softDelete], for Undo. */
    @Query("UPDATE media_items SET isSoftDeleted = 0, lastStateChangeDate = :now, lastInteractionDate = :now, syncDirty = 1, syncRevision = syncRevision + 1 WHERE id = :id")
    suspend fun restore(id: String, now: String)

    /**
     * Taste change (like/love). Stamps `lastInteractionDate` too — a like is a user edit and
     * the sync keys on it, so without this an Android like never looked newer than the Mac.
     */
    @Query("UPDATE media_items SET taste = :taste, lastInteractionDate = :now, syncDirty = 1, syncRevision = syncRevision + 1 WHERE id = :id")
    suspend fun updateTaste(id: String, taste: String, now: String)

    /** One-off heal: rewrite a legacy taste spelling to its canonical form. */
    @Query("UPDATE media_items SET taste = :canonical WHERE taste = :legacy")
    suspend fun replaceTaste(legacy: String, canonical: String)

    // Episodes
    @Query("SELECT * FROM tv_episodes")
    fun getAllEpisodesFlow(): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM tv_episodes WHERE showId = :showId ORDER BY seasonNumber ASC, episodeNumber ASC")
    fun getEpisodesForShow(showId: String): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM tv_episodes WHERE showId = :showId")
    suspend fun getEpisodesListForShow(showId: String): List<EpisodeEntity>

    @Query("SELECT * FROM tv_episodes WHERE uniqueId = :uniqueId LIMIT 1")
    suspend fun getEpisodeByUniqueId(uniqueId: String): EpisodeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEpisodes(episodes: List<EpisodeEntity>)

    /** Inserts newly discovered episodes without replacing a concurrent tracking row. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNewEpisodes(episodes: List<EpisodeEntity>)

    /** Metadata-only update: network enrichment must never touch watch state or sync markers. */
    @Query(
        """
        UPDATE tv_episodes SET
            name = :name, overview = :overview, stillPath = :stillPath,
            airDate = :airDate, airTime = :airTime, airstamp = :airstamp, runtime = :runtime
        WHERE uniqueId = :uniqueId
        """
    )
    suspend fun updateEpisodeMetadata(
        uniqueId: String,
        name: String,
        overview: String,
        stillPath: String?,
        airDate: String?,
        airTime: String?,
        airstamp: String?,
        runtime: Int?
    )

    /** Metadata-only show schedule update, safe while a user edits watch state. */
    @Query(
        """
        UPDATE media_items
        SET nextAiringInstant = :nextAiringInstant, timezone = :timezone, network = :network
        WHERE id = :id
        """
    )
    suspend fun updateEpisodeSchedule(id: String, nextAiringInstant: String?, timezone: String?, network: String?)

    /** Metadata-only Discovery facets update, safe during concurrent tracking edits. */
    @Query(
        """
        UPDATE media_items
        SET genres = :genres, language = :language, studios = :studios,
            providers = :providers, network = :network
        WHERE id = :id
        """
    )
    suspend fun updateDiscoveryMetadata(
        id: String,
        genres: String,
        language: String,
        studios: String,
        providers: String?,
        network: String?
    )

    @Query("SELECT * FROM tv_episodes WHERE uniqueId IN (:ids)")
    suspend fun getEpisodesByIds(ids: List<String>): List<EpisodeEntity>

    @Transaction
    suspend fun upsertIncomingEpisodes(episodes: List<EpisodeEntity>) {
        if (episodes.isEmpty()) return
        val current = getEpisodesByIds(episodes.map { it.uniqueId }).associateBy { it.uniqueId }
        val applicable = episodes.mapNotNull { incoming ->
            val local = current[incoming.uniqueId]
            when {
                local == null -> incoming
                local.syncDirty -> null
                else -> incoming.copy(syncDirty = local.syncDirty, syncRevision = local.syncRevision)
            }
        }
        upsertEpisodes(applicable)
    }

    @Query("SELECT * FROM tv_episodes WHERE syncDirty = 1")
    suspend fun getDirtyEpisodes(): List<EpisodeEntity>

    @Query("UPDATE tv_episodes SET syncDirty = 1, syncRevision = syncRevision + 1 WHERE uniqueId = :uniqueId")
    suspend fun markEpisodeDirty(uniqueId: String)

    @Query("UPDATE tv_episodes SET syncDirty = 0 WHERE uniqueId = :uniqueId AND syncRevision = :revision AND syncDirty = 1")
    suspend fun clearEpisodeDirty(uniqueId: String, revision: Long)

    /**
     * Deletes rows this show should no longer have, never a watched one.
     *
     * Only used where the list is authoritative (a Thai show, whose episodes come from TVMaze):
     * TMDB's announced-but-unaired entries would otherwise sit in the season and inflate every
     * count derived from rows. A watched row stays even if the new list omits it — a schedule is a
     * suggestion, history is not.
     */
    @Query("DELETE FROM tv_episodes WHERE showId = :showId AND isWatched = 0 AND uniqueId NOT IN (:keepIds)")
    suspend fun pruneUnwatchedEpisodes(showId: String, keepIds: List<String>)

    /**
     * Clears every watched flag for a show — the Android half of "a rewatch starts from scratch".
     *
     * The Mac resets its projection when a cycle begins; this device only ever learned episode
     * state from `user_episodes`, so it kept showing a full season watched while the new cycle sat
     * there beside it. Per-episode un-watches do not travel (a cleared row has no date to compare),
     * so the cycle itself has to do it.
     */
    @Query(
        """
        UPDATE tv_episodes SET isWatched = 0, watchedDate = NULL
        WHERE showId = :showId AND isWatched = 1 AND syncDirty = 0
          AND (watchedDate IS NULL OR watchedDate < :startedAt)
        """
    )
    suspend fun clearEpisodeProjectionBefore(showId: String, startedAt: String)

    @Query("UPDATE tv_episodes SET isWatched = :watched, watchedDate = :watchedDate, syncDirty = 1, syncRevision = syncRevision + 1 WHERE uniqueId = :uniqueId")
    suspend fun setEpisodeWatched(uniqueId: String, watched: Boolean, watchedDate: String?)

    @Query("UPDATE tv_episodes SET isWatched = :watched, watchedDate = :watchedDate, syncDirty = 1, syncRevision = syncRevision + 1 WHERE showId = :showId AND seasonNumber = :seasonNumber")
    suspend fun setSeasonEpisodesWatched(showId: String, seasonNumber: Int, watched: Boolean, watchedDate: String?)

    @Query("UPDATE tv_episodes SET isWatched = :watched, watchedDate = :watchedDate, syncDirty = 1, syncRevision = syncRevision + 1 WHERE showId = :showId")
    suspend fun setAllEpisodesWatched(showId: String, watched: Boolean, watchedDate: String?)

    @Query("UPDATE media_items SET lastInteractionDate = :now, syncDirty = 1, syncRevision = syncRevision + 1 WHERE id = :id")
    suspend fun updateLastInteractionDate(id: String, now: String)

    /**
     * TV shows whose episode metadata is missing or incomplete.
     *
     * Air dates only ever arrived by opening a DetailScreen, which left ~98% of the
     * episode table with no air date and made badge rules that depend on air times
     * unreachable. Ordered by recency so a backfill spends its budget on what the user
     * is most likely looking at.
     *
     * The `nextAiringInstant NOT LIKE '____-__-__T%'` clause re-enriches shows whose
     * stored instant predates the TVMaze ISO format (it used to be a `Date.toString()`
     * value), healing them without re-fetching shows that are already correct.
     */
    @Query(
        """
        SELECT * FROM media_items m
        WHERE m.isSoftDeleted = 0
          AND m.type LIKE '%TV%'
          AND (
            m.nextAiringInstant IS NULL
            OR m.nextAiringInstant NOT LIKE '____-__-__T%'
            OR NOT EXISTS (SELECT 1 FROM tv_episodes e WHERE e.showId = m.id)
            OR EXISTS (SELECT 1 FROM tv_episodes e WHERE e.showId = m.id AND e.airDate IS NULL)
          )
        ORDER BY m.lastInteractionDate DESC
        LIMIT :limit
        """
    )
    suspend fun getShowsNeedingEpisodeEnrichment(limit: Int): List<MediaItemEntity>

    /** Every live TV show, for a forced refresh — the query above only finds incomplete ones. */
    @Query(
        """
        SELECT * FROM media_items
        WHERE isSoftDeleted = 0 AND type LIKE '%TV%'
        ORDER BY lastInteractionDate DESC
        LIMIT :limit
        """
    )
    suspend fun getTvShowsForEnrichment(limit: Int): List<MediaItemEntity>

    /**
     * Titles missing Discovery Hub facets (genres / language / providers). One pass
     * fills them from TMDB details + watch providers; once set the row drops out.
     */
    @Query(
        """
        SELECT * FROM media_items
        WHERE isSoftDeleted = 0
          AND (genres IS NULL OR language IS NULL OR providers IS NULL)
        ORDER BY lastInteractionDate DESC
        LIMIT :limit
        """
    )
    suspend fun getItemsNeedingMetadataEnrichment(limit: Int): List<MediaItemEntity>

    /** Clears cached providers so they are re-fetched for a new region. */
    @Query("UPDATE media_items SET providers = NULL")
    suspend fun clearProviders()

    // --- Used by EpisodeKeyReconciler to rewrite legacy primary keys ---
    @Query("SELECT * FROM tv_episodes")
    suspend fun getAllEpisodesList(): List<EpisodeEntity>

    @Query("DELETE FROM tv_episodes WHERE uniqueId IN (:uniqueIds)")
    suspend fun deleteEpisodesByIds(uniqueIds: List<String>)

    @Query("DELETE FROM tv_episodes WHERE showId IN (:showIds)")
    suspend fun deleteEpisodesByShowIds(showIds: List<String>)

    /**
     * Everything flagged deleted, so the purge can date it itself.
     *
     * The stamps are ISO-8601 and a lexical comparison in SQL would work, but a row whose stamp will
     * not parse has to be left alone rather than guessed at — and that decision belongs in code.
     */
    @Query("SELECT * FROM media_items WHERE isSoftDeleted = 1")
    suspend fun getSoftDeleted(): List<MediaItemEntity>

    @Query("DELETE FROM media_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)
}

@Dao
interface SeasonDao {
    @Query("SELECT * FROM tv_seasons WHERE showId = :showId")
    suspend fun getSeasonsForShow(showId: String): List<TVSeasonEntity>

    @Query("SELECT * FROM tv_seasons")
    suspend fun getAllSeasons(): List<TVSeasonEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSeasons(seasons: List<TVSeasonEntity>)

    /** Season numbers that actually declare an episode count, keyed by season number. */
    @Query("SELECT * FROM tv_seasons WHERE showId = :showId AND episodeCount > 0")
    suspend fun getDeclaredCountsForShow(showId: String): List<TVSeasonEntity>
}

/** Facet logo paths for the Discovery/Library browse surfaces. */
@Dao
interface FacetLogoDao {
    @Query("SELECT * FROM facet_logos")
    fun observeLogos(): Flow<List<FacetLogoEntity>>

    @Query("SELECT logoPath FROM facet_logos WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun logoFor(name: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLogos(logos: List<FacetLogoEntity>)
}

/**
 * Persisted badge state.
 *
 * Reads are Flows so a background recompute pushes straight into any open screen
 * without the UI having to recompute anything.
 */
@Dao
interface BadgeDao {
    @Query("SELECT * FROM media_badges")
    fun observeBadges(): Flow<List<MediaBadgeEntity>>

    @Query("SELECT * FROM media_badges WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getBadge(mediaId: String): MediaBadgeEntity?

    @Query("SELECT * FROM media_badges")
    suspend fun getAllBadges(): List<MediaBadgeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBadges(badges: List<MediaBadgeEntity>)

    @Query("DELETE FROM media_badges")
    suspend fun deleteAllBadges()

    /** Drops rows for titles that no longer exist or were soft deleted. */
    @Query(
        "DELETE FROM media_badges WHERE mediaId NOT IN " +
            "(SELECT id FROM media_items WHERE isSoftDeleted = 0)"
    )
    suspend fun pruneOrphanedBadges()

    @Query("SELECT COUNT(*) FROM media_badges")
    suspend fun badgeCount(): Int
}

/** Collections + membership. Mirrors macOS's `MediaCollection` model. */
@Dao
interface CollectionDao {
    /**
     * All live collections for the UI. Smart collections carry rules rather than stored
     * members; their contents are evaluated in-memory (see `SmartRules`).
     */
    @Query("SELECT * FROM collections WHERE isDeleted = 0 ORDER BY isPinned DESC, name COLLATE NOCASE ASC")
    fun observeCollections(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections")
    suspend fun getAllCollections(): List<CollectionEntity>

    @Query("SELECT * FROM collections WHERE id = :id LIMIT 1")
    suspend fun getCollection(id: String): CollectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollections(collections: List<CollectionEntity>)

    /** Local collection writes enter the outbox before any direct push is attempted. */
    @Transaction
    suspend fun upsertCollections(collections: List<CollectionEntity>) {
        if (collections.isEmpty()) return
        val current = getCollectionsByIds(collections.map { it.id }).associateBy { it.id }
        insertCollections(collections.map { collection ->
            collection.copy(
                syncDirty = true,
                syncRevision = (current[collection.id]?.syncRevision ?: collection.syncRevision) + 1
            )
        })
    }

    @Transaction
    suspend fun upsertCollection(collection: CollectionEntity) = upsertCollections(listOf(collection))

    @Query("SELECT * FROM collections WHERE id IN (:ids)")
    suspend fun getCollectionsByIds(ids: List<String>): List<CollectionEntity>

    @Transaction
    suspend fun upsertIncomingCollections(collections: List<CollectionEntity>) {
        if (collections.isEmpty()) return
        val current = getCollectionsByIds(collections.map { it.id }).associateBy { it.id }
        val applicable = collections.mapNotNull { incoming ->
            val local = current[incoming.id]
            when {
                local == null -> incoming
                local.syncDirty -> null
                else -> incoming.copy(syncDirty = local.syncDirty, syncRevision = local.syncRevision)
            }
        }
        insertCollections(applicable)
    }

    @Query("SELECT * FROM collections WHERE syncDirty = 1")
    suspend fun getDirtyCollections(): List<CollectionEntity>

    @Query("UPDATE collections SET syncDirty = 1, syncRevision = syncRevision + 1 WHERE id = :id")
    suspend fun markCollectionDirty(id: String)

    @Query("UPDATE collections SET syncDirty = 0 WHERE id = :id AND syncRevision = :revision AND syncDirty = 1")
    suspend fun clearCollectionDirty(id: String, revision: Long)

    @Query("SELECT * FROM collection_items")
    suspend fun getAllCollectionItems(): List<CollectionItemEntity>

    @Query("SELECT * FROM collection_items WHERE collectionId = :collectionId AND isDeleted = 0")
    fun observeItems(collectionId: String): Flow<List<CollectionItemEntity>>

    @Query("SELECT * FROM collection_items WHERE isDeleted = 0")
    fun observeAllItems(): Flow<List<CollectionItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollectionItems(items: List<CollectionItemEntity>)

    @Query("SELECT * FROM collection_items WHERE collectionId IN (:collectionIds)")
    suspend fun getCollectionItemsByCollections(collectionIds: List<String>): List<CollectionItemEntity>

    /** Local membership writes are durable even if the process dies before the direct push. */
    @Transaction
    suspend fun upsertCollectionItems(items: List<CollectionItemEntity>) {
        if (items.isEmpty()) return
        val current = getCollectionItemsByCollections(items.map { it.collectionId }.distinct())
            .associateBy { it.collectionId to it.mediaId }
        insertCollectionItems(items.map { item ->
            item.copy(
                syncDirty = true,
                syncRevision = (current[item.collectionId to item.mediaId]?.syncRevision ?: item.syncRevision) + 1
            )
        })
    }

    @Transaction
    suspend fun upsertIncomingCollectionItems(items: List<CollectionItemEntity>) {
        if (items.isEmpty()) return
        val current = getCollectionItemsByCollections(items.map { it.collectionId }.distinct())
            .associateBy { it.collectionId to it.mediaId }
        val applicable = items.mapNotNull { incoming ->
            val local = current[incoming.collectionId to incoming.mediaId]
            when {
                local == null -> incoming
                local.syncDirty -> null
                else -> incoming.copy(syncDirty = local.syncDirty, syncRevision = local.syncRevision)
            }
        }
        insertCollectionItems(applicable)
    }

    @Query("SELECT * FROM collection_items WHERE syncDirty = 1")
    suspend fun getDirtyCollectionItems(): List<CollectionItemEntity>

    @Query("UPDATE collection_items SET syncDirty = 1, syncRevision = syncRevision + 1 WHERE collectionId = :collectionId AND mediaId = :mediaId")
    suspend fun markCollectionItemDirty(collectionId: String, mediaId: String)

    @Query("UPDATE collection_items SET syncDirty = 0 WHERE collectionId = :collectionId AND mediaId = :mediaId AND syncRevision = :revision AND syncDirty = 1")
    suspend fun clearCollectionItemDirty(collectionId: String, mediaId: String, revision: Long)

    @Query("UPDATE collections SET name = :name, updatedAt = :now, syncDirty = 1, syncRevision = syncRevision + 1 WHERE id = :id")
    suspend fun rename(id: String, name: String, now: String)

    /** Tombstone, not a delete: the Mac has to learn the collection is gone. */
    @Query("UPDATE collections SET isDeleted = 1, updatedAt = :now, syncDirty = 1, syncRevision = syncRevision + 1 WHERE id = :id")
    suspend fun softDelete(id: String, now: String)

    /** The undo side of [softDelete]; the row is still there, so nothing has to be rebuilt. */
    @Query("UPDATE collections SET isDeleted = 0, updatedAt = :now, syncDirty = 1, syncRevision = syncRevision + 1 WHERE id = :id")
    suspend fun restore(id: String, now: String)
}

/** Per-title pause/snooze/skip state for release reminders. Local-only by design. */
@Dao
interface ReminderOverrideDao {
    @Query("SELECT * FROM reminder_overrides")
    suspend fun getAll(): List<ReminderOverrideEntity>

    @Query("SELECT * FROM reminder_overrides WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getFor(mediaId: String): ReminderOverrideEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(override: ReminderOverrideEntity)
}

/** Watch history: the per-viewing cycles and the immutable events behind them. */
@Dao
interface WatchHistoryDao {
    @Query("SELECT * FROM watch_events WHERE voidedAt IS NULL ORDER BY watchedAt DESC LIMIT 500")
    fun observeEvents(): Flow<List<WatchEventEntity>>

    @Query("SELECT * FROM watch_cycles ORDER BY startedAt DESC LIMIT 500")
    fun observeCycles(): Flow<List<WatchCycleEntity>>

    @Query("SELECT * FROM watch_cycles")
    suspend fun getAllCycles(): List<WatchCycleEntity>

    @Query("SELECT * FROM watch_events")
    suspend fun getAllEvents(): List<WatchEventEntity>

    @Query("SELECT * FROM watch_cycles WHERE mediaId = :mediaId ORDER BY startedAt DESC")
    suspend fun getCyclesFor(mediaId: String): List<WatchCycleEntity>

    /**
     * The cycle a new watch belongs to: the newest active or paused one.
     *
     * Archived cycles must not be returned: they are settled history, and handing one back
     * made a new watch append to a closed pass instead of opening the next one.
     */
    @Query("SELECT * FROM watch_cycles WHERE mediaId = :mediaId AND state IN ('active', 'paused') ORDER BY startedAt DESC LIMIT 1")
    suspend fun getOpenCycle(mediaId: String): WatchCycleEntity?

    /**
     * Every live event for a title.
     *
     * Exists so the episode id can be compared canonically in Kotlin. SQL compares it literally,
     * and the two clients spell the same episode differently — the Mac's
     * `{show}_{season}_{episode}` against this device's `tv_{show}_s{season}_e{episode}` — so a
     * literal lookup sees two episodes where there is one and the same watch is recorded twice.
     */
    @Query("SELECT * FROM watch_events WHERE mediaId = :mediaId AND voidedAt IS NULL")
    suspend fun getLiveEvents(mediaId: String): List<WatchEventEntity>

    /**
     * Earliest non-voided watch for a title — the Mac's durable `firstWatchedDate`,
     * derived from the shared ledger instead of stored a second time.
     */
    @Query("SELECT MIN(watchedAt) FROM watch_events WHERE mediaId = :mediaId AND voidedAt IS NULL")
    fun observeFirstWatch(mediaId: String): Flow<String?>

    /** Runs after the original viewing, the Mac's denormalized `rewatchCount`. */
    @Query("SELECT COUNT(*) FROM watch_cycles WHERE mediaId = :mediaId AND isRewatch = 1")
    fun observeRewatchCount(mediaId: String): Flow<Int>

    @Query("DELETE FROM watch_cycles WHERE mediaId IN (:mediaIds)")
    suspend fun deleteCyclesFor(mediaIds: List<String>)

    @Query("DELETE FROM watch_events WHERE mediaId IN (:mediaIds)")
    suspend fun deleteEventsFor(mediaIds: List<String>)

    @Query("SELECT * FROM watch_cycles WHERE id IN (:ids)")
    suspend fun getCyclesByIds(ids: List<String>): List<WatchCycleEntity>

    @Query("SELECT * FROM watch_events WHERE id IN (:ids)")
    suspend fun getEventsByIds(ids: List<String>): List<WatchEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCycles(cycles: List<WatchCycleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<WatchEventEntity>)

    /** WatchHistoryRecorder writes local facts; they enter the durable outbox here. */
    @Transaction
    suspend fun upsertCycles(cycles: List<WatchCycleEntity>) {
        if (cycles.isEmpty()) return
        val current = getCyclesByIds(cycles.map { it.id }).associateBy { it.id }
        insertCycles(cycles.map { cycle ->
            cycle.copy(
                syncDirty = true,
                syncRevision = (current[cycle.id]?.syncRevision ?: cycle.syncRevision) + 1
            )
        })
    }

    @Transaction
    suspend fun upsertEvents(events: List<WatchEventEntity>) {
        if (events.isEmpty()) return
        val current = getEventsByIds(events.map { it.id }).associateBy { it.id }
        insertEvents(events.map { event ->
            event.copy(
                syncDirty = true,
                syncRevision = (current[event.id]?.syncRevision ?: event.syncRevision) + 1
            )
        })
    }

    @Transaction
    suspend fun upsertIncomingCycles(cycles: List<WatchCycleEntity>) {
        if (cycles.isEmpty()) return
        val current = getCyclesByIds(cycles.map { it.id }).associateBy { it.id }
        val applicable = cycles.mapNotNull { incoming ->
            val local = current[incoming.id]
            when {
                local == null -> incoming
                local.syncDirty -> null
                else -> incoming.copy(syncDirty = local.syncDirty, syncRevision = local.syncRevision)
            }
        }
        insertCycles(applicable)
    }

    @Transaction
    suspend fun upsertIncomingEvents(events: List<WatchEventEntity>) {
        if (events.isEmpty()) return
        val current = getEventsByIds(events.map { it.id }).associateBy { it.id }
        val applicable = events.mapNotNull { incoming ->
            val local = current[incoming.id]
            when {
                local == null -> incoming
                local.syncDirty -> null
                else -> incoming.copy(syncDirty = local.syncDirty, syncRevision = local.syncRevision)
            }
        }
        insertEvents(applicable)
    }

    @Query("SELECT * FROM watch_cycles WHERE syncDirty = 1")
    suspend fun getDirtyCycles(): List<WatchCycleEntity>

    @Query("SELECT * FROM watch_events WHERE syncDirty = 1")
    suspend fun getDirtyEvents(): List<WatchEventEntity>

    @Query("UPDATE watch_cycles SET syncDirty = 1, syncRevision = syncRevision + 1 WHERE id = :id")
    suspend fun markCycleDirty(id: String)

    @Query("UPDATE watch_events SET syncDirty = 1, syncRevision = syncRevision + 1 WHERE id = :id")
    suspend fun markEventDirty(id: String)

    @Query("UPDATE watch_cycles SET syncDirty = 0 WHERE id = :id AND syncRevision = :revision AND syncDirty = 1")
    suspend fun clearCycleDirty(id: String, revision: Long)

    @Query("UPDATE watch_events SET syncDirty = 0 WHERE id = :id AND syncRevision = :revision AND syncDirty = 1")
    suspend fun clearEventDirty(id: String, revision: Long)
}

@Database(
    entities = [
        MediaItemEntity::class,
        EpisodeEntity::class,
        MediaBadgeEntity::class,
        TVSeasonEntity::class,
        FacetLogoEntity::class,
        CollectionEntity::class,
        CollectionItemEntity::class,
        ReminderOverrideEntity::class,
        WatchCycleEntity::class,
        WatchEventEntity::class
    ],
    version = MEDIA_TRACKER_DATABASE_VERSION,
    exportSchema = true
)
@TypeConverters(CollectionConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao
    abstract fun badgeDao(): BadgeDao
    abstract fun seasonDao(): SeasonDao
    abstract fun facetLogoDao(): FacetLogoDao
    abstract fun collectionDao(): CollectionDao
    abstract fun reminderOverrideDao(): ReminderOverrideDao
    abstract fun watchHistoryDao(): WatchHistoryDao
}