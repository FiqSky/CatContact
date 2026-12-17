package com.fiqsky.catcontact.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.fiqsky.catcontact.data.model.LocalContact
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Menyimpan cache lokal pasangan normalized_phone -> contact_name yang sudah berhasil diunggah
 * untuk UID tertentu agar sinkronisasi berikutnya hanya mengirim delta (kontak baru atau berubah nama).
 */
class ContactSyncCache(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()
    private val mapType = object : TypeToken<Map<String, String>>() {}.type

    fun getCachedUid(): String? {
        return prefs.getString(KEY_SYNCED_UID, null)?.takeIf { it.isNotBlank() }
    }

    fun getSyncedMap(): Map<String, String> {
        val rawJson = prefs.getString(KEY_SYNCED_CONTACTS_JSON, null) ?: return emptyMap()
        return try {
            gson.fromJson<Map<String, String>>(rawJson, mapType) ?: emptyMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun getSyncedMapForUid(uid: String): Map<String, String> {
        val cachedUid = getCachedUid()
        if (cachedUid != uid) {
            return emptyMap()
        }
        return getSyncedMap()
    }

    fun mergeSyncedEntries(entries: Map<String, String>, uid: String? = null) {
        if (entries.isEmpty()) return
        val updated = if (uid != null && getCachedUid() != uid) {
            mutableMapOf()
        } else {
            getSyncedMap().toMutableMap()
        }
        updated.putAll(entries)
        prefs.edit {
            putString(KEY_SYNCED_CONTACTS_JSON, gson.toJson(updated))
            if (!uid.isNullOrBlank()) {
                putString(KEY_SYNCED_UID, uid)
            }
        }
    }

    fun clear() {
        prefs.edit {
            remove(KEY_SYNCED_CONTACTS_JSON)
            remove(KEY_SYNCED_UID)
        }
    }

    companion object {
        private const val PREFS_NAME = "cekkontak_sync_cache"
        private const val KEY_SYNCED_CONTACTS_JSON = "synced_contacts_map"
        private const val KEY_SYNCED_UID = "synced_uid"

        fun computeDelta(
            currentContacts: List<LocalContact>,
            cachedMap: Map<String, String>,
            maxTagLength: Int = 60
        ): List<LocalContact> {
            return currentContacts.filter { contact ->
                val sanitizedName = contact.name.trim().take(maxTagLength)
                if (sanitizedName.isEmpty()) return@filter false
                val cachedName = cachedMap[contact.normalizedNumber]
                cachedName == null || cachedName != sanitizedName
            }
        }
    }
}
