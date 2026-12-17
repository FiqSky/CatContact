package com.fiqsky.catcontact.ui.contacts

import com.fiqsky.catcontact.data.model.ContactListItem

sealed class ContactsUiState {
    data object PermissionRequired : ContactsUiState()
    data object Loading : ContactsUiState()
    data class Loaded(
        val contacts: List<ContactListItem>,
        val totalContactsCount: Int
    ) : ContactsUiState()
}
