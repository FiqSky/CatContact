package com.fiqsky.catcontact.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fiqsky.catcontact.data.local.AppPreferences
import com.fiqsky.catcontact.data.local.PhonePreviewCache
import com.fiqsky.catcontact.data.local.SearchHistoryManager
import com.fiqsky.catcontact.data.model.AnalyticsAction
import com.fiqsky.catcontact.data.model.SearchHistoryItem
import com.fiqsky.catcontact.data.model.SpamCategory
import com.fiqsky.catcontact.data.repository.AuthRepository
import com.fiqsky.catcontact.data.repository.PhoneDirectoryRepository
import com.fiqsky.catcontact.sync.ContactSyncManager
import com.fiqsky.catcontact.util.NetworkUtils
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SearchResultViewModel(
    private val authRepository: AuthRepository,
    private val repository: PhoneDirectoryRepository,
    private val contactSyncManager: ContactSyncManager,
    private val searchHistoryManager: SearchHistoryManager,
    private val phonePreviewCache: PhonePreviewCache,
    private val appPreferences: AppPreferences,
    private val networkUtils: NetworkUtils
) : ViewModel() {

    private val _uiState = MutableStateFlow<SearchUiState>(SearchUiState.Loading)
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val canPostComment: StateFlow<Boolean> = contactSyncManager.isContactVerifiedFlow

    private val _hasCommentedByCurrentUser = MutableStateFlow(false)
    val hasCommentedByCurrentUser: StateFlow<Boolean> = _hasCommentedByCurrentUser.asStateFlow()

    private val _isSubmittingComment = MutableStateFlow(false)
    val isSubmittingComment: StateFlow<Boolean> = _isSubmittingComment.asStateFlow()

    private val _commentSubmittedEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val commentSubmittedEvent: SharedFlow<Unit> = _commentSubmittedEvent.asSharedFlow()

    private val _toastMessageEvent = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val toastMessageEvent: SharedFlow<String> = _toastMessageEvent.asSharedFlow()

    fun refreshCommentEligibility() {
        contactSyncManager.refreshVerifiedState()
    }

    fun lookupPhoneNumber(normalizedPhone: String, trackAnalytics: Boolean = true) {
        if (!networkUtils.isNetworkAvailable()) {
            _uiState.value = SearchUiState.Error(
                message = "Tidak ada koneksi internet. Periksa jaringan Anda lalu coba lagi.",
                lastQuery = normalizedPhone
            )
            return
        }

        viewModelScope.launch {
            _uiState.value = SearchUiState.Loading

            val uidResult = authRepository.ensureAuthenticatedUid()
            if (uidResult.isFailure) {
                val msg = uidResult.exceptionOrNull()?.message
                    ?: "Gagal terhubung ke autentikasi Firebase."
                _uiState.value = SearchUiState.Error(msg, normalizedPhone)
                return@launch
            }

            val uid = uidResult.getOrThrow()
            if (trackAnalytics) {
                launch {
                    repository.recordPhoneSearchAnalytics(normalizedPhone, uid)
                }
            }

            val lookupResult = repository.lookupPhoneNumber(normalizedPhone, uid)

            lookupResult.onSuccess { data ->
                _hasCommentedByCurrentUser.value = data.hasCommentedByCurrentUser
                phonePreviewCache.put(data.toPreviewSummary())

                val historyItem = SearchHistoryItem(
                    normalizedPhone = data.normalizedPhone,
                    displayName = data.topTag,
                    spamStatus = data.spamStatus,
                    searchedAt = System.currentTimeMillis()
                )
                searchHistoryManager.addOrUpdate(historyItem)

                if (data.isFoundInDirectory) {
                    _uiState.value = SearchUiState.Found(data)
                } else {
                    _uiState.value = SearchUiState.NotFound(data.normalizedPhone)
                }
            }.onFailure { error ->
                _uiState.value = SearchUiState.Error(
                    message = error.message ?: "Terjadi kesalahan saat mencari nomor.",
                    lastQuery = normalizedPhone
                )
            }
        }
    }

    fun recordActionAnalytics(normalizedPhone: String, action: AnalyticsAction) {
        if (!networkUtils.isNetworkAvailable()) return
        val uid = authRepository.getCurrentUid() ?: return
        viewModelScope.launch {
            repository.recordPhoneActionAnalytics(normalizedPhone, uid, action)
        }
    }

    fun submitSpamReport(normalizedPhone: String, category: SpamCategory) {
        if (!networkUtils.isNetworkAvailable()) {
            _toastMessageEvent.tryEmit("Tidak ada koneksi internet.")
            return
        }

        viewModelScope.launch {
            val uidResult = authRepository.ensureAuthenticatedUid()
            if (uidResult.isFailure) {
                _toastMessageEvent.tryEmit(
                    uidResult.exceptionOrNull()?.message ?: "Autentikasi gagal."
                )
                return@launch
            }

            val uid = uidResult.getOrThrow()
            val reportResult = repository.submitSpamReport(normalizedPhone, category, uid)
            reportResult.onSuccess {
                _toastMessageEvent.tryEmit("Laporan spam berhasil dikirim. Terima kasih!")
                lookupPhoneNumber(normalizedPhone, trackAnalytics = false)
            }.onFailure { error ->
                _toastMessageEvent.tryEmit(
                    error.message ?: "Gagal mengirim laporan spam."
                )
            }
        }
    }

    fun submitComment(normalizedPhone: String, rawText: String) {
        val isVerifiedNow = contactSyncManager.refreshVerifiedState()
        if (!isVerifiedNow) {
            _toastMessageEvent.tryEmit(
                "Aktifkan akses kontak dan sinkronisasi terlebih dahulu untuk berkomentar."
            )
            return
        }

        if (_hasCommentedByCurrentUser.value) {
            _toastMessageEvent.tryEmit("Anda sudah memberikan komentar untuk nomor ini.")
            return
        }

        val sanitized = rawText.trim()
        if (sanitized.isEmpty()) {
            _toastMessageEvent.tryEmit("Komentar tidak boleh kosong.")
            return
        }

        if (!networkUtils.isNetworkAvailable()) {
            _toastMessageEvent.tryEmit("Tidak ada koneksi internet.")
            return
        }

        viewModelScope.launch {
            _isSubmittingComment.value = true
            val uidResult = authRepository.ensureAuthenticatedUid()
            if (uidResult.isFailure) {
                _isSubmittingComment.value = false
                _toastMessageEvent.tryEmit(
                    uidResult.exceptionOrNull()?.message ?: "Autentikasi gagal."
                )
                return@launch
            }

            val uid = uidResult.getOrThrow()
            val senderAlias = appPreferences.contributorAlias.trim()
                .ifBlank { uid.take(5).ifEmpty { "User" } }
            val result = repository.submitComment(
                normalizedPhone = normalizedPhone,
                senderUid = uid,
                senderAlias = senderAlias,
                isVerified = true,
                text = sanitized
            )
            _isSubmittingComment.value = false

            result.onSuccess {
                _hasCommentedByCurrentUser.value = true
                _commentSubmittedEvent.tryEmit(Unit)
                _toastMessageEvent.tryEmit("Komentar berhasil dikirim.")
                lookupPhoneNumber(normalizedPhone, trackAnalytics = false)
            }.onFailure { error ->
                _toastMessageEvent.tryEmit(
                    error.message ?: "Gagal mengirim komentar."
                )
            }
        }
    }
}
