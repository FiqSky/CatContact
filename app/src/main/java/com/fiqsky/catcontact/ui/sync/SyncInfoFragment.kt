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
import com.fiqsky.catcontact.CatContactApp
import com.fiqsky.catcontact.R
import com.fiqsky.catcontact.databinding.DialogEditAliasBinding
import com.fiqsky.catcontact.databinding.FragmentSyncInfoBinding
import com.fiqsky.catcontact.ui.ContactsPermissionRequester
import com.fiqsky.catcontact.ui.MainViewModel
import com.fiqsky.catcontact.util.MainViewModelFactory
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

class SyncInfoFragment : Fragment() {

    private var _binding: FragmentSyncInfoBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MainViewModel by activityViewModels {
        MainViewModelFactory((requireActivity().application as CatContactApp).container)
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
            }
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
