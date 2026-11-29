package com.vara.mediatracker.data.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vara.mediatracker.data.model.CollectionEntity
import com.vara.mediatracker.data.model.CollectionItemEntity
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaBadgeEntity
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.ReminderOverrideEntity
import com.vara.mediatracker.data.model.WatchCycleEntity
import com.vara.mediatracker.data.model.WatchEventEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Exercises real on-disk upgrades, rather than opening a current Room database and adding old
 * tables to it. Historical files are created by SupportSQLiteOpenHelper at their declared version,
 * seeded and closed; only then is the current AppDatabase opened with the production migrations.
 *
 * The DDL and identity hashes below are copied from the committed exported schemas in
 * app/schemas/com.vara.mediatracker.data.db.AppDatabase. Opening AppDatabase validates the final
 * schema, while the DAO assertions prove that existing user data survived the whole path.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dbName = "migration-test.db"

    @After
    fun tearDown() {
        context.deleteDatabase(dbName)
    }

    @Test
    fun v2ToCurrent_preservesLibraryEpisodesAndSoftDeletes() {
        val expectedMedia = listOf(
            MediaItemEntity(
                id = "movie_550",
                title = "Fight Club",
                overview = "An insomniac office worker forms an underground fight club.",
                posterUrl = "/poster.jpg",
                backdropUrl = "/backdrop.jpg",
                releaseDate = "1999-10-15",
                type = "Movie",
                state = "Completed",
                taste = "Love",
                customPosterUrl = "file:///custom-poster.jpg",
                isSoftDeleted = false,
                lastInteractionDate = "2026-01-02T03:04:05Z",
                lastStateChangeDate = "2026-01-01T02:03:04Z",
                updatedAt = "2026-01-02T03:04:05Z"
            ),
            MediaItemEntity(
                id = "tv_1399",
                title = "Game of Thrones",
                overview = "Nine noble families fight for control of Westeros.",
                releaseDate = "2011-04-17",
                type = "TV",
                state = "Watching",
                taste = "Like",
                isSoftDeleted = true,
                lastInteractionDate = "2025-12-31T23:59:59Z",
                lastStateChangeDate = "2025-12-30T00:00:00Z",
                updatedAt = "2025-12-31T23:59:59Z"
            )
        )
        val expectedEpisodes = listOf(
            EpisodeEntity(
                uniqueId = "tv_1399_s1_e1",
                showId = "tv_1399",
                seasonNumber = 1,
                episodeNumber = 1,
                name = "Winter Is Coming",
                overview = "A queen arrives in Winterfell.",
                stillPath = "/still.jpg",
                isWatched = true,
                watchedDate = "2025-12-01T20:00:00Z",
                airDate = "2011-04-17",
                runtime = 62,
                updatedAt = "2025-12-01T20:00:00Z"
            ),
            EpisodeEntity(
                uniqueId = "tv_1399_s1_e2",
                showId = "tv_1399",
                seasonNumber = 1,
                episodeNumber = 2,
                name = "The Kingsroad",
                overview = "Varys plots against Daenerys.",
                isWatched = false,
                airDate = "2011-04-24",
                runtime = 56
            )
        )

        createVersionedDatabase(
            version = 2,
            identityHash = "0a6fbdf95d00f94d5f005701e29cee8a",
            schema = listOf(MEDIA_ITEMS_V2_DDL, EPISODES_V2_DDL)
        ) { db ->
            expectedMedia.forEach { insertV2Media(db, it) }
            expectedEpisodes.forEach { insertV2Episode(db, it) }
        }

        withCurrentDatabase(*Migrations.ALL) { migrated ->
            runBlocking {
                val media = migrated.mediaDao().getAllMediaList().sortedBy { it.id }
                val episodes = migrated.mediaDao().getAllEpisodesList().sortedBy { it.uniqueId }

                // Entity equality checks every v2 column, including nullable metadata and the
                // soft-delete tombstone, as well as the NULL defaults for later-added columns.
                assertEquals(expectedMedia.sortedBy { it.id }, media)
                assertEquals(expectedEpisodes.sortedBy { it.uniqueId }, episodes)
                assertEquals(listOf("movie_550"), migrated.mediaDao().getAllActiveMedia().first().map { it.id })

                // Tables introduced after v2 exist and are usable through the current DAOs.
                assertTrue(migrated.badgeDao().observeBadges().first().isEmpty())
                val badge = MediaBadgeEntity(
                    mediaId = "movie_550",
                    badgeLabel = "PREMIERE",
                    isSparkle = true,
                    targetDate = "2026-03-01",
                    computedAt = 1L
                )
                migrated.badgeDao().upsertBadges(listOf(badge))
                assertEquals(badge, migrated.badgeDao().getBadge(badge.mediaId))

                assertTrue(migrated.seasonDao().getAllSeasons().isEmpty())
                assertTrue(migrated.facetLogoDao().observeLogos().first().isEmpty())
                assertTrue(migrated.collectionDao().getAllCollections().isEmpty())
                assertTrue(migrated.collectionDao().getAllCollectionItems().isEmpty())
                assertTrue(migrated.watchHistoryDao().getAllCycles().isEmpty())
                assertTrue(migrated.watchHistoryDao().getAllEvents().isEmpty())
                assertTrue(migrated.reminderOverrideDao().getAll().isEmpty())
            }
        }
    }

    @Test
    fun v13ToCurrent_preservesCollectionsAndMembership() {
        val media = MediaItemEntity(
            id = "movie_550",
            title = "Fight Club",
            overview = "An insomniac office worker forms an underground fight club.",
            type = "Movie",
            state = "Completed",
            taste = "Love",
            nextAiringInstant = null,
            timezone = "America/New_York",
            network = "20th Century Fox",
            genres = "Drama,Thriller",
            language = "en",
            studios = "20th Century Fox",
            providers = "Netflix",
            lastInteractionDate = "2026-01-02T03:04:05Z",
            updatedAt = "2026-01-02T03:04:05Z"
        )
        val collection = CollectionEntity(
            id = "collection-favorites",
            name = "Favorites",
            systemImage = "star",
            notes = "Keep for movie night",
            isPinned = true,
            completedItemIds = listOf("movie_550", "tv_1399"),
            updatedAt = "2026-01-02T03:04:05Z"
        )
        val membership = CollectionItemEntity(
            collectionId = collection.id,
            mediaId = media.id,
            updatedAt = "2026-01-02T03:04:05Z"
        )

        createVersionedDatabase(
            version = 13,
            identityHash = "f2feb0812f33124a31b7a8c4f2113bcf",
            schema = listOf(MEDIA_ITEMS_V13_DDL) + V13_SHARED_SCHEMA
        ) { db ->
            insertV2Media(db, media)
            db.execSQL(
                """
                UPDATE media_items SET
                    nextAiringInstant = ?, timezone = ?, network = ?, genres = ?,
                    language = ?, studios = ?, providers = ?
                WHERE id = ?
                """.trimIndent(),
                arrayOf<Any?>(
                    media.nextAiringInstant, media.timezone, media.network, media.genres,
                    media.language, media.studios, media.providers, media.id
                )
            )
            db.execSQL(
                """
                INSERT INTO collections
                    (id, name, systemImage, notes, isPinned, isSmart, smartRules,
                     completedItemIds, isDeleted, updatedAt)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    collection.id, collection.name, collection.systemImage, collection.notes,
                    if (collection.isPinned) 1 else 0, if (collection.isSmart) 1 else 0,
                    collection.smartRules, collection.completedItemIds.joinToString("\n"),
                    if (collection.isDeleted) 1 else 0, collection.updatedAt
                )
            )
            db.execSQL(
                """
                INSERT INTO collection_items (collectionId, mediaId, isDeleted, updatedAt)
                VALUES (?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    membership.collectionId, membership.mediaId,
                    if (membership.isDeleted) 1 else 0, membership.updatedAt
                )
            )
        }

        withCurrentDatabase(
            *Migrations.ALL.dropWhile { it.startVersion < 13 }.toTypedArray()
        ) { migrated ->
            runBlocking {
                assertEquals(media, migrated.mediaDao().getMediaById(media.id))
                assertEquals(listOf(collection), migrated.collectionDao().getAllCollections())
                assertEquals(listOf(membership), migrated.collectionDao().getAllCollectionItems())
                assertTrue(migrated.watchHistoryDao().getAllCycles().isEmpty())
                assertTrue(migrated.watchHistoryDao().getAllEvents().isEmpty())
                assertTrue(migrated.reminderOverrideDao().getAll().isEmpty())
            }
        }
    }

    @Test
    fun v16ToCurrent_preservesPosterPaletteAndWatchHistory() {
        val media = MediaItemEntity(
            id = "tv_1399",
            title = "Game of Thrones",
            overview = "Nine noble families fight for control of Westeros.",
            posterUrl = "/poster.jpg",
            releaseDate = "2011-04-17",
            type = "TV",
            state = "Watching",
            taste = "Like",
            genres = "Drama,Fantasy",
            language = "en",
            providers = "HBO",
            lastInteractionDate = "2026-01-02T03:04:05Z",
            lastStateChangeDate = "2026-01-01T02:03:04Z",
            dateAdded = "2020-04-19T10:11:12Z",
            updatedAt = "2026-01-02T03:04:05Z",
            themeColorHex = "#112233",
            themeMutedColorHex = "#445566",
            themeSecondaryColorHex = "#778899"
        )
        val cycle = WatchCycleEntity(
            id = "cycle-1",
            mediaId = media.id,
            kind = "tvShow",
            startedAt = "2025-01-01T20:00:00Z",
            state = "active",
            isRewatch = true,
            scopeEpisodeIds = listOf("tv_1399_s1_e1", "tv_1399_s1_e2"),
            updatedAt = "2026-01-02T03:04:05Z"
        )
        val event = WatchEventEntity(
            id = "event-1",
            cycleId = cycle.id,
            mediaId = media.id,
            episodeId = "tv_1399_s1_e1",
            watchedAt = "2026-01-01T20:00:00Z",
            source = "manual",
            timezoneIdentifier = "America/New_York",
            runtimeMinutes = 62,
            deduplicationKey = "tv_1399:tv_1399_s1_e1:2026-01-01T20:00:00Z",
            isBackfilled = true,
            updatedAt = "2026-01-02T03:04:05Z"
        )

        createVersionedDatabase(
            version = 16,
            identityHash = "b54b4c8943efb05d76a1aeb99327796e",
            schema = listOf(MEDIA_ITEMS_V16_DDL) + V13_SHARED_SCHEMA + WATCH_HISTORY_SCHEMA
        ) { db ->
            insertV2Media(db, media)
            db.execSQL(
                """
                UPDATE media_items SET
                    nextAiringInstant = ?, timezone = ?, network = ?, genres = ?,
                    language = ?, studios = ?, providers = ?, dateAdded = ?,
                    themeColorHex = ?, themeMutedColorHex = ?, themeSecondaryColorHex = ?
                WHERE id = ?
                """.trimIndent(),
                arrayOf<Any?>(
                    media.nextAiringInstant, media.timezone, media.network, media.genres,
                    media.language, media.studios, media.providers, media.dateAdded,
                    media.themeColorHex, media.themeMutedColorHex, media.themeSecondaryColorHex,
                    media.id
                )
            )
            db.execSQL(
                """
                INSERT INTO watch_cycles
                    (id, mediaId, kind, startedAt, completedAt, state, isRewatch, isComplete,
                     scopeEpisodeIds, isBackfilled, updatedAt)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    cycle.id, cycle.mediaId, cycle.kind, cycle.startedAt, cycle.completedAt,
                    cycle.state, if (cycle.isRewatch) 1 else 0, if (cycle.isComplete) 1 else 0,
                    cycle.scopeEpisodeIds.joinToString("\n"), if (cycle.isBackfilled) 1 else 0,
                    cycle.updatedAt
                )
            )
            db.execSQL(
                """
                INSERT INTO watch_events
                    (id, cycleId, mediaId, episodeId, watchedAt, source, timezoneIdentifier,
                     runtimeMinutes, voidedAt, deduplicationKey, isBackfilled, updatedAt)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    event.id, event.cycleId, event.mediaId, event.episodeId, event.watchedAt,
                    event.source, event.timezoneIdentifier, event.runtimeMinutes, event.voidedAt,
                    event.deduplicationKey, if (event.isBackfilled) 1 else 0, event.updatedAt
                )
            )
        }

        withCurrentDatabase(
            *Migrations.ALL.dropWhile { it.startVersion < 16 }.toTypedArray()
        ) { migrated ->
            runBlocking {
                assertEquals(media, migrated.mediaDao().getMediaById(media.id))
                assertEquals(listOf(cycle), migrated.watchHistoryDao().getAllCycles())
                assertEquals(listOf(event), migrated.watchHistoryDao().getAllEvents())
                assertTrue(migrated.reminderOverrideDao().getAll().isEmpty())

                val reminder = ReminderOverrideEntity(
                    mediaId = media.id,
                    paused = true,
                    snoozedUntilMillis = 1_767_225_600_000L,
                    skippedReleaseKeys = listOf("tv_1399@2026-04-19", "tv_1399@2026-04-26"),
                    updatedAt = "2026-01-02T03:04:05Z"
                )
                migrated.reminderOverrideDao().upsert(reminder)
                assertEquals(reminder, migrated.reminderOverrideDao().getFor(media.id))
            }
        }
    }

    /**
     * Commits a database at [version] using the supplied exported-schema DDL. The open helper sets
     * PRAGMA user_version, so the subsequent Room open has a real upgrade path to follow.
     */
    private fun createVersionedDatabase(
        version: Int,
        identityHash: String,
        schema: List<String>,
        seed: (SupportSQLiteDatabase) -> Unit
    ) {
        context.deleteDatabase(dbName)
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    schema.forEach(db::execSQL)
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `room_master_table` " +
                            "(`id` INTEGER PRIMARY KEY, `identity_hash` TEXT)"
                    )
                    db.execSQL(
                        "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, ?)",
                        arrayOf<Any?>(identityHash)
                    )
                }

                override fun onUpgrade(
                    db: SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int
                ) {
                    error("A historical fixture must be created, not upgraded")
                }
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(configuration).use { openHelper ->
            openHelper.writableDatabase.use { db ->
                assertEquals(version, db.version)
                seed(db)
            }
        }
    }

    private fun withCurrentDatabase(
        vararg migrations: Migration,
        block: (AppDatabase) -> Unit
    ) {
        val migrated = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*migrations)
            .build()
        try {
            assertEquals(MEDIA_TRACKER_DATABASE_VERSION, migrated.openHelper.writableDatabase.version)
            block(migrated)
        } finally {
            migrated.close()
        }
    }

    private fun insertV2Media(db: SupportSQLiteDatabase, media: MediaItemEntity) {
        val values = ContentValues().apply {
            put("id", media.id)
            put("title", media.title)
            put("overview", media.overview)
            put("posterUrl", media.posterUrl)
            put("backdropUrl", media.backdropUrl)
            put("releaseDate", media.releaseDate)
            put("type", media.type)
            put("state", media.state)
            put("taste", media.taste)
            put("customPosterUrl", media.customPosterUrl)
            put("isSoftDeleted", if (media.isSoftDeleted) 1 else 0)
            put("lastInteractionDate", media.lastInteractionDate)
            put("lastStateChangeDate", media.lastStateChangeDate)
            put("updatedAt", media.updatedAt)
        }
        assertTrue(db.insert("media_items", SQLiteDatabase.CONFLICT_NONE, values) != -1L)
    }

    private fun insertV2Episode(db: SupportSQLiteDatabase, episode: EpisodeEntity) {
        val values = ContentValues().apply {
            put("uniqueId", episode.uniqueId)
            put("showId", episode.showId)
            put("seasonNumber", episode.seasonNumber)
            put("episodeNumber", episode.episodeNumber)
            put("name", episode.name)
            put("overview", episode.overview)
            put("stillPath", episode.stillPath)
            put("isWatched", if (episode.isWatched) 1 else 0)
            put("watchedDate", episode.watchedDate)
            put("airDate", episode.airDate)
            put("runtime", episode.runtime)
            put("updatedAt", episode.updatedAt)
        }
        assertTrue(db.insert("tv_episodes", SQLiteDatabase.CONFLICT_NONE, values) != -1L)
    }

    private companion object {
        // Copied from 2.json. Keep this separate from the later media_items shape: this is the
        // historical schema whose absence previously let the old test silently pass.
        val MEDIA_ITEMS_V2_DDL = """
            CREATE TABLE IF NOT EXISTS `media_items` (
                `id` TEXT NOT NULL, `title` TEXT NOT NULL, `overview` TEXT NOT NULL,
                `posterUrl` TEXT, `backdropUrl` TEXT, `releaseDate` TEXT,
                `type` TEXT NOT NULL, `state` TEXT NOT NULL, `taste` TEXT NOT NULL,
                `customPosterUrl` TEXT, `isSoftDeleted` INTEGER NOT NULL,
                `lastInteractionDate` TEXT, `lastStateChangeDate` TEXT, `updatedAt` TEXT,
                PRIMARY KEY(`id`)
            )
        """.trimIndent()

        val EPISODES_V2_DDL = """
            CREATE TABLE IF NOT EXISTS `tv_episodes` (
                `uniqueId` TEXT NOT NULL, `showId` TEXT NOT NULL,
                `seasonNumber` INTEGER NOT NULL, `episodeNumber` INTEGER NOT NULL,
                `name` TEXT NOT NULL, `overview` TEXT NOT NULL, `stillPath` TEXT,
                `isWatched` INTEGER NOT NULL, `watchedDate` TEXT, `airDate` TEXT,
                `runtime` INTEGER, `updatedAt` TEXT,
                PRIMARY KEY(`uniqueId`)
            )
        """.trimIndent()

        val MEDIA_ITEMS_V13_DDL = """
            CREATE TABLE IF NOT EXISTS `media_items` (
                `id` TEXT NOT NULL, `title` TEXT NOT NULL, `overview` TEXT NOT NULL,
                `posterUrl` TEXT, `backdropUrl` TEXT, `releaseDate` TEXT,
                `type` TEXT NOT NULL, `state` TEXT NOT NULL, `taste` TEXT NOT NULL,
                `customPosterUrl` TEXT, `nextAiringInstant` TEXT, `timezone` TEXT,
                `network` TEXT, `genres` TEXT, `language` TEXT, `studios` TEXT,
                `providers` TEXT, `isSoftDeleted` INTEGER NOT NULL,
                `lastInteractionDate` TEXT, `lastStateChangeDate` TEXT, `updatedAt` TEXT,
                PRIMARY KEY(`id`)
            )
        """.trimIndent()

        val MEDIA_ITEMS_V16_DDL = """
            CREATE TABLE IF NOT EXISTS `media_items` (
                `id` TEXT NOT NULL, `title` TEXT NOT NULL, `overview` TEXT NOT NULL,
                `posterUrl` TEXT, `backdropUrl` TEXT, `releaseDate` TEXT,
                `type` TEXT NOT NULL, `state` TEXT NOT NULL, `taste` TEXT NOT NULL,
                `customPosterUrl` TEXT, `nextAiringInstant` TEXT, `timezone` TEXT,
                `network` TEXT, `genres` TEXT, `language` TEXT, `studios` TEXT,
                `providers` TEXT, `isSoftDeleted` INTEGER NOT NULL,
                `lastInteractionDate` TEXT, `lastStateChangeDate` TEXT, `dateAdded` TEXT,
                `updatedAt` TEXT, `themeColorHex` TEXT, `themeMutedColorHex` TEXT,
                `themeSecondaryColorHex` TEXT,
                PRIMARY KEY(`id`)
            )
        """.trimIndent()

        // Unchanged between exported schemas 13 and 16.
        val V13_SHARED_SCHEMA = listOf(
            """
                CREATE TABLE IF NOT EXISTS `tv_episodes` (
                    `uniqueId` TEXT NOT NULL, `showId` TEXT NOT NULL,
                    `seasonNumber` INTEGER NOT NULL, `episodeNumber` INTEGER NOT NULL,
                    `name` TEXT NOT NULL, `overview` TEXT NOT NULL, `stillPath` TEXT,
                    `isWatched` INTEGER NOT NULL, `watchedDate` TEXT, `airDate` TEXT,
                    `airTime` TEXT, `airstamp` TEXT, `runtime` INTEGER, `updatedAt` TEXT,
                    PRIMARY KEY(`uniqueId`)
                )
            """.trimIndent(),
            "CREATE INDEX IF NOT EXISTS `index_media_items_isSoftDeleted_lastInteractionDate` " +
                "ON `media_items` (`isSoftDeleted`, `lastInteractionDate`)",
            "CREATE INDEX IF NOT EXISTS `index_media_items_state_isSoftDeleted` " +
                "ON `media_items` (`state`, `isSoftDeleted`)",
            "CREATE INDEX IF NOT EXISTS `index_tv_episodes_showId` ON `tv_episodes` (`showId`)",
            """
                CREATE TABLE IF NOT EXISTS `media_badges` (
                    `mediaId` TEXT NOT NULL, `badgeLabel` TEXT NOT NULL,
                    `isSparkle` INTEGER NOT NULL, `targetDate` TEXT, `computedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`mediaId`)
                )
            """.trimIndent(),
            "CREATE INDEX IF NOT EXISTS `index_media_badges_badgeLabel` " +
                "ON `media_badges` (`badgeLabel`)",
            "CREATE INDEX IF NOT EXISTS `index_media_badges_targetDate` " +
                "ON `media_badges` (`targetDate`)",
            """
                CREATE TABLE IF NOT EXISTS `tv_seasons` (
                    `showId` TEXT NOT NULL, `seasonNumber` INTEGER NOT NULL,
                    `episodeCount` INTEGER NOT NULL, `name` TEXT, `airDate` TEXT,
                    `updatedAt` TEXT, PRIMARY KEY(`showId`, `seasonNumber`)
                )
            """.trimIndent(),
            "CREATE INDEX IF NOT EXISTS `index_tv_seasons_showId` ON `tv_seasons` (`showId`)",
            """
                CREATE TABLE IF NOT EXISTS `facet_logos` (
                    `facet` TEXT NOT NULL, `name` TEXT NOT NULL, `logoPath` TEXT NOT NULL,
                    PRIMARY KEY(`facet`, `name`)
                )
            """.trimIndent(),
            """
                CREATE TABLE IF NOT EXISTS `collections` (
                    `id` TEXT NOT NULL, `name` TEXT NOT NULL, `systemImage` TEXT NOT NULL,
                    `notes` TEXT, `isPinned` INTEGER NOT NULL, `isSmart` INTEGER NOT NULL,
                    `smartRules` TEXT, `completedItemIds` TEXT NOT NULL,
                    `isDeleted` INTEGER NOT NULL, `updatedAt` TEXT, PRIMARY KEY(`id`)
                )
            """.trimIndent(),
            "CREATE INDEX IF NOT EXISTS `index_collections_name` ON `collections` (`name`)",
            """
                CREATE TABLE IF NOT EXISTS `collection_items` (
                    `collectionId` TEXT NOT NULL, `mediaId` TEXT NOT NULL,
                    `isDeleted` INTEGER NOT NULL, `updatedAt` TEXT,
                    PRIMARY KEY(`collectionId`, `mediaId`)
                )
            """.trimIndent(),
            "CREATE INDEX IF NOT EXISTS `index_collection_items_collectionId` " +
                "ON `collection_items` (`collectionId`)",
            "CREATE INDEX IF NOT EXISTS `index_collection_items_mediaId` " +
                "ON `collection_items` (`mediaId`)"
        )

        val WATCH_HISTORY_SCHEMA = listOf(
            """
                CREATE TABLE IF NOT EXISTS `watch_cycles` (
                    `id` TEXT NOT NULL, `mediaId` TEXT NOT NULL, `kind` TEXT NOT NULL,
                    `startedAt` TEXT NOT NULL, `completedAt` TEXT, `state` TEXT NOT NULL,
                    `isRewatch` INTEGER NOT NULL, `isComplete` INTEGER NOT NULL,
                    `scopeEpisodeIds` TEXT NOT NULL, `isBackfilled` INTEGER NOT NULL,
                    `updatedAt` TEXT, PRIMARY KEY(`id`)
                )
            """.trimIndent(),
            "CREATE INDEX IF NOT EXISTS `index_watch_cycles_mediaId` " +
                "ON `watch_cycles` (`mediaId`)",
            """
                CREATE TABLE IF NOT EXISTS `watch_events` (
                    `id` TEXT NOT NULL, `cycleId` TEXT NOT NULL, `mediaId` TEXT NOT NULL,
                    `episodeId` TEXT, `watchedAt` TEXT NOT NULL, `source` TEXT NOT NULL,
                    `timezoneIdentifier` TEXT, `runtimeMinutes` INTEGER, `voidedAt` TEXT,
                    `deduplicationKey` TEXT NOT NULL, `isBackfilled` INTEGER NOT NULL,
                    `updatedAt` TEXT, PRIMARY KEY(`id`)
                )
            """.trimIndent(),
            "CREATE INDEX IF NOT EXISTS `index_watch_events_mediaId` " +
                "ON `watch_events` (`mediaId`)",
            "CREATE INDEX IF NOT EXISTS `index_watch_events_cycleId` " +
                "ON `watch_events` (`cycleId`)",
            "CREATE INDEX IF NOT EXISTS `index_watch_events_watchedAt` " +
                "ON `watch_events` (`watchedAt`)"
        )
    }
}
