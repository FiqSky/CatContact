package com.fiqsky.catcontact.data.model

sealed class SyncState {
    data object Idle : SyncState()

    data class Syncing(
        val syncedCount: Int,
        val totalCount: Int
    ) : SyncState() {
        val progressPercent: Int
            get() = if (totalCount > 0) ((syncedCount * 100) / totalCount).coerceIn(0, 100) else 0
    }

    data class Success(
        val uploadedCount: Int,
        val totalContacts: Int,
        val timestamp: Long
    ) : SyncState()

    data class Error(val message: String) : SyncState()
}
