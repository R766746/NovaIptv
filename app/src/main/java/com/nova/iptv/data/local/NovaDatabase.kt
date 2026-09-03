package com.nova.iptv.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.nova.iptv.data.local.dao.ChannelDao
import com.nova.iptv.data.local.dao.DiagnosticsDao
import com.nova.iptv.data.local.dao.EpgSourceDao
import com.nova.iptv.data.local.dao.EpisodeDao
import com.nova.iptv.data.local.dao.HistoryDao
import com.nova.iptv.data.local.dao.PlaylistDao
import com.nova.iptv.data.local.dao.ProgramDao
import com.nova.iptv.data.local.dao.RecordingDao
import com.nova.iptv.data.local.dao.VodDao
import com.nova.iptv.data.local.dao.XmltvChannelDao
import com.nova.iptv.data.local.entity.ChannelEntity
import com.nova.iptv.data.local.entity.ChannelFts
import com.nova.iptv.data.local.entity.DiagnosticsEntity
import com.nova.iptv.data.local.entity.EpgSourceEntity
import com.nova.iptv.data.local.entity.EpisodeEntity
import com.nova.iptv.data.local.entity.PlaylistEntity
import com.nova.iptv.data.local.entity.ProgramEntity
import com.nova.iptv.data.local.entity.ProgramFts
import com.nova.iptv.data.local.entity.RecordingEntity
import com.nova.iptv.data.local.entity.VodEntity
import com.nova.iptv.data.local.entity.VodFts
import com.nova.iptv.data.local.entity.WatchHistoryEntity
import com.nova.iptv.data.local.entity.XmltvChannelEntity

@Database(
    entities = [
        PlaylistEntity::class,
        ChannelEntity::class,
        ChannelFts::class,
        ProgramEntity::class,
        ProgramFts::class,
        VodEntity::class,
        VodFts::class,
        EpisodeEntity::class,
        RecordingEntity::class,
        WatchHistoryEntity::class,
        EpgSourceEntity::class,
        XmltvChannelEntity::class,
        DiagnosticsEntity::class,
    ],
    version = 6,
    exportSchema = true,
)
abstract class NovaDatabase : RoomDatabase() {
    abstract fun playlists(): PlaylistDao
    abstract fun channels(): ChannelDao
    abstract fun programs(): ProgramDao
    abstract fun vod(): VodDao
    abstract fun episodes(): EpisodeDao
    abstract fun recordings(): RecordingDao
    abstract fun history(): HistoryDao
    abstract fun epgSources(): EpgSourceDao
    abstract fun xmltvChannels(): XmltvChannelDao
    abstract fun diagnostics(): DiagnosticsDao

    companion object {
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
    }
}
