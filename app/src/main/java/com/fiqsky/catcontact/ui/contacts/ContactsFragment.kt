package com.fiqsky.catcontact.ui.contacts

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.fiqsky.catcontact.CatContactApp
import com.fiqsky.catcontact.ads.AdPlaceholderManager
import com.fiqsky.catcontact.databinding.FragmentContactsBinding
import com.fiqsky.catcontact.ui.ContactsPermissionRequester
import com.fiqsky.catcontact.ui.MainViewModel
import com.fiqsky.catcontact.ui.search.SearchResultActivity
import com.fiqsky.catcontact.util.KeyboardUtils
import com.fiqsky.catcontact.util.MainViewModelFactory
import kotlinx.coroutines.launch

class ContactsFragment : Fragment() {

    private var _binding: FragmentContactsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MainViewModel by activityViewModels {
        MainViewModelFactory((requireActivity().application as CatContactApp).container)
    }

    private lateinit var contactAdapter: LocalContactAdapter
    private var pendingFocusSearch: Boolean = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentContactsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        contactAdapter = LocalContactAdapter { contact ->
            AdPlaceholderManager.showInterstitialThenProceed(requireActivity()) {
                SearchResultActivity.start(requireContext(), contact.normalizedNumber)
            }
        }

        binding.rvLocalContacts.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = contactAdapter
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                    if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                        prefetchVisibleRange()
                    }
                }
            })
        }

        binding.etContactSearch.doAfterTextChanged { editable ->
            viewModel.filterContacts(editable?.toString().orEmpty())
        }

        binding.etContactSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                KeyboardUtils.hideKeyboardAndClearFocus(requireActivity(), binding.etContactSearch)
                true
            } else {
                false
            }
        }

        binding.btnGrantContactsPermission.setOnClickListener {
            (activity as? ContactsPermissionRequester)
                ?.requestContactsPermission(triggerAutoSyncAfterGrant = true)
        }

        observeState()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshContactPreviewsFromCache()
        viewModel.refreshLocalContacts()
        if (pendingFocusSearch && !isHidden) {
            applyFocusToSearchInput()
        }
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden && pendingFocusSearch) {
            applyFocusToSearchInput()
        }
    }

    fun focusSearchInput() {
        if (_binding == null || isHidden) {
            pendingFocusSearch = true
            return
        }
        applyFocusToSearchInput()
    }

    private fun applyFocusToSearchInput() {
        pendingFocusSearch = false
        val currentBinding = _binding ?: return
        if (!currentBinding.tilContactSearch.isVisible) return

        currentBinding.appBarContacts.setExpanded(true, false)
        currentBinding.etContactSearch.post {
            val editText = _binding?.etContactSearch ?: return@post
            editText.requestFocus()
            val imm =
                requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(editText, 0)
        }
    }

    private fun prefetchVisibleRange() {
        val currentBinding = _binding ?: return
        val lm = currentBinding.rvLocalContacts.layoutManager as? LinearLayoutManager ?: return
        val itemCount = contactAdapter.itemCount
        if (itemCount == 0) return

        val first = lm.findFirstVisibleItemPosition().coerceAtLeast(0)
        val last = lm.findLastVisibleItemPosition().coerceAtLeast(first)
        val endLookahead = (last + 6).coerceAtMost(itemCount - 1)
        val visibleNumbers = (first..endLookahead).map { index ->
            contactAdapter.currentList[index].contact.normalizedNumber
        }
        viewModel.prefetchContactPreviews(visibleNumbers)
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.contactsUiState.collect { state ->
                    binding.cardContactsPermission.isVisible =
                        state is ContactsUiState.PermissionRequired
                    binding.progressContacts.isVisible = state is ContactsUiState.Loading
                    binding.tilContactSearch.isVisible = state !is ContactsUiState.PermissionRequired

                    when (state) {
                        is ContactsUiState.PermissionRequired -> {
                            binding.rvLocalContacts.isVisible = false
                            binding.tvContactsEmpty.isVisible = false
                        }

                        is ContactsUiState.Loading -> {
                            binding.rvLocalContacts.isVisible = false
                            binding.tvContactsEmpty.isVisible = false
                        }

                        is ContactsUiState.Loaded -> {
                            contactAdapter.submitList(state.contacts) {
                                prefetchVisibleRange()
                            }
                            binding.rvLocalContacts.isVisible = state.contacts.isNotEmpty()
                            binding.tvContactsEmpty.isVisible = state.contacts.isEmpty()
                            if (pendingFocusSearch && !isHidden) {
                                applyFocusToSearchInput()
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
