package com.fiqsky.catcontact.data.model

data class SearchHistoryItem(
    val normalizedPhone: String,
    val displayName: String?,
    val spamStatus: SpamStatus,
    val searchedAt: Long
)
