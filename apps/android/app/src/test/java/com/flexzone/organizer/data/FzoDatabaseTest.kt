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

    /** Validates that the committed schema (app/schemas/.../1.json) matches the entities. */
    @Test
    fun exportedSchemaV1MatchesEntities() {
        // Room 2.8's helper compares the configured name with the resolved path: use the full path.
        val name = ApplicationProvider.getApplicationContext<Context>()
            .getDatabasePath("migration-test.db").absolutePath
        migrationHelper.createDatabase(name, 1).close()
        migrationHelper.runMigrationsAndValidate(name, FzoDatabase.VERSION, true, *FzoMigrations.ALL)
    }
}
