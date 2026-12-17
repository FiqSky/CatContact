package com.fiqsky.catcontact.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.fiqsky.catcontact.CatContactApp
import com.fiqsky.catcontact.R
import com.fiqsky.catcontact.databinding.ActivityMainBinding
import com.fiqsky.catcontact.ui.contacts.ContactsFragment
import com.fiqsky.catcontact.ui.onboarding.OnboardingActivity
import com.fiqsky.catcontact.ui.search.SearchFragment
import com.fiqsky.catcontact.ui.sync.SyncInfoFragment
import com.fiqsky.catcontact.ui.update.AppUpdateBottomSheet
import com.fiqsky.catcontact.util.KeyboardUtils
import com.fiqsky.catcontact.util.MainViewModelFactory
import com.fiqsky.catcontact.util.SplashRevealHelper
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

interface ContactsPermissionRequester {
    fun requestContactsPermission(triggerAutoSyncAfterGrant: Boolean)
    fun openAppPermissionSettings()
}

interface MainTabNavigator {
    fun openContactsTabAndFocusSearch()
}

class MainActivity : AppCompatActivity(), ContactsPermissionRequester, MainTabNavigator {

    private lateinit var binding: ActivityMainBinding

    private val viewModel: MainViewModel by viewModels {
        MainViewModelFactory((application as CatContactApp).container)
    }

    private var pendingAutoSyncAfterGrant: Boolean = false

    private val requestContactsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.onPermissionUpdated(
            granted = isGranted,
            triggerAutoSync = isGranted && pendingAutoSyncAfterGrant
        )

