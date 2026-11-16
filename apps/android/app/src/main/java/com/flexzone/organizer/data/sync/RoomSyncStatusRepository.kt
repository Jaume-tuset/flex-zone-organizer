package com.flexzone.organizer.data.sync

import com.flexzone.organizer.data.local.OutboxDao
import com.flexzone.organizer.data.local.OutboxEntity
import com.flexzone.organizer.domain.model.ConnectionStatus
import com.flexzone.organizer.domain.model.SyncState
import com.flexzone.organizer.domain.repository.SyncStatusRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Sync state derived exclusively from real outbox rows. No fake activity. */
class RoomSyncStatusRepository @Inject constructor(
    outboxDao: OutboxDao,
) : SyncStatusRepository {

    override val syncState: Flow<SyncState> = combine(
        outboxDao.observeCountByStatus(OutboxEntity.STATUS_PENDING),
        outboxDao.observeCountByStatus(OutboxEntity.STATUS_FAILED),
    ) { pending, failed -> ConnectionStatus.syncStateOf(pending, failed) }
        .distinctUntilChanged()
}
