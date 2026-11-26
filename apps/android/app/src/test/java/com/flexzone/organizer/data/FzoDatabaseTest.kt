package com.flexzone.organizer.data

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flexzone.organizer.data.local.FzoDatabase
import com.flexzone.organizer.data.local.FzoMigrations
import com.flexzone.organizer.data.local.OutboxEntity
import com.flexzone.organizer.data.sync.RoomSyncStatusRepository
import com.flexzone.organizer.domain.model.SyncState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FzoDatabaseTest {

    private lateinit var db: FzoDatabase

    @get:Rule
    val migrationHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        FzoDatabase::class.java,
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, FzoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = db.close()

    private fun entry(id: String, createdAt: Long = 1L) = OutboxEntity(
        id = id,
        entityType = "test",
        entityId = "e-$id",
        operation = OutboxEntity.OPERATION_UPSERT,
        payloadJson = null,
        baseVersion = null,
        createdAtEpochMs = createdAt,
    )

    @Test
    fun databaseInitializesEmpty() = runTest {
        assertEquals(0, db.outboxDao().observeCountByStatus(OutboxEntity.STATUS_PENDING).first())
        assertEquals(emptyList<OutboxEntity>(), db.outboxDao().nextPending(10))
    }

    @Test
    fun enqueueIsIdempotentById() = runTest {
        val dao = db.outboxDao()
        dao.enqueue(entry("1"))
        val secondInsert = dao.enqueue(entry("1"))
        assertEquals(-1L, secondInsert)
        assertEquals(1, dao.observeCountByStatus(OutboxEntity.STATUS_PENDING).first())
    }

    @Test
    fun syncStatusRepositoryReflectsRealOutboxRows() = runTest {
        val dao = db.outboxDao()
        val repo = RoomSyncStatusRepository(dao)
        assertEquals(SyncState.Idle, repo.syncState.first())

        dao.enqueue(entry("a", createdAt = 1))
        dao.enqueue(entry("b", createdAt = 2))
        assertEquals(SyncState.Pending(2), repo.syncState.first())
        assertEquals(listOf("a", "b"), dao.nextPending(10).map { it.id })

        dao.markFailed("a", errorCode = "HTTP_500")
        assertEquals(SyncState.Error(failedCount = 1, pendingCount = 1), repo.syncState.first())

        dao.remove("a")
        dao.remove("b")
        assertEquals(SyncState.Idle, repo.syncState.first())
    }

    /** A schedule saved under v2 survives the v2→v3 upgrade, with the new columns empty. */
    @Test
    fun migratesFromV2ToV3KeepingSchedules() {
        val name = ApplicationProvider.getApplicationContext<Context>().getDatabasePath("migration-v2.db").absolutePath
        migrationHelper.createDatabase(name, 2).use { v2 ->
            v2.execSQL(
                "INSERT INTO work_schedule (id, work_date, start_time, end_time, assignee, yard_label, position_label, " +
                    "notes, source_image_id, version, updated_at, deleted_at) " +
                    "VALUES ('s1', '2026-11-27', '07:30', '15:00', NULL, 'Norte', NULL, NULL, NULL, 1, 1, NULL)",
            )
        }
        migrationHelper.runMigrationsAndValidate(name, 3, true, *FzoMigrations.ALL).use { v3 ->
            v3.query("SELECT yard_label, access_code_enc FROM work_schedule WHERE id = 's1'").use { c ->
                c.moveToFirst()
                assertEquals("Norte", c.getString(0))
                assertTrue(c.isNull(1))
            }
        }
    }

    /**
     * Creates a v1 database (Sprint 1 schema), stores a row, migrates to the current
     * version and validates against the committed schema JSON. Proves no data loss.
     */
    @Test
    fun migratesFromV1ToCurrentKeepingData() {
        // Room 2.8's helper compares the configured name with the resolved path: use the full path.
        val name = ApplicationProvider.getApplicationContext<Context>()
            .getDatabasePath("migration-test.db").absolutePath
        migrationHelper.createDatabase(name, 1).use { v1 ->
            v1.execSQL(
                "INSERT INTO sync_outbox (id, entity_type, entity_id, operation, payload_json, base_version, " +
                    "created_at, attempt_count, last_error_code, status) " +
                    "VALUES ('keep-me', 't', 'e', 'UPSERT', NULL, NULL, 1, 0, NULL, 'PENDING')",
            )
        }
        val migrated = migrationHelper.runMigrationsAndValidate(name, FzoDatabase.VERSION, true, *FzoMigrations.ALL)
        migrated.query("SELECT id FROM sync_outbox").use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals("keep-me", c.getString(0))
        }
        migrated.query("SELECT COUNT(*) FROM work_schedule").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        migrated.query("SELECT access_code_enc, vehicle_label FROM work_schedule").close() // v3 columns exist
        migrated.query("SELECT COUNT(*) FROM delivery_stop").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) } // v4
        migrated.close()
    }
}
