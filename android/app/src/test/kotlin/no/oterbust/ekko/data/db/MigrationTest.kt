package no.oterbust.ekko.data.db

import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation = instrumentation,
        file = instrumentation.targetContext.getDatabasePath("migration-test.db"),
        driver = AndroidSQLiteDriver(),
        databaseClass = EkkoDatabase::class
    )

    @Test
    fun `migrating from 1 to 2 keeps the catalog and adds the listening tables`() = runBlocking {
        helper.createDatabase(1).apply {
            execSQL(
                "INSERT INTO EpisodeEntity (id, era, number, airDate, extra, compilation, " +
                    "description, audioUrl, durationSeconds) VALUES " +
                    "('rr:e1', 'rr', 1, 15418, NULL, 0, 'first', 'https://a.example.test', 3600)"
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(2)

        migrated.prepare("SELECT id FROM EpisodeEntity").use {
            assertTrue(it.step())
            assertEquals("rr:e1", it.getText(0))
        }
        val added = listOf("PlaybackPositionEntity", "ListenEventEntity", "ListeningSessionEntity")
        for (table in added) {
            migrated.prepare("SELECT COUNT(*) FROM $table").use { assertTrue(it.step()) }
        }
        migrated.close()
    }

    @Test
    fun `migrating from 4 to 5 keeps listens and allows one without a date`() = runBlocking {
        helper.createDatabase(4).apply {
            execSQL(
                "INSERT INTO ListenEventEntity (id, episodeId, finishedAt) " +
                    "VALUES ('a', 'rr:e1', 1000)"
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(5)

        migrated.execSQL("INSERT INTO ListenEventEntity (id, episodeId) VALUES ('b', 'rr:e1')")
        migrated.prepare("SELECT COUNT(*), MAX(finishedAt) FROM ListenEventEntity").use {
            assertTrue(it.step())
            assertEquals(2, it.getLong(0))
            assertEquals(1000, it.getLong(1))
        }
        migrated.close()
    }

    @Test
    fun `migrating from 3 to 4 keeps positions, without a sleep timer`() = runBlocking {
        helper.createDatabase(3).apply {
            execSQL(
                "INSERT INTO PlaybackPositionEntity (episodeId, positionMs, updatedAt) " +
                    "VALUES ('rr:e1', 1000, 0)"
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(4)

        migrated.prepare("SELECT stoppedByTimerMs FROM PlaybackPositionEntity").use {
            assertTrue(it.step())
            assertTrue(it.isNull(0))
        }
        migrated.close()
    }

    @Test
    fun `migrating from 2 to 3 keeps positions and adds the lane table`() = runBlocking {
        helper.createDatabase(2).apply {
            execSQL(
                "INSERT INTO PlaybackPositionEntity (episodeId, positionMs, updatedAt) " +
                    "VALUES ('rr:e1', 1000, 0)"
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(3)

        migrated.prepare("SELECT episodeId FROM PlaybackPositionEntity").use {
            assertTrue(it.step())
            assertEquals("rr:e1", it.getText(0))
        }
        migrated.prepare("SELECT COUNT(*) FROM LaneEntity").use { assertTrue(it.step()) }
        migrated.close()
    }

    @Test
    fun `migrating from 5 to 6 adds the extra downloads`() = runBlocking {
        helper.createDatabase(5).close()

        val migrated = helper.runMigrationsAndValidate(6)

        migrated.prepare("SELECT COUNT(*) FROM ExtraDownloadEntity").use { assertTrue(it.step()) }
        migrated.close()
    }

    @Test
    fun `migrating from 6 to 7 adds the photos`() = runBlocking {
        helper.createDatabase(6).close()

        val migrated = helper.runMigrationsAndValidate(7)

        migrated.prepare("SELECT COUNT(*) FROM PhotoEntity").use { assertTrue(it.step()) }
        migrated.close()
    }

    @Test
    fun `migrating from 7 to 8 gives the extras there are the chronological lane`() = runBlocking {
        helper.createDatabase(7).apply {
            execSQL("INSERT INTO ExtraDownloadEntity (episodeId, addedAt) VALUES ('rr:e1', 1000)")
            close()
        }

        val migrated = helper.runMigrationsAndValidate(8)

        migrated.prepare("SELECT lane FROM ExtraDownloadEntity").use {
            assertTrue(it.step())
            assertEquals("CHRONOLOGICAL", it.getText(0))
        }
        migrated.close()
    }
}
