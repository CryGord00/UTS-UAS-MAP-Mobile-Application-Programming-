package com.senorita.app.data.local.db

enum class SyncStatus {
    SYNCED,
    PENDING_CREATE,
    PENDING_UPDATE,
    PENDING_DELETE
}

enum class SyncIndicatorState {
    SYNCED,
    SYNCING,
    PENDING,
    OFFLINE
}

data class SyncStatusSummary(
    val state: SyncIndicatorState = SyncIndicatorState.SYNCED,
    val pendingCount: Int = 0,
    val isOnline: Boolean = true,
    val lastSyncedAt: Long? = null
)
