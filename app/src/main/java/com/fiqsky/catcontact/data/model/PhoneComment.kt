package com.fiqsky.catcontact.data.model

data class PhoneComment(
    val id: String = "",
    val senderUid: String = "",
    val senderAlias: String = "",
    val isVerified: Boolean = false,
    val text: String = "",
    val timestamp: Long = 0L
)
