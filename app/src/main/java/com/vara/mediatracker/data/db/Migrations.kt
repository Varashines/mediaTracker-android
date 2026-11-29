package com.vara.mediatracker.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Schema migrations.
 *
 * Added in the same change that introduced `media_badges`, which is the first schema
 * to move beyond v2. The Room schema JSON committed under `app/schemas` is the source
 * of truth for what each version looks like — CI fails if it is regenerated without
 * being committed, so a schema change cannot silently ship without a matching
 * Migration.
 *
 * There is deliberately no fallback here. `fallbackToDestructiveMigration()` is
 * debug-only (see AppContainer), so a missing migration crashes loudly in release
 * instead of discarding a library that was synced from the cloud.
 */
object Migrations {

    /** v2 -> v3: introduces the persisted smart-badge table. */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `media_badges` (
                    `mediaId` TEXT NOT NULL,
                    `badgeLabel` TEXT NOT NULL,
                    `isSparkle` INTEGER NOT NULL,
                    `targetDate` TEXT,
                    `computedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`mediaId`)
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_media_badges_badgeLabel` ON `media_badges` (`badgeLabel`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_media_badges_targetDate` ON `media_badges` (`targetDate`)"
            )
        }
    }

    /** v3 -> v4: per-season metadata so FINALE can use TMDB's declared season length. */
    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `tv_seasons` (
                    `showId` TEXT NOT NULL,
                    `seasonNumber` INTEGER NOT NULL,
                    `episodeCount` INTEGER NOT NULL,
                    `name` TEXT,
                    `airDate` TEXT,
                    `updatedAt` TEXT,
                    PRIMARY KEY(`showId`, `seasonNumber`)
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_tv_seasons_showId` ON `tv_seasons` (`showId`)"
            )
        }
    }

    /** v4 -> v5: episode air time of day, so air dates resolve to real instants. */
    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `tv_episodes` ADD COLUMN `airTime` TEXT")
        }
    }

    /** v5 -> v6: precise next-airing instant sourced from TVMaze. */
    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `media_items` ADD COLUMN `nextAiringInstant` TEXT")
        }
    }

    /**
     * v6 -> v7: TVMaze air-instant parity with macOS.
     *
     * `tv_episodes.airstamp` carries the exact instant; `media_items.timezone` and
     * `media_items.network` let the shared [com.vara.mediatracker.util.AirTimeResolver]
     * interpret a real broadcast airtime and pick the right streaming rule.
     */
    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `tv_episodes` ADD COLUMN `airstamp` TEXT")
            db.execSQL("ALTER TABLE `media_items` ADD COLUMN `timezone` TEXT")
            db.execSQL("ALTER TABLE `media_items` ADD COLUMN `network` TEXT")
        }
    }

    /**
     * v7 -> v8: discovery facets for the Discovery Hub (genres, language, studios,
     * watch providers). Stored as plain columns and backfilled by the metadata worker.
     */
    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `media_items` ADD COLUMN `genres` TEXT")
            db.execSQL("ALTER TABLE `media_items` ADD COLUMN `language` TEXT")
            db.execSQL("ALTER TABLE `media_items` ADD COLUMN `studios` TEXT")
            db.execSQL("ALTER TABLE `media_items` ADD COLUMN `providers` TEXT")
        }
    }

    /**
     * v8 -> v9: indices for the hot read paths.
     *
     * `media_items` is read on every screen with `WHERE isSoftDeleted = 0 ORDER BY
     * lastInteractionDate DESC`; `tv_episodes` is filtered by `showId` for per-show
     * lists, eligibility scans, and the enrichment `NOT EXISTS` subqueries. Purely
     * additive — no rows are touched.
     */
    val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_media_items_isSoftDeleted_lastInteractionDate` " +
                    "ON `media_items` (`isSoftDeleted`, `lastInteractionDate`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_media_items_state_isSoftDeleted` " +
                    "ON `media_items` (`state`, `isSoftDeleted`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_tv_episodes_showId` ON `tv_episodes` (`showId`)"
            )
        }
    }

    /**
     * v9 -> v10: facet logo paths for networks/studios/providers. Purely additive — the
     * metadata worker fills the table as it enriches.
     */
    val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `facet_logos` (
                    `facet` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `logoPath` TEXT NOT NULL,
                    PRIMARY KEY(`facet`, `name`)
                )
                """.trimIndent()
            )
        }
    }

    /**
     * v10 -> v11: force one metadata re-enrichment pass so the new facet logos fill in.
     *
     * `getItemsNeedingMetadataEnrichment` only selects rows whose genres/language/providers
     * are NULL, so an already-enriched library would never re-fetch and the `facet_logos`
     * table would stay empty. Clearing `providers` drops every row back into that query;
     * the worker re-fetches details (region-specific providers included) and writes the
     * logo rows alongside. Self-healing and one-time.
     */
    val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("UPDATE media_items SET providers = NULL")
        }
    }

    /**
     * v11 -> v12: re-enrich once so stored genres are standardized by the shared
     * GenreMapper (matching macOS `cachedGenres`). Same trigger as v11 — clearing
     * `providers` drops every row back into the enrichment query.
     */
    val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("UPDATE media_items SET providers = NULL")
        }
    }

    /**
     * v12 -> v13: collections + membership (mirrors macOS's `MediaCollection`).
     *
     * The table/index SQL is copied verbatim from the generated `13.json` — Room validates
     * the migrated schema against it, so any drift fails at open time.
     */
    val MIGRATION_12_13 = object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `collections` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                    "`systemImage` TEXT NOT NULL, `notes` TEXT, `isPinned` INTEGER NOT NULL, " +
                    "`isSmart` INTEGER NOT NULL, `smartRules` TEXT, `completedItemIds` TEXT NOT NULL, " +
                    "`isDeleted` INTEGER NOT NULL, `updatedAt` TEXT, PRIMARY KEY(`id`))"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_collections_name` ON `collections` (`name`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `collection_items` (`collectionId` TEXT NOT NULL, " +
                    "`mediaId` TEXT NOT NULL, `isDeleted` INTEGER NOT NULL, `updatedAt` TEXT, " +
                    "PRIMARY KEY(`collectionId`, `mediaId`))"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_collection_items_collectionId` ON `collection_items` (`collectionId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_collection_items_mediaId` ON `collection_items` (`mediaId`)")
        }
    }

    /**
     * v13 -> v14: watch history (cycles + events), mirroring macOS's `WatchCycle`/`WatchEvent`.
     *
     * Table/index SQL copied verbatim from the generated `14.json` — Room validates the
     * migrated schema against it, so any drift fails at open time.
     */
    val MIGRATION_13_14 = object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `watch_cycles` (`id` TEXT NOT NULL, `mediaId` TEXT NOT NULL, " +
                    "`kind` TEXT NOT NULL, `startedAt` TEXT NOT NULL, `completedAt` TEXT, " +
                    "`state` TEXT NOT NULL, `isRewatch` INTEGER NOT NULL, `isComplete` INTEGER NOT NULL, " +
                    "`scopeEpisodeIds` TEXT NOT NULL, `isBackfilled` INTEGER NOT NULL, `updatedAt` TEXT, " +
                    "PRIMARY KEY(`id`))"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_watch_cycles_mediaId` ON `watch_cycles` (`mediaId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `watch_events` (`id` TEXT NOT NULL, `cycleId` TEXT NOT NULL, " +
                    "`mediaId` TEXT NOT NULL, `episodeId` TEXT, `watchedAt` TEXT NOT NULL, " +
                    "`source` TEXT NOT NULL, `timezoneIdentifier` TEXT, `runtimeMinutes` INTEGER, " +
                    "`voidedAt` TEXT, `deduplicationKey` TEXT NOT NULL, `isBackfilled` INTEGER NOT NULL, " +
                    "`updatedAt` TEXT, PRIMARY KEY(`id`))"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_watch_events_mediaId` ON `watch_events` (`mediaId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_watch_events_cycleId` ON `watch_events` (`cycleId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_watch_events_watchedAt` ON `watch_events` (`watchedAt`)")
        }
    }

    /**
     * v14 -> v15: a real `dateAdded`.
     *
     * "Recently Added" was ordered by `lastInteractionDate`, so watching or liking a title
     * reordered it (and a metadata refresh rewrote `updatedAt`). Existing rows stay NULL and
     * fall back to the old behaviour until a sync supplies the Mac's `dateAdded`.
     */
    val MIGRATION_14_15 = object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `media_items` ADD COLUMN `dateAdded` TEXT")
        }
    }

    /**
     * v15 -> v16: the Mac's poster palette, carried through sync.
     *
     * Android does not extract colours — the Mac owns that, and a second algorithm here would
     * disagree with it. These three columns are pulled, displayed and pushed back unchanged.
     *
     * Existing rows stay NULL. The one-time colour pull fills them, because the bulk push that put
     * them in the cloud preserved each row's `updated_at` — so the ordinary watermarked pull can
     * never see them.
     */
    val MIGRATION_15_16 = object : Migration(15, 16) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `media_items` ADD COLUMN `themeColorHex` TEXT")
            db.execSQL("ALTER TABLE `media_items` ADD COLUMN `themeMutedColorHex` TEXT")
            db.execSQL("ALTER TABLE `media_items` ADD COLUMN `themeSecondaryColorHex` TEXT")
        }
    }

    /**
     * v16 -> v17: local reminder overrides.
     *
     * `skippedReleaseKeys` is a newline-joined list through `CollectionConverters`, which is the
     * same converter the collection tables already use. Nothing here is synced; this is a
     * device-local preference table.
     */
    val MIGRATION_16_17 = object : Migration(16, 17) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `reminder_overrides` (
                    `mediaId` TEXT NOT NULL,
                    `paused` INTEGER NOT NULL,
                    `snoozedUntilMillis` INTEGER,
                    `skippedReleaseKeys` TEXT NOT NULL,
                    `updatedAt` TEXT,
                    PRIMARY KEY(`mediaId`)
                )
                """.trimIndent()
            )
        }
    }

    /**
     * v17 -> v18: durable local outgoing state for every synced table.
     *
     * Both columns are deliberately device-local and never travel in a cloud payload. Existing
     * rows start clean; subsequent local edits advance the revision and set the dirty flag.
     */
    val MIGRATION_17_18 = object : Migration(17, 18) {
        override fun migrate(db: SupportSQLiteDatabase) {
            val tables = listOf(
                "media_items", "tv_episodes", "collections", "collection_items",
                "watch_cycles", "watch_events"
            )
            for (table in tables) {
                db.execSQL("ALTER TABLE `$table` ADD COLUMN `syncDirty` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `$table` ADD COLUMN `syncRevision` INTEGER NOT NULL DEFAULT 0")
            }
        }
    }

    val ALL: Array<Migration> =
        arrayOf(
            MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7,
            MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12,
            MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16,
            MIGRATION_16_17, MIGRATION_17_18
        )
}
