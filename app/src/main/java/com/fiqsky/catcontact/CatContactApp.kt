package com.fiqsky.catcontact

import android.app.Application
import com.fiqsky.catcontact.data.local.AppPreferences
import com.fiqsky.catcontact.data.local.ContactSyncCache
import com.fiqsky.catcontact.data.local.PhonePreviewCache
import com.fiqsky.catcontact.data.local.SearchHistoryManager
import com.fiqsky.catcontact.data.remote.FirebaseService
import com.fiqsky.catcontact.data.repository.AuthRepository
import com.fiqsky.catcontact.data.repository.PhoneDirectoryRepository
import com.fiqsky.catcontact.sync.ContactSyncManager
import com.fiqsky.catcontact.update.AppUpdateManager
import com.fiqsky.catcontact.util.NetworkUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class CatContactApp : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this, appScope)

        // Jalankan Smart Delta Sync secara senyap di background saat aplikasi dibuka
        if (container.contactSyncManager.hasReadContactsPermission()) {
            container.contactSyncManager.launchBackgroundSync(ignoreCooldown = false)
        }

        // Bersihkan cache installer APK dari versi lama jika sudah terpasang
        container.appUpdateManager.cleanupObsoleteApks()
    }
}

class AppContainer(
    application: Application,
    appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    val appPreferences = AppPreferences(application)
    val contactSyncCache = ContactSyncCache(application)
    val phonePreviewCache = PhonePreviewCache(application)
    val searchHistoryManager = SearchHistoryManager(application)
    val networkUtils = NetworkUtils(application)
    val firebaseService = FirebaseService(application)
    val authRepository = AuthRepository(firebaseService)
    val phoneDirectoryRepository = PhoneDirectoryRepository(firebaseService)
    val contactSyncManager = ContactSyncManager(
        context = application,
        authRepository = authRepository,
        repository = phoneDirectoryRepository,
        appPreferences = appPreferences,
        syncCache = contactSyncCache,
        networkUtils = networkUtils,
        externalScope = appScope
    )
    val appUpdateManager = AppUpdateManager(
        context = application,
        appPreferences = appPreferences,
        networkUtils = networkUtils,
        externalScope = appScope
    )
}
