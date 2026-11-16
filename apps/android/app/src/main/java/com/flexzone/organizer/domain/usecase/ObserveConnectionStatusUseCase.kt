package com.flexzone.organizer.domain.usecase

import com.flexzone.organizer.domain.model.ConnectionStatus
import com.flexzone.organizer.domain.repository.NetworkMonitor
import com.flexzone.organizer.domain.repository.SyncStatusRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

class ObserveConnectionStatusUseCase @Inject constructor(
    private val networkMonitor: NetworkMonitor,
    private val syncStatusRepository: SyncStatusRepository,
) {
    operator fun invoke(): Flow<ConnectionStatus> =
        combine(networkMonitor.networkState, syncStatusRepository.syncState, ::ConnectionStatus)
            .distinctUntilChanged()
}
