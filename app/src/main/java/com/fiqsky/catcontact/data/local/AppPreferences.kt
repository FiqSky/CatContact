package com.fiqsky.catcontact.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

class AppPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var hasCompletedOnboarding: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
        set(value) = prefs.edit { putBoolean(KEY_ONBOARDING_COMPLETED, value) }

    var isSyncConsentGranted: Boolean
        get() = prefs.getBoolean(KEY_SYNC_CONSENT_GRANTED, false)
        set(value) = prefs.edit { putBoolean(KEY_SYNC_CONSENT_GRANTED, value) }

    var isContactSynced: Boolean
        get() = prefs.getBoolean(KEY_CONTACT_SYNCED, false)
        set(value) = prefs.edit { putBoolean(KEY_CONTACT_SYNCED, value) }

    var isSyncBannerDismissed: Boolean
        get() = prefs.getBoolean(KEY_SYNC_BANNER_DISMISSED, false)
        set(value) = prefs.edit { putBoolean(KEY_SYNC_BANNER_DISMISSED, value) }

    var lastSyncTimestamp: Long
        get() = prefs.getLong(KEY_LAST_SYNC_TIMESTAMP, 0L)
        set(value) = prefs.edit { putLong(KEY_LAST_SYNC_TIMESTAMP, value) }

    var totalSyncedContacts: Int
        get() = prefs.getInt(KEY_TOTAL_SYNCED_CONTACTS, 0)
        set(value) = prefs.edit { putInt(KEY_TOTAL_SYNCED_CONTACTS, value) }

    var contributorAlias: String
        get() = prefs.getString(KEY_CONTRIBUTOR_ALIAS, "") ?: ""
        set(value) = prefs.edit { putString(KEY_CONTRIBUTOR_ALIAS, value.trim()) }

    var lastSplashOriginIndex: Int
        get() = prefs.getInt(KEY_LAST_SPLASH_ORIGIN_INDEX, -1)
        set(value) = prefs.edit { putInt(KEY_LAST_SPLASH_ORIGIN_INDEX, value) }

    var lastSplashGreetingIndex: Int
        get() = prefs.getInt(KEY_LAST_SPLASH_GREETING_INDEX, -1)
        set(value) = prefs.edit { putInt(KEY_LAST_SPLASH_GREETING_INDEX, value) }

    var lastUpdateCheckTimestamp: Long
        get() = prefs.getLong(KEY_LAST_UPDATE_CHECK_TIMESTAMP, 0L)
        set(value) = prefs.edit { putLong(KEY_LAST_UPDATE_CHECK_TIMESTAMP, value) }

    var skippedUpdateTag: String
        get() = prefs.getString(KEY_SKIPPED_UPDATE_TAG, "") ?: ""
        set(value) = prefs.edit { putString(KEY_SKIPPED_UPDATE_TAG, value.trim()) }

    private companion object {
        const val PREFS_NAME = "cekkontak_prefs"
        const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        const val KEY_SYNC_CONSENT_GRANTED = "sync_consent_granted"
        const val KEY_CONTACT_SYNCED = "contact_synced"
        const val KEY_SYNC_BANNER_DISMISSED = "sync_banner_dismissed"
        const val KEY_LAST_SYNC_TIMESTAMP = "last_sync_timestamp"
        const val KEY_TOTAL_SYNCED_CONTACTS = "total_synced_contacts"
        const val KEY_CONTRIBUTOR_ALIAS = "contributor_alias"
        const val KEY_LAST_SPLASH_ORIGIN_INDEX = "last_splash_origin_index"
        const val KEY_LAST_SPLASH_GREETING_INDEX = "last_splash_greeting_index"
        const val KEY_LAST_UPDATE_CHECK_TIMESTAMP = "last_update_check_timestamp"
        const val KEY_SKIPPED_UPDATE_TAG = "skipped_update_tag"
    }
}
