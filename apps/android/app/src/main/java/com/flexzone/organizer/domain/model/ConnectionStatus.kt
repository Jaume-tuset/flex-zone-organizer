package com.flexzone.organizer.domain.model

/** Network reachability as reported by the operating system. */
enum class NetworkState {
    /** A default network exists with internet capability validated by Android. */
    ONLINE,

    /** No validated network. The app must keep working normally. */
    OFFLINE,
}

/**
 * Local synchronization state derived ONLY from real rows in the outbox table.
 * In Sprint 1 nothing enqueues changes, so this is [SyncState.Idle] unless a row exists.
 */
sealed interface SyncState {
    data object Idle : SyncState
    data class Pending(val count: Int) : SyncState
    data class Error(val failedCount: Int, val pendingCount: Int) : SyncState
}

/** Single status shown in the UI. Errors outrank pending work, which outranks plain network state. */
enum class StatusIndicator { ONLINE, OFFLINE, SYNC_PENDING, SYNC_ERROR }

data class ConnectionStatus(
    val network: NetworkState,
    val sync: SyncState,
) {
    val indicator: StatusIndicator
        get() = when (sync) {
            is SyncState.Error -> StatusIndicator.SYNC_ERROR
            is SyncState.Pending -> StatusIndicator.SYNC_PENDING
            SyncState.Idle -> when (network) {
                NetworkState.ONLINE -> StatusIndicator.ONLINE
                NetworkState.OFFLINE -> StatusIndicator.OFFLINE
            }
        }

    companion object {
        fun syncStateOf(pendingCount: Int, failedCount: Int): SyncState = when {
            failedCount > 0 -> SyncState.Error(failedCount, pendingCount)
            pendingCount > 0 -> SyncState.Pending(pendingCount)
            else -> SyncState.Idle
        }
    }
}
