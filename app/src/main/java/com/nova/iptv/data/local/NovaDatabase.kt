package com.nova.iptv.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.nova.iptv.domain.contract.SecureStorageException
import com.nova.iptv.data.local.dao.ChannelDao
import com.nova.iptv.data.local.dao.ChannelGroupPositionDao
import com.nova.iptv.data.local.dao.ChannelOverrideDao
import com.nova.iptv.data.local.dao.DiagnosticsDao
import com.nova.iptv.data.local.dao.EpgSourceDao
import com.nova.iptv.data.local.dao.VirtualGroupDao
import com.nova.iptv.data.local.dao.EpisodeDao
import com.nova.iptv.data.local.dao.HistoryDao
import com.nova.iptv.data.local.dao.PlaylistDao
import com.nova.iptv.data.local.dao.PlaylistLibraryDao
import com.nova.iptv.data.local.dao.ProgramDao
import com.nova.iptv.data.local.dao.RecordingDao
import com.nova.iptv.data.local.dao.RecordingRuleDao
import com.nova.iptv.data.local.dao.SeriesRecordingRuleDao
import com.nova.iptv.data.local.dao.ProgramReminderDao
import com.nova.iptv.data.local.dao.VodDao
import com.nova.iptv.data.local.dao.XmltvChannelDao
import com.nova.iptv.data.local.entity.ChannelEntity
import com.nova.iptv.data.local.entity.ChannelFts
import com.nova.iptv.data.local.entity.ChannelGroupPositionEntity
import com.nova.iptv.data.local.entity.ChannelOverrideEntity
import com.nova.iptv.data.local.entity.DiagnosticsEntity
import com.nova.iptv.data.local.entity.EpgSourceEntity
import com.nova.iptv.data.local.entity.EpisodeEntity
import com.nova.iptv.data.local.entity.PlaylistEntity
import com.nova.iptv.data.local.entity.PlaylistLibraryEntity
import com.nova.iptv.data.local.entity.PlaylistLibrarySourceEntity
import com.nova.iptv.data.local.entity.ProgramEntity
import com.nova.iptv.data.local.entity.ProgramFts
import com.nova.iptv.data.local.entity.RecordingEntity
import com.nova.iptv.data.local.entity.RecordingRuleEntity
import com.nova.iptv.data.local.entity.SeriesRecordingRuleEntity
import com.nova.iptv.data.local.entity.ProgramReminderEntity
import com.nova.iptv.data.local.entity.VirtualGroupChannelEntity
import com.nova.iptv.data.local.entity.VirtualGroupEntity
import com.nova.iptv.data.local.entity.VodEntity
import com.nova.iptv.data.local.entity.VodFts
import com.nova.iptv.data.local.entity.WatchHistoryEntity
import com.nova.iptv.data.local.entity.XmltvChannelEntity

@Database(
    entities = [
        PlaylistEntity::class,
        PlaylistLibraryEntity::class,
        PlaylistLibrarySourceEntity::class,
        ChannelEntity::class,
        ChannelFts::class,
        ChannelOverrideEntity::class,
        ChannelGroupPositionEntity::class,
        VirtualGroupEntity::class,
        VirtualGroupChannelEntity::class,
        ProgramEntity::class,
        ProgramFts::class,
        VodEntity::class,
        VodFts::class,
        EpisodeEntity::class,
        RecordingEntity::class,
        RecordingRuleEntity::class,
        SeriesRecordingRuleEntity::class,
        ProgramReminderEntity::class,
        WatchHistoryEntity::class,
        EpgSourceEntity::class,
        XmltvChannelEntity::class,
        DiagnosticsEntity::class,
    ],
    version = 18,
    exportSchema = true,
)
abstract class NovaDatabase : RoomDatabase() {
    abstract fun playlists(): PlaylistDao
    abstract fun playlistLibraries(): PlaylistLibraryDao
    abstract fun channels(): ChannelDao
    abstract fun channelOverrides(): ChannelOverrideDao
    abstract fun channelGroupPositions(): ChannelGroupPositionDao
    abstract fun virtualGroups(): VirtualGroupDao
    abstract fun programs(): ProgramDao
    abstract fun vod(): VodDao
    abstract fun episodes(): EpisodeDao
    abstract fun recordings(): RecordingDao
    abstract fun recordingRules(): RecordingRuleDao
    abstract fun seriesRecordingRules(): SeriesRecordingRuleDao
    abstract fun reminders(): ProgramReminderDao
    abstract fun history(): HistoryDao
    abstract fun epgSources(): EpgSourceDao
    abstract fun xmltvChannels(): XmltvChannelDao
    abstract fun diagnostics(): DiagnosticsDao

