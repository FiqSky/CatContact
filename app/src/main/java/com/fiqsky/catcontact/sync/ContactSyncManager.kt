package com.fiqsky.catcontact.sync

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.fiqsky.catcontact.data.local.AppPreferences
import com.fiqsky.catcontact.data.local.ContactSyncCache
import com.fiqsky.catcontact.data.model.LocalContact
import com.fiqsky.catcontact.data.model.SyncState
import com.fiqsky.catcontact.data.model.UserSyncInfo
import com.fiqsky.catcontact.data.repository.AuthRepository
import com.fiqsky.catcontact.data.repository.PhoneDirectoryRepository
import com.fiqsky.catcontact.util.NetworkUtils
import com.fiqsky.catcontact.util.PhoneNumberNormalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class ContactSyncManager(
    private val context: Context,
    private val authRepository: AuthRepository,
    private val repository: PhoneDirectoryRepository,
    private val appPreferences: AppPreferences,
    private val syncCache: ContactSyncCache,
    private val networkUtils: NetworkUtils,
    private val externalScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {

    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val _isContactVerifiedFlow = MutableStateFlow(isContactVerified())
    val isContactVerifiedFlow: StateFlow<Boolean> = _isContactVerifiedFlow.asStateFlow()

    private val syncMutex = Mutex()

    fun hasReadContactsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isContactVerified(): Boolean {
        return hasReadContactsPermission() && appPreferences.isContactSynced
    }

    fun refreshVerifiedState(): Boolean {
        val verified = isContactVerified()
        _isContactVerifiedFlow.value = verified
        return verified
    }

    fun launchBackgroundSync(ignoreCooldown: Boolean = false) {
        externalScope.launch {
            try {
                if (ignoreCooldown) {
                    syncContacts(ignoreCooldown = true, silent = true)
                } else {
                    syncContactsIfEligible()
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e(TAG, "Background sync gagal tak terduga", t)
            }
        }
    }

    fun isCooldownElapsed(now: Long = System.currentTimeMillis()): Boolean {
        val lastSync = appPreferences.lastSyncTimestamp
        if (lastSync <= 0L) return true
        return (now - lastSync) >= SYNC_COOLDOWN_MILLIS
    }

    suspend fun readLocalContacts(): List<LocalContact> = withContext(Dispatchers.IO) {
        if (!hasReadContactsPermission()) {
            return@withContext emptyList()
        }

        val contactsByNormalizedNumber = LinkedHashMap<String, LocalContact>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )

        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val nameIdx =
                cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
            val numberIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)

            while (cursor.moveToNext()) {
                val rawName = cursor.getString(nameIdx)?.trim()
                val rawNumber = cursor.getString(numberIdx)?.trim()

                if (!PhoneNumberNormalizer.isValidContactName(rawName)) continue
                val normalized = PhoneNumberNormalizer.normalize(rawNumber) ?: continue

                if (!contactsByNormalizedNumber.containsKey(normalized)) {
                    val contactId = cursor.getString(idIdx) ?: normalized
                    contactsByNormalizedNumber[normalized] = LocalContact(
                        id = contactId,
                        name = rawName!!,
                        rawNumber = rawNumber ?: normalized,
                        normalizedNumber = normalized
                    )
                }
            }
        }

        contactsByNormalizedNumber.values.toList()
    }

    /**
     * Sinkronisasi senyap (silent delta sync) yang berjalan otomatis di background saat aplikasi dibuka.
     * Cooldown hanya berlaku apabila status contact_synced sudah pernah berhasil dicatat.
     */
    suspend fun syncContactsIfEligible(): Result<UserSyncInfo>? = withContext(Dispatchers.IO) {
        if (!hasReadContactsPermission()) {
            refreshVerifiedState()
            return@withContext null
        }
        if (!authRepository.isFirebaseReady()) return@withContext null
        if (!networkUtils.isNetworkAvailable()) return@withContext null

        val currentUid = authRepository.getCurrentUid()
        val cacheMatchesUid = currentUid != null && syncCache.getCachedUid() == currentUid
        if (appPreferences.isContactSynced && cacheMatchesUid && !isCooldownElapsed()) {
            return@withContext null
        }

        syncContacts(ignoreCooldown = true, silent = true)
    }

    suspend fun syncContacts(
        ignoreCooldown: Boolean = true,
        silent: Boolean = true
    ): Result<UserSyncInfo> = withContext(Dispatchers.IO) {
        if (syncMutex.isLocked) {
            return@withContext Result.failure(IllegalStateException("Sinkronisasi sedang berlangsung."))
        }

        syncMutex.withLock {
            if (!hasReadContactsPermission()) {
                val error = "Izin akses kontak belum diberikan."
                if (!silent) _syncState.value = SyncState.Error(error)
                return@withLock Result.failure(SecurityException(error))
            }

            if (!ignoreCooldown && !isCooldownElapsed()) {
                val info = UserSyncInfo(
                    lastSync = appPreferences.lastSyncTimestamp,
                    totalSynced = appPreferences.totalSyncedContacts,
                    alias = appPreferences.contributorAlias,
                    contactSynced = appPreferences.isContactSynced
                )
                return@withLock Result.success(info)
            }

            if (!networkUtils.isNetworkAvailable()) {
                val error = "Tidak ada koneksi internet untuk menyinkronkan kontak."
                if (!silent) _syncState.value = SyncState.Error(error)
                return@withLock Result.failure(IllegalStateException(error))
            }

            val uidResult = authRepository.ensureAuthenticatedUid()
            if (uidResult.isFailure) {
                val err = uidResult.exceptionOrNull()
                val errorMsg = err?.message ?: "Gagal melakukan autentikasi Firebase."
                Log.w(TAG, "Auth gagal saat sync: $errorMsg", err)
                if (!silent) _syncState.value = SyncState.Error(errorMsg)
                return@withLock Result.failure(err ?: IllegalStateException(errorMsg))
            }
            val uid = uidResult.getOrThrow()

            val allContacts = readLocalContacts()
            val totalContacts = allContacts.size

            // Pastikan cache hanya dipakai jika benar-benar milik UID aktif saat ini
            var cachedMap = syncCache.getSyncedMapForUid(uid)
            if (syncCache.getCachedUid() != uid && syncCache.getSyncedMap().isNotEmpty()) {
                Log.d(TAG, "Cache lokal milik UID berbeda, mereset cache untuk sinkronisasi penuh.")
                syncCache.clear()
                cachedMap = emptyMap()
            }

            var deltaContacts = ContactSyncCache.computeDelta(
                currentContacts = allContacts,
                cachedMap = cachedMap,
                maxTagLength = MAX_TAG_LENGTH
            )

            // Jika delta kosong tapi ada kontak lokal, pastikan server benar-benar sudah menyimpan kontak user ini
            if (deltaContacts.isEmpty() && totalContacts > 0) {
                val remoteInfo = repository.getUserSyncInfo(uid).getOrNull()
                if (remoteInfo == null || !remoteInfo.contactSynced || remoteInfo.totalSynced <= 0) {
                    Log.d(TAG, "Status sinkronisasi server belum lengkap; menjalankan unggah ulang penuh ($totalContacts kontak).")
                    syncCache.clear()
                    deltaContacts = ContactSyncCache.computeDelta(
                        currentContacts = allContacts,
                        cachedMap = emptyMap(),
                        maxTagLength = MAX_TAG_LENGTH
                    )
                }
            }

            if (deltaContacts.isEmpty()) {
                val now = System.currentTimeMillis()
                val userUpdateResult = repository.updateUserSyncInfo(
                    uid = uid,
                    totalSynced = totalContacts,
                    timestamp = now,
                    contactSynced = true
                )
                if (userUpdateResult.isFailure) {
                    val err = userUpdateResult.exceptionOrNull()
                    val errorMsg = err?.message ?: "Gagal memperbarui status sinkronisasi pengguna."
                    Log.w(TAG, "Update user sync info (delta kosong) gagal: $errorMsg", err)
                    if (!silent) _syncState.value = SyncState.Error(errorMsg)
                    return@withLock Result.failure(err ?: IllegalStateException(errorMsg))
                }
                appPreferences.lastSyncTimestamp = now
                appPreferences.totalSyncedContacts = totalContacts
                appPreferences.isContactSynced = true
                refreshVerifiedState()
                _syncState.value = SyncState.Success(
                    uploadedCount = 0,
                    totalContacts = totalContacts,
                    timestamp = now
                )
                return@withLock Result.success(
                    UserSyncInfo(
                        lastSync = now,
                        totalSynced = totalContacts,
                        alias = appPreferences.contributorAlias,
                        contactSynced = true
                    )
                )
            }

            val deltaTotal = deltaContacts.size
            if (!silent) {
                _syncState.value = SyncState.Syncing(syncedCount = 0, totalCount = deltaTotal)
            }

            var uploadedCount = 0
            val chunks = deltaContacts.chunked(BATCH_CHUNK_SIZE)

            for (chunk in chunks) {
                val now = System.currentTimeMillis()
                val batchUpdates = HashMap<String, Any?>(chunk.size * 2)
                val cacheEntries = HashMap<String, String>(chunk.size)

                for (contact in chunk) {
                    val safeTagName = contact.name.trim().take(MAX_TAG_LENGTH)
                    if (safeTagName.isEmpty() || contact.normalizedNumber.isEmpty()) continue
                    batchUpdates[
                        "${PhoneDirectoryRepository.NODE_PHONE_DIRECTORY}/${contact.normalizedNumber}/${PhoneDirectoryRepository.NODE_TAGS}/$uid"
                    ] = safeTagName
                    batchUpdates[
                        "${PhoneDirectoryRepository.NODE_PHONE_DIRECTORY}/${contact.normalizedNumber}/${PhoneDirectoryRepository.NODE_LAST_UPDATED}"
                    ] = now
                    cacheEntries[contact.normalizedNumber] = safeTagName
                }

                val uploadResult = repository.uploadContactBatch(batchUpdates)
                if (uploadResult.isFailure) {
                    val err = uploadResult.exceptionOrNull()
                    val errorMsg = err?.message ?: "Gagal mengunggah batch kontak ke server."
                    Log.w(TAG, "Upload batch gagal: $errorMsg", err)
                    if (!silent) _syncState.value = SyncState.Error(errorMsg)
                    return@withLock Result.failure(err ?: IllegalStateException(errorMsg))
                }

                syncCache.mergeSyncedEntries(cacheEntries, uid)
                uploadedCount += chunk.size
                Log.d(TAG, "Batch kontak berhasil diunggah: $uploadedCount / $deltaTotal (UID=$uid)")
                if (!silent) {
                    _syncState.value = SyncState.Syncing(
                        syncedCount = uploadedCount,
                        totalCount = deltaTotal
                    )
                }
            }

            val completedAt = System.currentTimeMillis()
            val userUpdateResult = repository.updateUserSyncInfo(
                uid = uid,
                totalSynced = totalContacts,
                timestamp = completedAt,
                contactSynced = true
            )
            if (userUpdateResult.isFailure) {
                val err = userUpdateResult.exceptionOrNull()
                val errorMsg = err?.message ?: "Gagal memperbarui data pengguna."
                Log.w(TAG, "Update user sync info gagal: $errorMsg", err)
                if (!silent) _syncState.value = SyncState.Error(errorMsg)
                return@withLock Result.failure(err ?: IllegalStateException(errorMsg))
            }

            appPreferences.lastSyncTimestamp = completedAt
            appPreferences.totalSyncedContacts = totalContacts
            appPreferences.isContactSynced = true
            refreshVerifiedState()
            _syncState.value = SyncState.Success(
                uploadedCount = uploadedCount,
                totalContacts = totalContacts,
                timestamp = completedAt
            )

            Result.success(
                UserSyncInfo(
                    lastSync = completedAt,
                    totalSynced = totalContacts,
                    alias = appPreferences.contributorAlias,
                    contactSynced = true
                )
            )
        }
    }

    fun clearLocalSyncCache() {
        syncCache.clear()
        appPreferences.lastSyncTimestamp = 0L
        appPreferences.totalSyncedContacts = 0
        appPreferences.isContactSynced = false
        refreshVerifiedState()
        _syncState.value = SyncState.Idle
    }

    companion object {
        private const val TAG = "ContactSyncManager"
        const val BATCH_CHUNK_SIZE = 100
        const val MAX_TAG_LENGTH = 60
        const val SYNC_COOLDOWN_MILLIS = 6L * 60L * 60L * 1000L // 6 jam
    }
}
