package com.fiqsky.catcontact.ui.onboarding

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.fiqsky.catcontact.CatContactApp
import com.fiqsky.catcontact.R
import com.fiqsky.catcontact.ui.MainActivity
import com.github.appintro.AppIntro
import com.github.appintro.AppIntroFragment
import com.github.appintro.AppIntroPageTransformerType

class OnboardingActivity : AppIntro() {

    private var hasCompletedOnboardingFlow = false
    private var isRequestingPermission = false

    private val requestContactsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        isRequestingPermission = false
        completeOnboardingAndOpenMain(permissionGranted = isGranted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        isColorTransitionsEnabled = true
        isSkipButtonEnabled = true
        setTransformer(AppIntroPageTransformerType.Flow)

        setSkipText(getString(R.string.onboarding_skip))
        setDoneText(getString(R.string.onboarding_done))
        setIndicatorColor(
            selectedIndicatorColor = ContextCompat.getColor(this, android.R.color.white),
            unselectedIndicatorColor = ContextCompat.getColor(this, R.color.intro_indicator_unselected)
        )
        setColorSkipButton(ContextCompat.getColor(this, android.R.color.white))
        setColorDoneText(ContextCompat.getColor(this, android.R.color.white))
        setNextArrowColor(ContextCompat.getColor(this, android.R.color.white))

        addSlide(
            AppIntroFragment.createInstance(
                title = getString(R.string.onboarding_slide1_title),
                description = getString(R.string.onboarding_slide1_desc),
                imageDrawable = R.drawable.ic_intro_welcome,
                backgroundColorRes = R.color.intro_slide_1_bg,
                titleColorRes = android.R.color.white,
                descriptionColorRes = R.color.intro_description_color
            )
        )

        addSlide(
            AppIntroFragment.createInstance(
                title = getString(R.string.onboarding_slide2_title),
                description = getString(R.string.onboarding_slide2_desc),
                imageDrawable = R.drawable.ic_intro_spam,
                backgroundColorRes = R.color.intro_slide_2_bg,
                titleColorRes = android.R.color.white,
                descriptionColorRes = R.color.intro_description_color
            )
        )

        addSlide(
            AppIntroFragment.createInstance(
                title = getString(R.string.onboarding_slide3_title),
                description = getString(R.string.onboarding_slide3_desc),
                imageDrawable = R.drawable.ic_intro_contacts,
                backgroundColorRes = R.color.intro_slide_3_bg,
                titleColorRes = android.R.color.white,
                descriptionColorRes = R.color.intro_description_color
            )
        )
    }

    override fun onSkipPressed(currentFragment: Fragment?) {
        super.onSkipPressed(currentFragment)
        completeOnboardingAndOpenMain(permissionGranted = hasContactsPermission())
    }

    override fun onDonePressed(currentFragment: Fragment?) {
        super.onDonePressed(currentFragment)
        if (hasCompletedOnboardingFlow || isRequestingPermission) return

        if (hasContactsPermission()) {
            completeOnboardingAndOpenMain(permissionGranted = true)
        } else {
            isRequestingPermission = true
            requestContactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    private fun hasContactsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun completeOnboardingAndOpenMain(permissionGranted: Boolean) {
        if (hasCompletedOnboardingFlow) return
        hasCompletedOnboardingFlow = true

        val container = (application as CatContactApp).container
        container.appPreferences.hasCompletedOnboarding = true
        container.appPreferences.isSyncConsentGranted = permissionGranted
        container.appPreferences.isSyncBannerDismissed = false

        if (permissionGranted) {
            container.contactSyncManager.launchBackgroundSync(ignoreCooldown = true)
        }

        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
