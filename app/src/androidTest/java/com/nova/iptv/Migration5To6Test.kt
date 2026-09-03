package com.nova.iptv

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.iptv.data.local.NovaDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Migration5To6Test {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        NovaDatabase::class.java,
    )

    @Test
    fun migrationAddsSemanticGenresWithoutChangingProviderFolder() {
        helper.createDatabase(DB_NAME, 5).apply {
            execSQL(
                """
                INSERT INTO vod
                    (id, playlistId, kind, title, year, rating, durationMin, genresCsv,
                     posterUrl, backdropUrl, description, castCsv, director, streamUrl,
                     tmdbId, watchlist, localRating, xtreamId, addedMs, releaseMs)
                VALUES
                    ('vod', 'playlist', 'MOVIE', 'Movie', 2025, '', 0, 'Provider folder',
                     '', '', '', '', '', '', '', 0, 0, '', 0, 0)
                """.trimIndent(),
            )
            close()
        }

        helper.runMigrationsAndValidate(DB_NAME, 6, true, NovaDatabase.MIGRATION_5_6).use { database ->
            database.query("SELECT genresCsv, metadataGenresCsv FROM vod WHERE id = 'vod'").use { cursor ->
                cursor.moveToFirst()
                assertEquals("Provider folder", cursor.getString(0))
                assertEquals("", cursor.getString(1))
            }
        }
    }

    companion object {
        private const val DB_NAME = "migration-genres-test"
    }
}