        if (!isGranted && !shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)) {
            showPermissionSettingsDialog()
        }
    }

    private lateinit var searchFragment: SearchFragment
    private lateinit var contactsFragment: ContactsFragment
    private lateinit var syncInfoFragment: SyncInfoFragment
    private var activeTabId: Int = R.id.nav_search

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        val prefs = (application as CatContactApp).container.appPreferences
        if (!prefs.hasCompletedOnboarding) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (savedInstanceState == null) {
            SplashRevealHelper.attachCircularColorExit(
                activity = this,
                splashScreen = splashScreen,
                contentRoot = binding.root,
                appPreferences = prefs
            )
        }

        setupWindowInsets()
        setupFragments(savedInstanceState)
        setupBottomNavigation()
        observeGlobalEvents()

        if (savedInstanceState == null) {
            if (viewModel.hasReadContactsPermission()) {
                viewModel.triggerSilentDeltaSyncIfEligible()
            }
            (application as CatContactApp).container.appUpdateManager.checkForUpdates(isManual = false)
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        KeyboardUtils.dismissOnOutsideTouch(this, ev)
        return super.dispatchTouchEvent(ev)
    }

    private fun setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
            val systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            val imeInsets = windowInsets.getInsets(WindowInsetsCompat.Type.ime())
            val imeVisible = windowInsets.isVisible(WindowInsetsCompat.Type.ime())

            view.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                maxOf(systemBars.bottom, imeInsets.bottom)
            )
            binding.dividerBottomNav.isVisible = !imeVisible
            binding.bottomNavigation.isVisible = !imeVisible
            windowInsets
        }
        ViewCompat.requestApplyInsets(binding.root)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSyncBannerState()
        viewModel.refreshVerificationStatus()
        viewModel.refreshLocalContacts()
        if (viewModel.hasReadContactsPermission()) {
            viewModel.triggerSilentDeltaSyncIfEligible()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_ACTIVE_TAB, activeTabId)
    }

    private fun setupFragments(savedInstanceState: Bundle?) {
        val fm = supportFragmentManager
        if (savedInstanceState == null) {
            searchFragment = SearchFragment()
            contactsFragment = ContactsFragment()
            syncInfoFragment = SyncInfoFragment()

            fm.beginTransaction()
                .add(R.id.nav_host_container, syncInfoFragment, TAG_SYNC)
                .hide(syncInfoFragment)
                .add(R.id.nav_host_container, contactsFragment, TAG_CONTACTS)
                .hide(contactsFragment)
                .add(R.id.nav_host_container, searchFragment, TAG_SEARCH)
                .commit()
        } else {
            activeTabId = savedInstanceState.getInt(KEY_ACTIVE_TAB, R.id.nav_search)
            searchFragment = (fm.findFragmentByTag(TAG_SEARCH) as? SearchFragment) ?: SearchFragment()
            contactsFragment =
                (fm.findFragmentByTag(TAG_CONTACTS) as? ContactsFragment) ?: ContactsFragment()
            syncInfoFragment =
                (fm.findFragmentByTag(TAG_SYNC) as? SyncInfoFragment) ?: SyncInfoFragment()
            switchToTab(activeTabId, animate = false)
        }
    }

    private fun setupBottomNavigation() {
        binding.bottomNavigation.itemActiveIndex = tabIndexForId(activeTabId)
        binding.bottomNavigation.onItemSelected = { position ->
            switchToTab(tabIdForIndex(position))
        }
    }

    private fun tabIndexForId(itemId: Int): Int {
        return when (itemId) {
            R.id.nav_contacts -> TAB_INDEX_CONTACTS
            R.id.nav_sync -> TAB_INDEX_SYNC
            else -> TAB_INDEX_SEARCH
        }
    }

    private fun tabIdForIndex(index: Int): Int {
        return when (index) {
            TAB_INDEX_CONTACTS -> R.id.nav_contacts
            TAB_INDEX_SYNC -> R.id.nav_sync
            else -> R.id.nav_search
        }
    }

    private fun switchToTab(itemId: Int, animate: Boolean = true) {
        if (animate && itemId == activeTabId) return

        val oldTabId = activeTabId
        val oldIndex = tabIndexForId(oldTabId)
        val newIndex = tabIndexForId(itemId)
        activeTabId = itemId

        val currentFragment = fragmentForTabId(oldTabId)
        val targetFragment = fragmentForTabId(itemId)

        val transaction = supportFragmentManager.beginTransaction()
            .setReorderingAllowed(true)

        if (animate) {
            val (enterAnim, exitAnim) = if (newIndex >= oldIndex) {
                R.anim.tab_enter_right to R.anim.tab_exit_left
            } else {
                R.anim.tab_enter_left to R.anim.tab_exit_right
            }
            transaction
                .setCustomAnimations(enterAnim, exitAnim)
                .hide(currentFragment)
                .show(targetFragment)
        } else {
            transaction
                .hide(searchFragment)
                .hide(contactsFragment)
                .hide(syncInfoFragment)
                .show(targetFragment)
        }

        transaction.commit()
    }

    private fun fragmentForTabId(itemId: Int): Fragment {
        return when (itemId) {
            R.id.nav_contacts -> contactsFragment
            R.id.nav_sync -> syncInfoFragment
            else -> searchFragment
        }
    }

    override fun openContactsTabAndFocusSearch() {
        if (binding.bottomNavigation.itemActiveIndex != TAB_INDEX_CONTACTS) {
            binding.bottomNavigation.itemActiveIndex = TAB_INDEX_CONTACTS
        }
        if (activeTabId != R.id.nav_contacts) {
            switchToTab(R.id.nav_contacts)
        }
        contactsFragment.focusSearchInput()
    }

    private fun observeGlobalEvents() {
        val updateManager = (application as CatContactApp).container.appUpdateManager
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.toastMessageEvent.collect { message ->
                        Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
                    }
                }

                launch {
                    updateManager.toastEvent.collect { message ->
                        Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
                    }
                }

                launch {
                    updateManager.openSheetEvent.collect {
                        if (!isFinishing && !isDestroyed &&
                            supportFragmentManager.findFragmentByTag(AppUpdateBottomSheet.TAG) == null
                        ) {
                            AppUpdateBottomSheet.newInstance()
                                .show(supportFragmentManager, AppUpdateBottomSheet.TAG)
                        }
                    }
                }
            }
        }
    }

    override fun requestContactsPermission(triggerAutoSyncAfterGrant: Boolean) {
        pendingAutoSyncAfterGrant = triggerAutoSyncAfterGrant
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {
            viewModel.onPermissionUpdated(
                granted = true,
                triggerAutoSync = triggerAutoSyncAfterGrant
            )
        } else {
            requestContactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    override fun openAppPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        )
        startActivity(intent)
    }

    private fun showPermissionSettingsDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.contacts_permission_title)
            .setMessage("Izin kontak ditolak permanen. Buka Pengaturan Aplikasi untuk mengaktifkan izin Kontak secara manual.")
            .setNegativeButton(R.string.report_cancel, null)
            .setPositiveButton(R.string.open_app_settings) { _, _ ->
                openAppPermissionSettings()
            }
            .show()
    }

    private companion object {
        const val TAG_SEARCH = "tab_search"
        const val TAG_CONTACTS = "tab_contacts"
        const val TAG_SYNC = "tab_sync"
        const val KEY_ACTIVE_TAB = "active_tab_id"
        const val TAB_INDEX_SEARCH = 0
        const val TAB_INDEX_CONTACTS = 1
        const val TAB_INDEX_SYNC = 2
    }
}