    companion object {
        /**
         * Every migration, in order, exactly as the app registers them (`DatabaseModule`).
         * `Migration1To17Test` runs this same list from schema 1, so a step added to the chain
         * but forgotten here, or the reverse, fails a test instead of a user's upgrade.
         */
        fun migrations(
            storeLegacyPassword: (playlistId: String, password: String) -> Unit,
        ): Array<Migration> = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            migration6To7(storeLegacyPassword),
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
            MIGRATION_11_12,
            MIGRATION_12_13,
            MIGRATION_13_14,
            MIGRATION_14_15,
            MIGRATION_15_16,
            MIGRATION_16_17,
            MIGRATION_17_18,
        )

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE programs ADD COLUMN sourceId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE programs ADD COLUMN syncToken TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_programs_sourceId_syncToken " +
                        "ON programs(sourceId, syncToken)",
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE vod ADD COLUMN addedMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_vod_addedMs ON vod(addedMs)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE vod ADD COLUMN releaseMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE episodes ADD COLUMN airMs INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE programs ADD COLUMN subTitle TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE programs ADD COLUMN episode TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE programs ADD COLUMN rating TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE programs ADD COLUMN categoriesCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE programs SET categoriesCsv = category WHERE category != ''")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE vod ADD COLUMN metadataGenresCsv TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * Removes the legacy password column after durably moving every value to
         * secure storage. [storeLegacyPassword] must throw if it cannot secure a
         * non-empty password so Room rolls the migration back without data loss.
         */
        fun migration6To7(
            storeLegacyPassword: (playlistId: String, password: String) -> Unit,
        ) = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.query("SELECT id, passwordEnc FROM playlists WHERE passwordEnc != ''").use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow("id")
                    val passwordColumn = cursor.getColumnIndexOrThrow("passwordEnc")
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(idColumn)
                        val password = cursor.getString(passwordColumn)
                        try {
                            storeLegacyPassword(id, password)
                        } catch (e: SecureStorageException) {
                            throw e
                        } catch (t: Throwable) {
                            throw SecureStorageException("Failed to secure legacy password for playlist $id", t)
                        }
                    }
                }
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playlists_new (
                        pk INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        id TEXT NOT NULL,
                        name TEXT NOT NULL,
                        type TEXT NOT NULL,
                        url TEXT NOT NULL,
                        username TEXT NOT NULL,
                        epgUrl TEXT NOT NULL,
                        userAgent TEXT NOT NULL,
                        referrer TEXT NOT NULL,
                        lastUpdate INTEGER NOT NULL,
                        autoUpdate INTEGER NOT NULL,
                        updateIntervalHours INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO playlists_new (
                        pk, id, name, type, url, username, epgUrl, userAgent,
                        referrer, lastUpdate, autoUpdate, updateIntervalHours
                    )
                    SELECT
                        pk, id, name, type, url, username, epgUrl, userAgent,
                        referrer, lastUpdate, autoUpdate, updateIntervalHours
                    FROM playlists
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE playlists")
                db.execSQL("ALTER TABLE playlists_new RENAME TO playlists")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_playlists_id ON playlists(id)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS program_reminders (
                        pk INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        id TEXT NOT NULL,
                        channelId TEXT NOT NULL,
                        programId TEXT NOT NULL,
                        title TEXT NOT NULL,
                        channelName TEXT NOT NULL,
                        startMs INTEGER NOT NULL,
                        notifyAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_program_reminders_id " +
                        "ON program_reminders(id)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_program_reminders_notifyAtMs " +
                        "ON program_reminders(notifyAtMs)",
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS channel_overrides (
                        channelId TEXT NOT NULL,
                        playlistId TEXT NOT NULL,
                        displayName TEXT NOT NULL,
                        customGroupName TEXT NOT NULL,
                        updatedAtMs INTEGER NOT NULL,
                        PRIMARY KEY(channelId)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_channel_overrides_playlistId " +
                        "ON channel_overrides(playlistId)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_channel_overrides_customGroupName " +
                        "ON channel_overrides(customGroupName)",
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS recording_rules (
                        pk INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        id TEXT NOT NULL,
                        channelId TEXT NOT NULL,
                        channelName TEXT NOT NULL,
                        title TEXT NOT NULL,
                        anchorStartMs INTEGER NOT NULL,
                        durationMinutes INTEGER NOT NULL,
                        recurrence TEXT NOT NULL,
                        nextStartMs INTEGER NOT NULL,
                        enabled INTEGER NOT NULL,
                        createdAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_recording_rules_id " +
                        "ON recording_rules(id)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_recording_rules_enabled " +
                        "ON recording_rules(enabled)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_recording_rules_nextStartMs " +
                        "ON recording_rules(nextStartMs)",
                )
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recordings ADD COLUMN ruleId TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_recordings_ruleId ON recordings(ruleId)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS series_recording_rules (
                        pk INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        id TEXT NOT NULL,
                        channelId TEXT NOT NULL,
                        channelName TEXT NOT NULL,
                        seriesTitle TEXT NOT NULL,
                        matchKey TEXT NOT NULL,
                        nextStartMs INTEGER NOT NULL,
                        lastHandledStartMs INTEGER NOT NULL,
                        enabled INTEGER NOT NULL,
                        createdAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_series_recording_rules_id " +
                        "ON series_recording_rules(id)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_series_recording_rules_channelId_matchKey " +
                        "ON series_recording_rules(channelId, matchKey)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_series_recording_rules_enabled " +
                        "ON series_recording_rules(enabled)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_series_recording_rules_nextStartMs " +
                        "ON series_recording_rules(nextStartMs)",
                )
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE recordings ADD COLUMN failureReason TEXT NOT NULL DEFAULT 'NONE'",
                )
                db.execSQL("ALTER TABLE recordings ADD COLUMN retryCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE recordings ADD COLUMN failedAtMs INTEGER NOT NULL DEFAULT 0")
                // Older failed rows have no trustworthy diagnostic. Keep the value explicit.
                db.execSQL("UPDATE recordings SET failureReason = 'UNKNOWN' WHERE status = 'FAILED'")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Room removes the old content-sync triggers in onPreMigrate and
                // recreates them in onPostMigrate. Rebuild the virtual tables so
                // existing rows immediately benefit from Unicode tokenization and
                // the 2/3/4-character prefix indexes used by type-ahead search.
                db.execSQL("DROP TABLE IF EXISTS channel_fts")
                db.execSQL("DROP TABLE IF EXISTS program_fts")
                db.execSQL("DROP TABLE IF EXISTS vod_fts")
                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS channel_fts USING " +
                        "FTS4(name TEXT NOT NULL, groupName TEXT NOT NULL, " +
                        "tokenize=unicode61, content=`channels`, prefix=`2,3,4`)",
                )
                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS program_fts USING " +
                        "FTS4(title TEXT NOT NULL, description TEXT NOT NULL, " +
                        "tokenize=unicode61, content=`programs`, prefix=`2,3,4`)",
                )
                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS vod_fts USING " +
                        "FTS4(title TEXT NOT NULL, description TEXT NOT NULL, " +
                        "tokenize=unicode61, content=`vod`, prefix=`2,3,4`)",
                )
                db.execSQL("INSERT INTO channel_fts(channel_fts) VALUES('rebuild')")
                db.execSQL("INSERT INTO program_fts(program_fts) VALUES('rebuild')")
                db.execSQL("INSERT INTO vod_fts(vod_fts) VALUES('rebuild')")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE recordings ADD COLUMN lastProgressAtMs INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE playlists ADD COLUMN enabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL(
                    "ALTER TABLE playlists ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 2147483647",
                )
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playlist_libraries (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playlist_library_sources (
                        libraryId TEXT NOT NULL,
                        playlistId TEXT NOT NULL,
                        position INTEGER NOT NULL,
                        PRIMARY KEY(libraryId, playlistId),
                        FOREIGN KEY(libraryId) REFERENCES playlist_libraries(id) ON DELETE CASCADE,
                        FOREIGN KEY(playlistId) REFERENCES playlists(id) ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_playlist_library_sources_playlistId " +
                        "ON playlist_library_sources(playlistId)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_playlist_library_sources_libraryId_position " +
                        "ON playlist_library_sources(libraryId, position)",
                )
            }
        }

        /**
         * Replaces the single-column programs(channelId) index with (channelId, startMs).
         *
         * Guide, now/next and per-channel schedule queries all filter on channelId and order or
         * range on startMs. With only channelId indexed SQLite had to sort each channel's rows
         * (`USE TEMP B-TREE FOR ORDER BY`). Measured on a ~1M-programme database: guide window
         * 121 ms -> 45 ms, next-programme 62 us -> 11 us, +3% file size, no ingest slowdown.
         * Index-only change: no rows are
         * touched by the index swap, and the build is a one-off cost on the first launch after
         * the update.
         *
         * Also removes rows orphaned by earlier playlist deletions (plan item C3): until
         * deletePlaylistRows existed, deleting a playlist left its channel positions and
         * virtual-group memberships behind (neither has a foreign key to playlists), so virtual
         * groups counted channels that no longer existed. Only rows whose playlist is gone are removed. Rows for
         * channels that merely dropped out of a refresh are kept on purpose.
         */
        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS index_programs_channelId")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_programs_channelId_startMs " +
                        "ON programs(channelId, startMs)",
                )

                for (table in listOf("channel_group_positions", "virtual_group_channels")) {
                    db.execSQL("DELETE FROM $table WHERE playlistId NOT IN (SELECT id FROM playlists)")
                }
            }
        }

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE channel_overrides ADD COLUMN customNumber INTEGER DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_channel_overrides_customNumber ON channel_overrides(customNumber)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS channel_group_positions (
                        playlistId TEXT NOT NULL,
                        groupName TEXT NOT NULL,
                        channelId TEXT NOT NULL,
                        position INTEGER NOT NULL,
                        PRIMARY KEY(playlistId, groupName, channelId)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_channel_group_positions_playlistId_groupName " +
                        "ON channel_group_positions(playlistId, groupName)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_channel_group_positions_channelId " +
                        "ON channel_group_positions(channelId)",
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS virtual_groups (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        sortOrder INTEGER NOT NULL,
                        createdAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_virtual_groups_sortOrder ON virtual_groups(sortOrder)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS virtual_group_channels (
                        groupId TEXT NOT NULL,
                        channelId TEXT NOT NULL,
                        playlistId TEXT NOT NULL,
                        position INTEGER NOT NULL,
                        addedAtMs INTEGER NOT NULL,
                        PRIMARY KEY(groupId, channelId),
                        FOREIGN KEY(groupId) REFERENCES virtual_groups(id) ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_virtual_group_channels_groupId ON virtual_group_channels(groupId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_virtual_group_channels_channelId ON virtual_group_channels(channelId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_virtual_group_channels_playlistId ON virtual_group_channels(playlistId)")
            }
        }
    }
}
