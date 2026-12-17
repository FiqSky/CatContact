package com.fiqsky.catcontact.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fiqsky.catcontact.data.local.AppPreferences
import com.fiqsky.catcontact.data.local.PhonePreviewCache
import com.fiqsky.catcontact.data.local.SearchHistoryManager
import com.fiqsky.catcontact.data.model.ContactListItem
import com.fiqsky.catcontact.data.model.LocalContact
import com.fiqsky.catcontact.data.model.PhonePreviewSummary
import com.fiqsky.catcontact.data.model.SearchHistoryItem
import com.fiqsky.catcontact.data.repository.AuthRepository
import com.fiqsky.catcontact.data.repository.PhoneDirectoryRepository
import com.fiqsky.catcontact.sync.ContactSyncManager
import com.fiqsky.catcontact.ui.contacts.ContactsUiState
import com.fiqsky.catcontact.util.NetworkUtils
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

class MainViewModel(
    private val authRepository: AuthRepository,
    private val repository: PhoneDirectoryRepository,
    private val contactSyncManager: ContactSyncManager,
    private val searchHistoryManager: SearchHistoryManager,
    private val phonePreviewCache: PhonePreviewCache,
    private val appPreferences: AppPreferences,
    private val networkUtils: NetworkUtils
) : ViewModel() {

    private val _searchHistory = MutableStateFlow<List<SearchHistoryItem>>(emptyList())
    val searchHistory: StateFlow<List<SearchHistoryItem>> = _searchHistory.asStateFlow()

    private val _contactsUiState = MutableStateFlow<ContactsUiState>(ContactsUiState.Loading)
    val contactsUiState: StateFlow<ContactsUiState> = _contactsUiState.asStateFlow()

    private val _currentUid = MutableStateFlow<String?>(null)
    val currentUid: StateFlow<String?> = _currentUid.asStateFlow()

    private val _contributorAlias = MutableStateFlow(appPreferences.contributorAlias)
    val contributorAlias: StateFlow<String> = _contributorAlias.asStateFlow()

    val isContactVerified: StateFlow<Boolean> = contactSyncManager.isContactVerifiedFlow

    private val _shouldShowSyncBanner = MutableStateFlow(false)
    val shouldShowSyncBanner: StateFlow<Boolean> = _shouldShowSyncBanner.asStateFlow()

    private val _toastMessageEvent = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val toastMessageEvent: SharedFlow<String> = _toastMessageEvent.asSharedFlow()

    private var cachedContacts: List<LocalContact> = emptyList()
    private val previewCacheMap = ConcurrentHashMap<String, PhonePreviewSummary>()
    private val inFlightPreviewNumbers = ConcurrentHashMap.newKeySet<String>()
    private var currentContactQuery: String = ""

    init {
        reloadSearchHistory()
        refreshSyncBannerState()
        refreshVerificationStatus()
        refreshAuthStatus()
        refreshLocalContacts()
    }

    fun isFirebaseConfigured(): Boolean = authRepository.isFirebaseReady()

    fun hasReadContactsPermission(): Boolean = contactSyncManager.hasReadContactsPermission()

    fun refreshVerificationStatus() {
        contactSyncManager.refreshVerifiedState()
    }

    fun reloadSearchHistory() {
        _searchHistory.value = searchHistoryManager.getHistory()
    }

    fun clearSearchHistory() {
        searchHistoryManager.clearHistory()
        _searchHistory.value = emptyList()
    }

    fun refreshAuthStatus() {
        if (!authRepository.isFirebaseReady()) {
            _currentUid.value = null
            return
        }
        viewModelScope.launch {
            val result = authRepository.ensureAuthenticatedUid()
            result.onSuccess { uid ->
                _currentUid.value = uid
                syncRemoteUserProfile(uid)
            }
        }
    }

    private suspend fun syncRemoteUserProfile(uid: String) {
        if (!networkUtils.isNetworkAvailable()) return
        repository.getUserSyncInfo(uid).onSuccess { remoteInfo ->
            if (remoteInfo.alias.isNotBlank() && appPreferences.contributorAlias.isBlank()) {
                appPreferences.contributorAlias = remoteInfo.alias
                _contributorAlias.value = remoteInfo.alias
            }
            if (contactSyncManager.hasReadContactsPermission()) {
                if (remoteInfo.contactSynced && remoteInfo.totalSynced > 0) {
                    appPreferences.isContactSynced = true
                    refreshVerificationStatus()
                } else {
                    if (appPreferences.isContactSynced) {
                        appPreferences.isContactSynced = false
                        refreshVerificationStatus()
                    }
                    contactSyncManager.launchBackgroundSync(ignoreCooldown = true)
                }
            }
        }
    }

    fun updateContributorAlias(newAlias: String) {
        val sanitized = newAlias.trim().take(MAX_ALIAS_LENGTH)
        appPreferences.contributorAlias = sanitized
        _contributorAlias.value = sanitized

        if (!authRepository.isFirebaseReady() || !networkUtils.isNetworkAvailable()) {
            _toastMessageEvent.tryEmit("Alias disimpan secara lokal.")
            return
        }

        viewModelScope.launch {
            val uidResult = authRepository.ensureAuthenticatedUid()
            uidResult.onSuccess { uid ->
                _currentUid.value = uid
                repository.updateUserAlias(uid, sanitized).onSuccess {
                    _toastMessageEvent.tryEmit("Alias kontributor berhasil diperbarui.")
                }.onFailure { error ->
                    _toastMessageEvent.tryEmit(
                        error.message ?: "Alias disimpan lokal, gagal sinkron ke server."
                    )
                }
            }.onFailure {
                _toastMessageEvent.tryEmit("Alias disimpan lokal.")
            }
        }
    }

    fun refreshSyncBannerState() {
        val hasPermission = contactSyncManager.hasReadContactsPermission()
        _shouldShowSyncBanner.value = !hasPermission && !appPreferences.isSyncBannerDismissed
    }

    fun dismissSyncBanner() {
        appPreferences.isSyncBannerDismissed = true
        _shouldShowSyncBanner.value = false
    }

    fun onPermissionUpdated(granted: Boolean, triggerAutoSync: Boolean) {
        appPreferences.hasCompletedOnboarding = true
        appPreferences.isSyncConsentGranted = granted
        if (granted) {
            appPreferences.isSyncBannerDismissed = false
        }
        refreshSyncBannerState()
        refreshVerificationStatus()
        refreshLocalContacts()

        if (granted && triggerAutoSync) {
            runSilentSyncNow()
        }
    }

    fun onOnboardingDeclined() {
        appPreferences.hasCompletedOnboarding = true
        appPreferences.isSyncConsentGranted = false
        appPreferences.isSyncBannerDismissed = false
        refreshSyncBannerState()
        refreshVerificationStatus()
        refreshLocalContacts()
    }

    fun refreshLocalContacts() {
        if (!contactSyncManager.hasReadContactsPermission()) {
            cachedContacts = emptyList()
            _contactsUiState.value = ContactsUiState.PermissionRequired
            return
        }

        viewModelScope.launch {
            _contactsUiState.value = ContactsUiState.Loading
            previewCacheMap.clear()
            previewCacheMap.putAll(phonePreviewCache.getAllFresh())
            cachedContacts = contactSyncManager.readLocalContacts()
            applyContactFilter(currentContactQuery)
            prefetchContactPreviews(cachedContacts.take(INITIAL_PREFETCH_COUNT).map { it.normalizedNumber })
        }
    }

    fun refreshContactPreviewsFromCache() {
        if (!contactSyncManager.hasReadContactsPermission() || cachedContacts.isEmpty()) return
        previewCacheMap.clear()
        previewCacheMap.putAll(phonePreviewCache.getAllFresh())
        applyContactFilter(currentContactQuery)
    }

    fun prefetchContactPreviews(normalizedNumbers: List<String>) {
        if (!authRepository.isFirebaseReady() || !networkUtils.isNetworkAvailable()) return

        val targets = normalizedNumbers
            .asSequence()
            .distinct()
            .filter { number ->
                phonePreviewCache.getFresh(number) == null &&
                    !previewCacheMap.containsKey(number) &&
                    inFlightPreviewNumbers.add(number)
            }
            .take(MAX_PREFETCH_BATCH)
            .toList()

        if (targets.isEmpty()) return

        viewModelScope.launch {
            try {
                val uid = authRepository.ensureAuthenticatedUid().getOrNull() ?: return@launch
                val semaphore = Semaphore(PREFETCH_CONCURRENCY)
                val fetched = targets.map { phone ->
                    async {
                        semaphore.withPermit {
                            repository.lookupPhonePreview(phone, uid).getOrNull()
                        }
                    }
                }.awaitAll().filterNotNull()

                if (fetched.isNotEmpty()) {
                    phonePreviewCache.putAll(fetched)
                    fetched.forEach { summary ->
                        previewCacheMap[summary.normalizedPhone] = summary
                    }
                    applyContactFilter(currentContactQuery)
                }
            } finally {
                targets.forEach { inFlightPreviewNumbers.remove(it) }
            }
        }
    }

    fun filterContacts(query: String) {
        currentContactQuery = query
        if (!contactSyncManager.hasReadContactsPermission()) {
            _contactsUiState.value = ContactsUiState.PermissionRequired
            return
        }
        applyContactFilter(query)
    }

    private fun applyContactFilter(query: String) {
        val trimmed = query.trim()
        val matchedItems = cachedContacts
            .asSequence()
            .filter { contact ->
                if (trimmed.isEmpty()) {
                    true
                } else {
                    val lower = trimmed.lowercase()
                    contact.name.lowercase().contains(lower) ||
                        contact.rawNumber.contains(trimmed) ||
                        contact.normalizedNumber.contains(trimmed)
                }
            }
            .map { contact ->
                ContactListItem(
                    contact = contact,
                    preview = previewCacheMap[contact.normalizedNumber]
                )
            }
            .toList()

        _contactsUiState.value = ContactsUiState.Loaded(
            contacts = matchedItems,
            totalContactsCount = cachedContacts.size
        )
    }

    fun triggerSilentDeltaSyncIfEligible() {
        contactSyncManager.launchBackgroundSync(ignoreCooldown = false)
    }

    private fun runSilentSyncNow() {
        contactSyncManager.launchBackgroundSync(ignoreCooldown = true)
    }

    private companion object {
        const val MAX_ALIAS_LENGTH = 60
        const val INITIAL_PREFETCH_COUNT = 16
        const val MAX_PREFETCH_BATCH = 16
        const val PREFETCH_CONCURRENCY = 4
    }
}
