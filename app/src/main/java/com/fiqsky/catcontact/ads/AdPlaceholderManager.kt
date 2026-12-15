package com.fiqsky.catcontact.ads

import android.app.Activity
import android.view.View
import android.widget.FrameLayout

/**
 * Helper terpusat untuk mengelola titik integrasi iklan (Interstitial & Banner/Native)
 * tanpa mengotori logika bisnis di Activity atau Fragment.
 */
object AdPlaceholderManager {

    fun showInterstitialThenProceed(
        activity: Activity,
        onProceed: () -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) return

        // TODO: Integrasikan AdMob Interstitial di sini
        onProceed()
    }

    fun configureBannerSlot(bannerContainer: FrameLayout) {
        // TODO: Muat AdView / NativeAd AdMob ke dalam bannerContainer lalu ubah visibility ke View.VISIBLE
        bannerContainer.visibility = View.GONE
    }
}
