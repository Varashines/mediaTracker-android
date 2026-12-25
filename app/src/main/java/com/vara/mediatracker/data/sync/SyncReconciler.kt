package com.vara.mediatracker.data.sync

import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.Taste
import com.vara.mediatracker.data.model.WatchEventEntity
import com.vara.mediatracker.util.WireTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.DateTimeException
import java.time.Instant

/** The six independently durable pull positions. A null position means a full table pull. */
@Serializable
data class SyncCheckpoints(
    val media: String? = null,
    val episodes: String? = null,
    val collections: String? = null,
    val collectionItems: String? = null,
    val cycles: String? = null,
    val events: String? = null
) {
    init {
        listOf(media, episodes, collections, collectionItems, cycles, events).forEach(::validateCheckpoint)
    }

    val isEmpty: Boolean
        get() = listOf(media, episodes, collections, collectionItems, cycles, events).all { it == null }

    fun forTable(table: SyncTable): String? = when (table) {
        SyncTable.MEDIA -> media
        SyncTable.EPISODES -> episodes
        SyncTable.COLLECTIONS -> collections
        SyncTable.COLLECTION_ITEMS -> collectionItems
        SyncTable.CYCLES -> cycles
        SyncTable.EVENTS -> events
    }

    fun with(table: SyncTable, watermark: String?): SyncCheckpoints {
        val validated = validateCheckpoint(watermark)
        return when (table) {
            SyncTable.MEDIA -> copy(media = validated)
            SyncTable.EPISODES -> copy(episodes = validated)
            SyncTable.COLLECTIONS -> copy(collections = validated)
            SyncTable.COLLECTION_ITEMS -> copy(collectionItems = validated)
            SyncTable.CYCLES -> copy(cycles = validated)
            SyncTable.EVENTS -> copy(events = validated)
        }
    }

    fun encode(): String = checkpointJson.encodeToString(this)

    companion object {
        val EMPTY = SyncCheckpoints()

        /** Keys live in the backup-excluded preferences file, but are not credentials. */
        val storageKeys: Map<SyncTable, String> = mapOf(
            SyncTable.MEDIA to "sync_watermark_media",
            SyncTable.EPISODES to "sync_watermark_episodes",
            SyncTable.COLLECTIONS to "sync_watermark_collections",
            SyncTable.COLLECTION_ITEMS to "sync_watermark_collection_items",
            SyncTable.CYCLES to "sync_watermark_cycles",
            SyncTable.EVENTS to "sync_watermark_events"
        )

        private val checkpointJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        /**
         * Accepts the six-table representation used by the unchanged manual-sync seam, or the
         * legacy single timestamp. Invalid persisted values throw rather than silently resetting a
         * device to a full pull and turning every absent cloud row into an apparent local edit.
         */
        fun decode(value: String?): SyncCheckpoints {
            if (value.isNullOrBlank()) return EMPTY
            return try {
                checkpointJson.decodeFromString<SyncCheckpoints>(value)
            } catch (invalidJson: IllegalArgumentException) {
                legacy(value)
            }
        }

        fun legacy(watermark: String?): SyncCheckpoints {
            val validated = validateCheckpoint(watermark) ?: return EMPTY
            return SyncCheckpoints(
                media = validated,
                episodes = validated,
                collections = validated,
                collectionItems = validated,
                cycles = validated,
                events = validated
            )
        }
    }
}

enum class SyncTable { MEDIA, EPISODES, COLLECTIONS, COLLECTION_ITEMS, CYCLES, EVENTS }

/** A total order within one tenant: server write time, then every primary-key column. */
data class SyncCursor(val updatedAt: String, val primaryKey: List<String>) : Comparable<SyncCursor> {
    init {
        requireNotNull(validateCheckpoint(updatedAt)) { "A sync cursor needs a valid updated_at" }
        require(primaryKey.isNotEmpty() && primaryKey.none { it.isBlank() }) {
            "A sync cursor needs non-blank primary-key values"
        }
    }

    private val instant: Instant = Instant.parse(updatedAt)

    override fun compareTo(other: SyncCursor): Int {
        val byTime = instant.compareTo(other.instant)
        if (byTime != 0) return byTime
        for ((left, right) in primaryKey.zip(other.primaryKey)) {
            val byKey = left.compareTo(right)
            if (byKey != 0) return byKey
        }
        return primaryKey.size.compareTo(other.primaryKey.size)
    }
}

internal data class RemotePage<T>(val rows: List<T>, val watermark: String?)

