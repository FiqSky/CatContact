package com.fiqsky.catcontact.ui.search

import com.fiqsky.catcontact.data.model.PhoneLookupResult

sealed class SearchUiState {
    data object Idle : SearchUiState()
    data object Loading : SearchUiState()
    data class Found(val result: PhoneLookupResult) : SearchUiState()
    data class NotFound(val normalizedPhone: String) : SearchUiState()
    data class Error(val message: String, val lastQuery: String?) : SearchUiState()
}
