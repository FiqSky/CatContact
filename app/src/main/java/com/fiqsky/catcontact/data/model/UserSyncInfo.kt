package com.fiqsky.catcontact.data.model

data class UserSyncInfo(
    val lastSync: Long = 0L,
    val totalSynced: Int = 0,
    val alias: String = "",
    val contactSynced: Boolean = false
)