/**
 * Pure keyset paging, with the HTTP/adapter boundary supplied by the caller. Pages are already
 * decoded and tenant-checked. A bad cursor or a non-advancing page fails closed before its rows can
 * become a durable checkpoint.
 */
internal class KeysetPaginator<T>(
    private val pageSize: Int,
    private val keyOf: (T) -> String,
    private val cursorOf: (T) -> SyncCursor,
    private val fetchPage: suspend (SyncCursor?) -> List<T>
) {
    init { require(pageSize > 0) }

    suspend fun collect(since: String?): RemotePage<T> {
        validateCheckpoint(since)
        val rowsByKey = linkedMapOf<String, T>()
        val cursorsByKey = mutableMapOf<String, SyncCursor>()
        var previousCursor: SyncCursor? = null
        var watermark = since

        while (true) {
            val page = fetchPage(previousCursor)
            val cursors = page.map(cursorOf)
            var prior = previousCursor
            for (cursor in cursors) {
                if (prior != null && cursor <= prior) {
                    throw IllegalStateException("Sync page is not strictly ordered by (updated_at, primary key)")
                }
                prior = cursor
            }

            for ((index, row) in page.withIndex()) {
                val key = keyOf(row)
                val cursor = cursors[index]
                val previousVersion = cursorsByKey[key]
                // A row can move forward while paging and appear again. Keep its newest version,
                // but always advance from the raw page cursor, including overlap-only rows.
                if (previousVersion == null || cursor > previousVersion) {
                    rowsByKey[key] = row
                    cursorsByKey[key] = cursor
                }
                watermark = nextWatermark(watermark, cursor.updatedAt)
            }

            if (page.size < pageSize) break
            previousCursor = cursors.last()
        }
        return RemotePage(rowsByKey.values.toList(), watermark)
    }
}

/** Applies a table first, then atomically replaces only that table's persisted position. */
internal class SyncCheckpointJournal(
    initial: SyncCheckpoints,
    private val persist: (SyncCheckpoints) -> Unit
) {
    var checkpoints: SyncCheckpoints = initial
        private set

    suspend fun advance(table: SyncTable, watermark: String?, apply: suspend () -> Unit) {
        apply()
        val next = checkpoints.with(table, nextWatermark(checkpoints.forTable(table), watermark))
        // A failed commit must abort the pass; the table remains eligible for an idempotent retry.
        persist(next)
        checkpoints = next
    }
}

private fun validateCheckpoint(value: String?): String? {
    if (value.isNullOrBlank()) return null
    try {
        Instant.parse(value)
    } catch (error: DateTimeException) {
        throw IllegalArgumentException("Invalid sync checkpoint: $value", error)
    }
    // Preserve the server's spelling for PostgREST; SyncCursor orders by the parsed instant.
    return value
}

/** Inclusive by design: the next table pull re-reads every row tied at its watermark. */
internal fun nextWatermark(previous: String?, vararg stamps: String?): String? {
    var newestInstant = previous?.let { Instant.parse(it) }
    var advanced = false
    for (stamp in stamps) {
        val validated = validateCheckpoint(stamp) ?: continue
        val instant = Instant.parse(validated)
        if (newestInstant == null || instant > newestInstant) {
            newestInstant = instant
            advanced = true
        }
    }
    val newest = newestInstant ?: return previous
    if (!advanced) return previous
    // Mac backs the watermark off 5 s so an in-flight commit older than the newest
    // observed row isn't skipped by an inclusive gte pull.
    return newest.minusSeconds(5).toString()
}

/**
 * The decisions a sync makes, separated from the store and the wire so they can be exercised as
 * scenarios on the JVM (`SyncReconcilerScenarioTests`, the counterpart of macOS's
 * `CloudSyncScenarioTests`).
 *
 * The rules are shared with macOS:
 *
 *  * a durable dirty revision always goes out and blocks incoming data, independent of clocks or
 *    the pull watermark;
 *  * conflicts are decided on the user-edit time, bounded by the row's write time, so a device
 *    with a fast clock cannot keep its rows permanently newer;
 *  * under a watermark, "absent from the response" means *unchanged*, not missing;
 *  * taste is compared canonically, so a legacy spelling is agreement rather than a conflict;
 *  * the ledger holds one event per viewing, whichever id spelling or clock offset it arrives
 *    with.
 */
object SyncReconciler {

    data class MediaReconcile(
        val outgoing: List<MediaItemEntity>,
        val incoming: List<MediaItemEntity>,
        val conflicts: List<String>
    )

    data class EpisodeReconcile(
        val outgoing: List<EpisodeEntity>,
        val incoming: List<EpisodeEntity>
    )

