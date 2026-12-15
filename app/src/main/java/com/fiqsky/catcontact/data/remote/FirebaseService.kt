package com.fiqsky.catcontact.data.remote

import android.content.Context
import com.fiqsky.catcontact.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase

class FirebaseNotConfiguredException(
    message: String = "Firebase belum dikonfigurasi. Tambahkan google-services.json dan atur FIREBASE_DATABASE_URL."
) : IllegalStateException(message)

class FirebaseService(private val context: Context) {

    fun isConfigured(): Boolean {
        return try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context) != null
            } else {
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun getAuth(): FirebaseAuth {
        ensureConfigured()
        return FirebaseAuth.getInstance()
    }

    fun getRootReference(): DatabaseReference {
        ensureConfigured()
        val configuredUrl = BuildConfig.FIREBASE_DATABASE_URL.trim()
        val database = if (configuredUrl.isNotEmpty() && !configuredUrl.contains("YOUR-PROJECT-ID")) {
            FirebaseDatabase.getInstance(configuredUrl)
        } else {
            FirebaseDatabase.getInstance()
        }
        return database.reference
    }

    private fun ensureConfigured() {
        if (!isConfigured()) {
            throw FirebaseNotConfiguredException()
        }
    }
}
