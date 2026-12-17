package com.fiqsky.catcontact.ui.sync

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.fiqsky.catcontact.BuildConfig
import com.fiqsky.catcontact.CatContactApp
import com.fiqsky.catcontact.R
import com.fiqsky.catcontact.data.model.UpdateUiState
import com.fiqsky.catcontact.databinding.DialogEditAliasBinding
import com.fiqsky.catcontact.databinding.FragmentSyncInfoBinding
import com.fiqsky.catcontact.ui.ContactsPermissionRequester
import com.fiqsky.catcontact.ui.MainViewModel
import com.fiqsky.catcontact.ui.update.AppUpdateBottomSheet
import com.fiqsky.catcontact.util.MainViewModelFactory
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

class SyncInfoFragment : Fragment() {

    private var _binding: FragmentSyncInfoBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MainViewModel by activityViewModels {
        MainViewModelFactory((requireActivity().application as CatContactApp).container)
    }

    private val updateManager by lazy {
        (requireActivity().application as CatContactApp).container.appUpdateManager
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSyncInfoBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnEditAlias.setOnClickListener {
            showEditAliasDialog()
        }

        binding.btnEnableContactsAccess.setOnClickListener {
            (activity as? ContactsPermissionRequester)
                ?.requestContactsPermission(triggerAutoSyncAfterGrant = true)
        }

        binding.tvAppVersion.text = getString(R.string.app_version_format, BuildConfig.VERSION_NAME)
        binding.btnCheckUpdate.setOnClickListener {
            val current = updateManager.updateState.value
            if (current is UpdateUiState.Available ||
                current is UpdateUiState.Downloading ||
                current is UpdateUiState.ReadyToInstall ||
                current is UpdateUiState.PermissionRequired
            ) {
                showUpdateSheet()
            } else {
                updateManager.checkForUpdates(isManual = true)
            }
        }

        observeState()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshVerificationStatus()
        updateContactsAccessButton()
    }

    private fun updateContactsAccessButton() {
        binding.btnEnableContactsAccess.isVisible = !viewModel.hasReadContactsPermission()
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.contributorAlias.collect { alias ->
                        renderIdentity(alias, viewModel.isContactVerified.value)
                    }
                }

                launch {
                    viewModel.isContactVerified.collect { isVerified ->
                        renderIdentity(viewModel.contributorAlias.value, isVerified)
                        updateContactsAccessButton()
                    }
                }

                launch {
                    viewModel.currentUid.collect { uid ->
                        binding.tvFirebaseUid.text = if (uid != null) {
                            getString(R.string.sync_uid_label, uid)
                        } else {
                            getString(R.string.sync_uid_not_ready)
                        }
                    }
                }

                launch {
                    updateManager.updateState.collect { state ->
                        val isChecking = state is UpdateUiState.Checking
                        val hasPendingUpdate = state is UpdateUiState.Available ||
                            state is UpdateUiState.Downloading ||
                            state is UpdateUiState.ReadyToInstall ||
                            state is UpdateUiState.PermissionRequired
                        binding.btnCheckUpdate.isEnabled = !isChecking
                        binding.btnCheckUpdate.text = getString(
                            when {
                                isChecking -> R.string.action_checking_update
                                hasPendingUpdate -> R.string.action_view_update
                                else -> R.string.action_check_update
                            }
                        )
                    }
                }
            }
        }
    }

    private fun showUpdateSheet() {
        val fm = requireActivity().supportFragmentManager
        if (fm.findFragmentByTag(AppUpdateBottomSheet.TAG) == null) {
            AppUpdateBottomSheet.newInstance().show(fm, AppUpdateBottomSheet.TAG)
        }
    }

    private fun renderIdentity(alias: String, isVerified: Boolean) {
        val displayName = alias.ifBlank { getString(R.string.hero_default_alias) }
        binding.tvHeroGreeting.text = getString(R.string.hero_greeting_format, displayName)
        binding.tvContributorAlias.text = getString(R.string.sync_alias_label, displayName)
        binding.ivAliasVerifiedBadge.isVisible = isVerified
    }

    private fun showEditAliasDialog() {
        val dialogBinding = DialogEditAliasBinding.inflate(layoutInflater)
        val currentAlias = viewModel.contributorAlias.value
        dialogBinding.etAlias.setText(currentAlias)
        dialogBinding.etAlias.setSelection(currentAlias.length)

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.edit_alias_dialog_title)
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.report_cancel, null)
            .setPositiveButton(R.string.action_save) { _, _ ->
                val entered = dialogBinding.etAlias.text?.toString().orEmpty()
                viewModel.updateContributorAlias(entered)
            }
            .create()

        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dialog.show()
        dialogBinding.etAlias.requestFocus()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
