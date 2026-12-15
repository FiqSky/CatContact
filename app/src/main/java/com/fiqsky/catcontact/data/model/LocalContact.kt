package com.fiqsky.catcontact.data.model

data class LocalContact(
    val id: String,
    val name: String,
    val rawNumber: String,
    val normalizedNumber: String
)
