package com.fiqsky.catcontact.data.repository

import com.fiqsky.catcontact.data.remote.FirebaseService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Mengelola autentikasi Firebase.
 * Saat ini menggunakan Anonymous Auth agar perangkat langsung memiliki UID unik,
 * dan disiapkan agar mudah diperluas ke Phone Auth / Account Linking di masa depan.
 */
class AuthRepository(private val firebaseService: FirebaseService) {

    private val authMutex = Mutex()

    fun isFirebaseReady(): Boolean = firebaseService.isConfigured()

    fun getCurrentUid(): String? {
        if (!firebaseService.isConfigured()) return null
        return firebaseService.getAuth().currentUser?.uid
    }

    fun isAnonymous(): Boolean {
        if (!firebaseService.isConfigured()) return true
        return firebaseService.getAuth().currentUser?.isAnonymous ?: true
    }

    suspend fun ensureAuthenticatedUid(): Result<String> = withContext(Dispatchers.IO) {
        authMutex.withLock {
            runCatching {
                val auth = firebaseService.getAuth()
                val existingUid = auth.currentUser?.uid
                if (existingUid != null) {
                    existingUid
                } else {
                    val authResult = auth.signInAnonymously().await()
                    authResult.user?.uid
                        ?: throw IllegalStateException("Gagal membuat sesi autentikasi anonim.")
                }
            }
        }
    }
}
