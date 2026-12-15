package com.fiqsky.catcontact.ui.search

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.fiqsky.catcontact.CatContactApp
import com.fiqsky.catcontact.R
import com.fiqsky.catcontact.ads.AdPlaceholderManager
import com.fiqsky.catcontact.databinding.FragmentSearchBinding
import com.fiqsky.catcontact.ui.ContactsPermissionRequester
import com.fiqsky.catcontact.ui.MainTabNavigator
import com.fiqsky.catcontact.ui.MainViewModel
import com.fiqsky.catcontact.util.KeyboardUtils
import com.fiqsky.catcontact.util.MainViewModelFactory
import com.fiqsky.catcontact.util.PhoneNumberNormalizer
import kotlinx.coroutines.launch

class SearchFragment : Fragment() {

    private var _binding: FragmentSearchBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MainViewModel by activityViewModels {
        MainViewModelFactory((requireActivity().application as CatContactApp).container)
    }

    private lateinit var historyAdapter: SearchHistoryAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSearchBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupRecyclerView()
        setupListeners()
        AdPlaceholderManager.configureBannerSlot(binding.adBannerContainer)
        observeViewModel()
    }

    override fun onResume() {
        super.onResume()
        viewModel.reloadSearchHistory()
    }

    private fun setupRecyclerView() {
        historyAdapter = SearchHistoryAdapter { item ->
            binding.etPhoneInput.setText(item.normalizedPhone)
            binding.etPhoneInput.setSelection(item.normalizedPhone.length)
            navigateToSearchResult(item.normalizedPhone)
        }
        binding.rvSearchHistory.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = historyAdapter
        }
    }

    private fun setupListeners() {
        binding.etPhoneInput.doAfterTextChanged { editable ->
            binding.tilPhoneInput.error = null
            val raw = editable?.toString().orEmpty().trim()
            if (raw.isEmpty()) {
                binding.tilPhoneInput.helperText = null
            } else {
                val normalized = PhoneNumberNormalizer.normalize(raw)
                binding.tilPhoneInput.helperText = if (normalized != null) {
                    getString(
                        R.string.search_helper_normalized,
                        PhoneNumberNormalizer.formatForDisplay(normalized)
                    )
                } else {
                    getString(R.string.search_helper_min_digits)
                }
            }
        }

        binding.etPhoneInput.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                binding.scrollSearch.postDelayed({
                    _binding?.let { current ->
                        current.scrollSearch.smoothScrollTo(0, current.cardSearchInput.top)
                    }
                }, 150L)
            }
        }

        binding.btnSearch.setOnClickListener {
            navigateToSearchResult(binding.etPhoneInput.text?.toString().orEmpty())
        }

        binding.etPhoneInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                navigateToSearchResult(binding.etPhoneInput.text?.toString().orEmpty())
                true
            } else {
                false
            }
        }

        binding.btnPasteClipboard.setOnClickListener {
            pasteFromClipboard()
        }

        binding.btnPickContact.setOnClickListener {
            hideKeyboard()
            (activity as? MainTabNavigator)?.openContactsTabAndFocusSearch()
        }

        binding.btnEnableSync.setOnClickListener {
            (activity as? ContactsPermissionRequester)
                ?.requestContactsPermission(triggerAutoSyncAfterGrant = true)
        }

        binding.btnDismissBanner.setOnClickListener {
            viewModel.dismissSyncBanner()
        }

        binding.btnClearHistory.setOnClickListener {
            viewModel.clearSearchHistory()
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.shouldShowSyncBanner.collect { showBanner ->
                        binding.cardSyncBanner.isVisible = showBanner
                    }
                }

                launch {
                    viewModel.searchHistory.collect { items ->
                        historyAdapter.submitList(items)
                        binding.tvHistoryEmpty.isVisible = items.isEmpty()
                        binding.btnClearHistory.isVisible = items.isNotEmpty()
                    }
                }
            }
        }
    }

    private fun navigateToSearchResult(rawInput: String) {
        hideKeyboard()
        binding.tilPhoneInput.error = null
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            binding.tilPhoneInput.error = "Masukkan nomor telepon terlebih dahulu"
            return
        }

        val normalized = PhoneNumberNormalizer.normalize(trimmed)
        if (normalized == null) {
            binding.tilPhoneInput.error =
                "Nomor tidak valid (minimal 8 digit, bukan kode * atau #)"
            return
        }

        AdPlaceholderManager.showInterstitialThenProceed(requireActivity()) {
            SearchResultActivity.start(requireContext(), normalized)
        }
    }

    private fun pasteFromClipboard() {
        val clipboard =
            requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard == null || !clipboard.hasPrimaryClip()) {
            showToast("Clipboard tidak berisi teks atau nomor")
            return
        }

        val description = clipboard.primaryClipDescription
        val isTextMime = description != null && (
            description.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) ||
                description.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)
            )

        if (!isTextMime) {
            showToast("Clipboard tidak berisi teks atau nomor")
            return
        }

        val rawText = try {
            val clipData = clipboard.primaryClip
            if (clipData != null && clipData.itemCount > 0) {
                clipData.getItemAt(0)?.coerceToText(requireContext())?.toString()
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }

        if (rawText.isNullOrBlank()) {
            showToast("Clipboard tidak berisi teks atau nomor")
            return
        }

        val filtered = rawText.replace(VALID_CLIPBOARD_PHONE_CHARS_REGEX, "").trim()
        if (filtered.isEmpty() || filtered.none { it.isDigit() }) {
            showToast("Clipboard tidak berisi teks atau nomor")
            return
        }

        binding.etPhoneInput.setText(filtered)
        binding.etPhoneInput.setSelection(filtered.length)
        navigateToSearchResult(filtered)
    }

    private fun hideKeyboard() {
        KeyboardUtils.hideKeyboardAndClearFocus(requireActivity(), binding.etPhoneInput)
    }

    private fun showToast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        val VALID_CLIPBOARD_PHONE_CHARS_REGEX = Regex("[^0-9+\\-()\\s]")
    }
}