    data class EventReconcile(
        val outgoing: List<WatchEventEntity>,
        val incoming: List<WatchEventEntity>
    )

    // MARK: - Media

    fun reconcileMedia(
        local: List<MediaItemEntity>,
        remote: List<RemoteMedia>,
        since: String?
    ): MediaReconcile {
        val remoteById = remote.associateBy { it.media_id }
        val localById = local.associateBy { it.id }
        val outgoing = mutableListOf<MediaItemEntity>()
        val incoming = mutableListOf<MediaItemEntity>()
        val conflicts = mutableListOf<String>()

        for (row in local) {
            // A dirty row is an acknowledged local fact, regardless of its device clock. Never
            // let a pull watermark (or a newer cloud stamp) hide or overwrite it.
            if (row.syncDirty) {
                outgoing.add(row)
                continue
            }
            val cloud = remoteById[row.id]
            if (cloud == null) {
                // Under a watermarked fetch, "absent from the response" means *unchanged*, not
                // "not in the cloud" — so only push when this device actually edited the row
                // since the last sync. (With no watermark this is a full pull, where absent
                // really does mean missing.)
                if (isNewerThanWatermark(row, since)) outgoing.add(row)
                continue
            }
            // A differing state/taste *or* a differing soft-delete is a conflict. Without the
            // soft-delete term a delete on the other device was never seen here, so the title
            // simply stayed put.
            val differs = !row.state.equals(cloud.state, true) ||
                Taste.normalize(row.taste) != Taste.normalize(cloud.taste) ||
                row.isSoftDeleted != cloud.is_soft_deleted
            if (differs) {
                conflicts.add(row.title)
                // Compare on the *user-edit* time, mirroring macOS's `syncEditTime`: whichever
                // device edited last wins, capped by the cloud row's write time so a fast clock
                // cannot make an edit permanently newer.
                val localTime = WireTime.parseInstant(row.lastInteractionDate)
                    ?: WireTime.parseInstant(row.lastStateChangeDate)
                val remoteTime = WireTime.remoteEditTime(
                    lastInteraction = WireTime.parseInstant(cloud.last_interaction_date),
                    updatedAt = WireTime.parseInstant(cloud.updated_at)
                )
                if (localTime == null || remoteTime > localTime) {
                    incoming.add(fromRemote(cloud, row))
                } else {
                    outgoing.add(row)
                }
            } else {
                // State and taste agree, but *when* may not.
                //
                // A watch on the other device changes `last_interaction_date` without changing
                // state: every rewatch, and every episode marked while a show is already Active.
                // Comparing only state/taste/soft-delete meant those edits never arrived, which is
                // exactly the "recently watched doesn't consider the Mac" symptom. Timestamps are
                // facts, so the later one wins — no conflict, no pushing back and forth.
                if (row.dateAdded == null && cloud.date_added != null) {
                    // date_added is immutable and one-way: nothing to resolve, just a gap.
                    incoming.add(row.copy(dateAdded = cloud.date_added))
                }
                val localNewest = listOfNotNull(
                    WireTime.parseInstant(row.lastInteractionDate),
                    WireTime.parseInstant(row.lastStateChangeDate)
                ).maxOrNull()
                val remoteNewest = listOfNotNull(
                    WireTime.parseInstant(cloud.last_interaction_date),
                    WireTime.parseInstant(cloud.last_state_change_date)
                ).maxOrNull()
                if (localNewest != null && remoteNewest != null) {
                    if (remoteNewest.after(localNewest)) {
                        incoming.add(fromRemote(cloud, row))
                    } else if (localNewest.after(remoteNewest)) {
                        outgoing.add(row)
                    }
                }
            }
        }
        for (cloud in remote) {
            if (!localById.containsKey(cloud.media_id)) incoming.add(fromRemote(cloud, null))
        }
        return MediaReconcile(outgoing, incoming, conflicts)
    }

