package com.fiqsky.catcontact.util

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.fiqsky.catcontact.AppContainer
import com.fiqsky.catcontact.ui.MainViewModel
import com.fiqsky.catcontact.ui.search.SearchResultViewModel

class MainViewModelFactory(
    private val container: AppContainer
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(MainViewModel::class.java) -> {
                MainViewModel(
                    authRepository = container.authRepository,
                    repository = container.phoneDirectoryRepository,
                    contactSyncManager = container.contactSyncManager,
                    searchHistoryManager = container.searchHistoryManager,
                    phonePreviewCache = container.phonePreviewCache,
                    appPreferences = container.appPreferences,
                    networkUtils = container.networkUtils
                ) as T
            }

            modelClass.isAssignableFrom(SearchResultViewModel::class.java) -> {
                SearchResultViewModel(
                    authRepository = container.authRepository,
                    repository = container.phoneDirectoryRepository,
                    contactSyncManager = container.contactSyncManager,
                    searchHistoryManager = container.searchHistoryManager,
                    phonePreviewCache = container.phonePreviewCache,
                    appPreferences = container.appPreferences,
                    networkUtils = container.networkUtils
                ) as T
            }

            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
