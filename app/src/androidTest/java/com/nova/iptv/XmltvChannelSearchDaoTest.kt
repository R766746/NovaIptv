package com.nova.iptv

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nova.iptv.core.util.SqlLike
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.entity.XmltvChannelEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The "assign EPG" search box: typed `%`, `_` and `\` must match literally in real SQLite. */
@RunWith(AndroidJUnit4::class)
class XmltvChannelSearchDaoTest {
    private lateinit var database: NovaDatabase

    @Before
    fun openDatabase() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            NovaDatabase::class.java,
        ).build()
        runBlocking {
            database.xmltvChannels().upsertAll(
                listOf(
                    XmltvChannelEntity(xmltvId = "bbc1", displayName = "BBC One"),
                    XmltvChannelEntity(xmltvId = "bbc1hd", displayName = "BBC_One HD"),
                    XmltvChannelEntity(xmltvId = "hits", displayName = "100% Hits"),
                    XmltvChannelEntity(xmltvId = "acdc", displayName = "AC\\DC TV"),
                ),
            )
        }
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    private fun search(text: String): List<String> = runBlocking {
        database.xmltvChannels().search(SqlLike.contains(text)).map { it.xmltvId }.sorted()
    }

    @Test
    fun plainTextStillMatchesCaseInsensitively() {
        assertEquals(listOf("bbc1", "bbc1hd"), search("bbc"))
    }

    @Test
    fun underscoreMatchesOnlyALiteralUnderscore() {
        assertEquals(listOf("bbc1hd"), search("_"))
        assertEquals(listOf("bbc1hd"), search("BBC_One"))
    }

    @Test
    fun percentMatchesOnlyALiteralPercent() {
        assertEquals(listOf("hits"), search("%"))
    }

    @Test
    fun backslashMatchesOnlyALiteralBackslash() {
        assertEquals(listOf("acdc"), search("\\"))
    }
}