    private fun fromRemote(
        remote: RemoteMedia,
        existing: MediaItemEntity?
    ): MediaItemEntity = MediaItemEntity(
        id = remote.media_id,
        title = existing?.title?.takeIf { it != remote.media_id } ?: remote.media_id,
        overview = existing?.overview ?: "",
        posterUrl = existing?.posterUrl,
        backdropUrl = existing?.backdropUrl,
        releaseDate = existing?.releaseDate,
        // Canonicalised: the Mac writes "TV Show", this client "TV", and old rows may say
        // "Series". Every reader should see one spelling regardless of who wrote the row.
        type = MediaIds.canonicalMediaType(remote.type, remote.media_id),
        state = remote.state,
        // Canonical, so a legacy spelling pulled from the cloud heals locally.
        taste = Taste.normalize(remote.taste),
        // Preserve locally-derived discovery metadata: the remote schema carries none of it, and
        // reconstructing without these wiped the TVMaze instant/network and the facets.
        nextAiringInstant = existing?.nextAiringInstant,
        timezone = existing?.timezone,
        network = existing?.network,
        genres = existing?.genres,
        language = existing?.language,
        studios = existing?.studios,
        providers = existing?.providers,
        customPosterUrl = remote.custom_poster_url,
        isSoftDeleted = remote.is_soft_deleted,
        lastInteractionDate = remote.last_interaction_date,
        lastStateChangeDate = remote.last_state_change_date,
        // Keep what we already know; take the cloud's (the Mac's dateAdded) when we don't —
        // that is how rows that predate the column get a real "added" time.
        dateAdded = existing?.dateAdded ?: remote.date_added,
        updatedAt = remote.updated_at,
        // The Mac's palette. Read-only here, and per field: a null remote must not clear a colour
        // this device already holds, and an older Mac path wrote only the primary.
        themeColorHex = remote.theme_color_hex ?: existing?.themeColorHex,
        themeMutedColorHex = remote.theme_muted_color_hex ?: existing?.themeMutedColorHex,
        themeSecondaryColorHex = remote.theme_secondary_color_hex ?: existing?.themeSecondaryColorHex,
        syncDirty = existing?.syncDirty ?: false,
        syncRevision = existing?.syncRevision ?: 0
    )

    // MARK: - Episodes

    fun reconcileEpisodes(
        local: List<EpisodeEntity>,
        remote: List<RemoteEpisode>,
        since: String?
    ): EpisodeReconcile {
        val remoteById = remote.associateBy { MediaIds.canonicalEpisodeIdOrNull(it.episode_id) }
        val outgoing = mutableListOf<EpisodeEntity>()
        val incoming = mutableListOf<EpisodeEntity>()

        val localById = local.associateBy { MediaIds.canonicalEpisodeIdOrNull(it.uniqueId) }
        for (row in local) {
            // Includes an un-watch: isWatched=false and watchedDate=null still carry a durable
            // local revision, so they must go up even when the pull watermark is ahead.
            if (row.syncDirty) {
                outgoing.add(row)
                continue
            }
            val cloud = remoteById[MediaIds.canonicalEpisodeIdOrNull(row.uniqueId)]
            if (cloud == null) {
                // Watermarked fetch: absent means "unchanged", so only push a watch this
                // device made since the last sync.
                if (row.isWatched && changedSince(row.watchedDate, since)) outgoing.add(row)
                continue
            }
            // A corrected watch date counts, not just the flag: it drives the streak and the
            // monthly numbers, and it used to change only on the device it was edited on.
            if (WireTime.episodeNeedsUpdate(
                    isWatched = row.isWatched,
                    remoteIsWatched = cloud.is_watched,
                    watchedDate = WireTime.parseInstant(row.watchedDate),
                    remoteWatchedDate = WireTime.parseInstant(cloud.watched_date)
                )
            ) {
                // A cloud that says unwatched has been cleared deliberately (a rewatch starting
                // elsewhere), and has no date to argue with — so it applies without a comparison.
                // The reverse is not true: this device being unwatched is usually just an episode
                // that was never marked here, and the cloud's watch is the fact.
                if (row.isWatched && !cloud.is_watched) {
                    incoming.add(row.copy(isWatched = false, watchedDate = null))
                    continue
                }
                val localTime = WireTime.parseInstant(row.watchedDate)
                val remoteTime = WireTime.parseInstant(cloud.updated_at)
                if (remoteTime != null && (localTime == null || remoteTime > localTime)) {
                    incoming.add(row.copy(isWatched = cloud.is_watched, watchedDate = cloud.watched_date))
                } else {
                    outgoing.add(row)
                }
            }
        }
        for (cloud in remote) {
            val canonId = MediaIds.canonicalEpisodeIdOrNull(cloud.episode_id) ?: cloud.episode_id
            if (!localById.containsKey(canonId)) {
                incoming.add(
                    EpisodeEntity(
                        uniqueId = canonId,
                        showId = MediaIds.tvShowKey(cloud.show_id),
                        seasonNumber = cloud.season_number,
                        episodeNumber = cloud.episode_number,
                        isWatched = cloud.is_watched,
                        watchedDate = cloud.watched_date,
                        updatedAt = cloud.updated_at
                    )
                )
            }
        }
        return EpisodeReconcile(outgoing, incoming)
    }

    // MARK: - Ledger

    fun reconcileEvents(
        local: List<WatchEventEntity>,
        remote: List<RemoteWatchEvent>,
        since: String?
    ): EventReconcile {
        val remoteById = remote.associateBy { it.event_id }
        val localById = local.associateBy { it.id }
        val outgoing = mutableListOf<WatchEventEntity>()
        val incoming = mutableListOf<WatchEventEntity>()

        for (row in local) {
            if (row.syncDirty) {
                outgoing.add(row)
                continue
            }
            val cloud = remoteById[row.id]
            // Events are immutable facts: push when it carries a void the cloud doesn't (the
            // only forward change), or — under a full pull — when the cloud lacks it entirely.
            // With a watermark, "missing from the response" means unchanged.
            if (cloud != null) {
                if (row.voidedAt != null && cloud.voided_at == null) outgoing.add(row)
            } else if (changedSince(row.updatedAt, since)) {
                outgoing.add(row)
            }
        }
        for (cloud in remote) {
            val row = localById[cloud.event_id]
            if (row == null) {
                // Don't double-log a watch already covered locally: the Mac synthesises an event
                // for a watch that arrives without history, and that copy carries a different
                // dedup key — and, before the ids were canonicalised, a different id spelling.
                if (!hasEquivalentLocalEvent(local, cloud)) {
                    incoming.add(
                        WatchEventEntity(
                            id = cloud.event_id,
                            cycleId = cloud.cycle_id,
                            mediaId = cloud.media_id,
                            episodeId = cloud.episode_id,
                            watchedAt = cloud.watched_at,
                            source = cloud.source,
                            timezoneIdentifier = cloud.timezone_identifier,
                            runtimeMinutes = cloud.runtime_minutes,
                            voidedAt = cloud.voided_at,
                            deduplicationKey = cloud.deduplication_key,
                            isBackfilled = true,
                            updatedAt = cloud.updated_at
                        )
                    )
                }
            } else if (!row.syncDirty && row.voidedAt == null && cloud.voided_at != null) {
                incoming.add(row.copy(
                    voidedAt = cloud.voided_at,
                    updatedAt = cloud.updated_at,
                    syncDirty = row.syncDirty,
                    syncRevision = row.syncRevision
                ))
            }
        }
        return EventReconcile(outgoing, incoming)
    }

    /**
     * True when the ledger already holds this viewing.
     *
     * Episode ids are compared *canonically*: the legacy `{show}_{s}_{e}` and the `tv_…` spellings
     * used to be compared literally, so the same watch — recorded here and pulled back from the
     * Mac — counted as two. Stamps are compared as instants rather than by their date prefix,
     * because a stamp written from local wall-clock time can cross midnight, which is how one
     * viewing came to appear on two days in Year in Review.
     */
    private fun hasEquivalentLocalEvent(
        all: List<WatchEventEntity>,
        remote: RemoteWatchEvent
    ): Boolean {
        val targetEpisode = MediaIds.canonicalEpisodeIdOrNull(remote.episode_id)
        val remoteInstant = WireTime.parseInstant(remote.watched_at) ?: return false
        return all.any { local ->
            local.voidedAt == null && local.mediaId == remote.media_id &&
                MediaIds.canonicalEpisodeIdOrNull(local.episodeId) == targetEpisode &&
                WireTime.parseInstant(local.watchedAt)?.let { WireTime.isSameWatch(it, remoteInstant) } == true
        }
    }

    // MARK: - Shared

    /**
     * Whether a local stamp is newer than the pull watermark.
     *
     * Compares parsed instants, not the raw strings: the watermark comes from
     * `Instant.toString()` (which omits trailing zero fractions) while local stamps carry millis,
     * so a lexicographic compare is wrong.
     */
    fun changedSince(stamp: String?, watermark: String?): Boolean {
        if (watermark.isNullOrBlank()) return true
        val since = WireTime.parseInstant(watermark) ?: return true
        val value = WireTime.parseInstant(stamp) ?: return true
        return value.after(since)
    }

    fun isNewerThanWatermark(local: MediaItemEntity, watermark: String?): Boolean {
        if (watermark.isNullOrBlank()) return true
        val since = WireTime.parseInstant(watermark) ?: return true
        val edited = WireTime.parseInstant(local.lastInteractionDate)
            ?: WireTime.parseInstant(local.lastStateChangeDate)
            ?: WireTime.parseInstant(local.dateAdded)
        // A row with no edit time at all has nothing to say that the cloud is missing. It used to
        // return true, which pushed every undated row on every sync, forever.
        return edited != null && edited.after(since)
    }
}
