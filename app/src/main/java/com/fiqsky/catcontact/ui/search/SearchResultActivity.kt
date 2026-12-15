package com.fiqsky.catcontact.ui.search

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import com.fiqsky.catcontact.CatContactApp
import com.fiqsky.catcontact.R
import com.fiqsky.catcontact.ads.AdPlaceholderManager
import com.fiqsky.catcontact.data.model.AnalyticsAction
import com.fiqsky.catcontact.data.model.PhoneLookupResult
import com.fiqsky.catcontact.data.model.SpamCategory
import com.fiqsky.catcontact.data.model.SpamStatus
import com.fiqsky.catcontact.databinding.ActivitySearchResultBinding
import com.fiqsky.catcontact.util.KeyboardUtils
import com.fiqsky.catcontact.util.MainViewModelFactory
import com.fiqsky.catcontact.util.PhoneNumberNormalizer
import kotlinx.coroutines.launch

class SearchResultActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySearchResultBinding

    private val viewModel: SearchResultViewModel by viewModels {
        MainViewModelFactory((application as CatContactApp).container)
    }

    private lateinit var tagAdapter: TagAdapter
    private lateinit var commentAdapter: PhoneCommentAdapter
    private var selectedEmptyTitle: String? = null

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        KeyboardUtils.dismissOnOutsideTouch(this, ev)
        return super.dispatchTouchEvent(ev)
    }
    private var targetNormalizedPhone: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySearchResultBinding.inflate(layoutInflater)
        setContentView(binding.root)

        targetNormalizedPhone = intent.getStringExtra(EXTRA_NORMALIZED_PHONE).orEmpty()
        if (targetNormalizedPhone.isBlank()) {
            finish()
            return
        }

        setupToolbar()
        setupRecyclerViews()
        setupCommentListeners()
        setupHoldToCopyListeners()
        setupFragmentResultListener()
        AdPlaceholderManager.configureBannerSlot(binding.adBannerContainer)
        observeViewModel()

        if (savedInstanceState == null) {
            viewModel.lookupPhoneNumber(targetNormalizedPhone)
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshCommentEligibility()
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun setupRecyclerViews() {
        tagAdapter = TagAdapter()
        binding.rvTags.apply {
            layoutManager = LinearLayoutManager(this@SearchResultActivity)
            adapter = tagAdapter
            addItemDecoration(
                DividerItemDecoration(this@SearchResultActivity, DividerItemDecoration.VERTICAL)
            )
        }

        commentAdapter = PhoneCommentAdapter()
        binding.rvComments.apply {
            layoutManager = LinearLayoutManager(this@SearchResultActivity)
            adapter = commentAdapter
            addItemDecoration(
                DividerItemDecoration(this@SearchResultActivity, DividerItemDecoration.VERTICAL)
            )
        }
    }

    private fun setupHoldToCopyListeners() {
        val copyListener = View.OnLongClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            copyPhoneToClipboard(targetNormalizedPhone)
            true
        }
        binding.tvResultPhone.setOnLongClickListener(copyListener)
        binding.tvEmptyPhone.setOnLongClickListener(copyListener)
    }

    private fun copyPhoneToClipboard(normalizedPhone: String) {
        val formatted = PhoneNumberNormalizer.formatForDisplay(normalizedPhone)
        val clipboard = getSystemService(ClipboardManager::class.java)
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("Nomor Telepon", formatted))
            Toast.makeText(
                this,
                getString(R.string.phone_copied_to_clipboard, formatted),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun setupCommentListeners() {
        updateSendButtonState()

        binding.etCommentInput.doAfterTextChanged {
            binding.tilCommentInput.error = null
            updateSendButtonState()
        }

        binding.etCommentInput.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                binding.scrollResult.postDelayed({
                    binding.scrollResult.smoothScrollTo(0, binding.cardComments.bottom)
                }, 200L)
            }
        }

        binding.btnSendComment.setOnClickListener {
            binding.tilCommentInput.error = null
            val text = binding.etCommentInput.text?.toString().orEmpty().trim()
            if (text.isEmpty()) {
                binding.tilCommentInput.error = "Komentar tidak boleh kosong"
                return@setOnClickListener
            }
            hideKeyboard()
            viewModel.submitComment(targetNormalizedPhone, text)
        }
    }

    private fun updateSendButtonState() {
        val isSubmitting = viewModel.isSubmittingComment.value
        val hasText = !binding.etCommentInput.text?.toString().isNullOrBlank()
        binding.btnSendComment.isEnabled = !isSubmitting && hasText
        binding.btnSendComment.text = if (isSubmitting) {
            getString(R.string.comments_sending)
        } else {
            getString(R.string.comments_send)
        }
    }

    private fun setupFragmentResultListener() {
        supportFragmentManager.setFragmentResultListener(
            ReportSpamDialogFragment.REQUEST_KEY,
            this
        ) { _, bundle ->
            val phone = bundle.getString(ReportSpamDialogFragment.RESULT_PHONE).orEmpty()
            val label = bundle.getString(ReportSpamDialogFragment.RESULT_CATEGORY_LABEL).orEmpty()
            if (phone.isNotBlank()) {
                viewModel.submitSpamReport(phone, SpamCategory.fromLabel(label))
            }
        }
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        renderState(state)
                    }
                }

                launch {
                    viewModel.canPostComment.collect {
                        updateCommentInputVisibility()
                    }
                }

                launch {
                    viewModel.hasCommentedByCurrentUser.collect {
                        updateCommentInputVisibility()
                    }
                }

                launch {
                    viewModel.isSubmittingComment.collect {
                        updateSendButtonState()
                    }
                }

                launch {
                    viewModel.commentSubmittedEvent.collect {
                        binding.etCommentInput.setText("")
                        binding.tilCommentInput.error = null
                        updateSendButtonState()
                    }
                }

                launch {
                    viewModel.toastMessageEvent.collect { message ->
                        Toast.makeText(this@SearchResultActivity, message, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun updateCommentInputVisibility() {
        val canComment = viewModel.canPostComment.value
        val alreadyCommented = viewModel.hasCommentedByCurrentUser.value

        when {
            !canComment -> {
                binding.layoutCommentInput.isVisible = false
                binding.cardCommentLocked.isVisible = true
                binding.tvCommentLockedNotice.text = getString(R.string.comments_locked_notice)
            }

            alreadyCommented -> {
                binding.layoutCommentInput.isVisible = false
                binding.cardCommentLocked.isVisible = true
                binding.tvCommentLockedNotice.text = getString(R.string.comments_already_commented)
            }

            else -> {
                binding.layoutCommentInput.isVisible = true
                binding.cardCommentLocked.isVisible = false
            }
        }
    }

    private fun renderState(state: SearchUiState) {
        binding.layoutLoading.isVisible = state is SearchUiState.Loading
        binding.cardErrorState.isVisible = state is SearchUiState.Error
        binding.cardEmptyState.isVisible = state is SearchUiState.NotFound
        binding.layoutSearchResult.isVisible = state is SearchUiState.Found
        binding.cardComments.isVisible =
            state is SearchUiState.Found || state is SearchUiState.NotFound

        when (state) {
            is SearchUiState.Idle,
            is SearchUiState.Loading -> Unit

            is SearchUiState.Error -> {
                binding.tvErrorMessage.text = state.message
                binding.btnRetrySearch.setOnClickListener {
                    viewModel.lookupPhoneNumber(state.lastQuery ?: targetNormalizedPhone)
                }
            }

            is SearchUiState.NotFound -> {
                val formatted = PhoneNumberNormalizer.formatForDisplay(state.normalizedPhone)
                val emptyTitle = selectedEmptyTitle ?: run {
                    val candidates = resources.getStringArray(R.array.empty_search_titles)
                    val picked = candidates.randomOrNull() ?: getString(R.string.empty_search_title)
                    selectedEmptyTitle = picked
                    picked
                }
                binding.tvEmptyTitle.text = emptyTitle
                binding.tvEmptyPhone.text = formatted
                binding.tvEmptyDesc.text = getString(R.string.empty_search_desc, formatted)
                binding.btnEmptyCall.setOnClickListener { openDialer(state.normalizedPhone) }
                binding.btnEmptyWhatsapp.setOnClickListener { openWhatsApp(state.normalizedPhone) }
                binding.btnEmptyReportSpam.setOnClickListener {
                    showReportSpamDialog(state.normalizedPhone)
                }
                commentAdapter.submitList(emptyList())
                binding.tvCommentsEmpty.isVisible = true
                binding.rvComments.isVisible = false
            }

            is SearchUiState.Found -> {
                bindFoundResult(state.result)
            }
        }
    }

    private fun bindFoundResult(result: PhoneLookupResult) {
        val displayTitle = result.topTag ?: getString(R.string.result_unknown_tag)
        binding.tvTopTag.text = displayTitle
        binding.tvResultInitial.text =
            result.topTag?.trim()?.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
        binding.tvResultPhone.text = PhoneNumberNormalizer.formatForDisplay(result.normalizedPhone)

        when (result.spamStatus) {
            SpamStatus.SAFE -> {
                binding.cardSpamBadge.setCardBackgroundColor(
                    ContextCompat.getColor(this, R.color.status_safe_bg)
                )
                binding.ivSpamBadge.setImageResource(R.drawable.ic_shield_check_24)
                binding.ivSpamBadge.setColorFilter(
                    ContextCompat.getColor(this, R.color.status_safe_fg)
                )
                binding.tvSpamBadge.text = getString(R.string.status_safe)
                binding.tvSpamBadge.setTextColor(
                    ContextCompat.getColor(this, R.color.status_safe_fg)
                )
            }

            SpamStatus.WARNING -> {
                binding.cardSpamBadge.setCardBackgroundColor(
                    ContextCompat.getColor(this, R.color.status_warning_bg)
                )
                binding.ivSpamBadge.setImageResource(R.drawable.ic_warning_24)
                binding.ivSpamBadge.setColorFilter(
                    ContextCompat.getColor(this, R.color.status_warning_fg)
                )
                binding.tvSpamBadge.text =
                    getString(R.string.status_warning, result.spamReportCount)
                binding.tvSpamBadge.setTextColor(
                    ContextCompat.getColor(this, R.color.status_warning_fg)
                )
            }

            SpamStatus.SPAM -> {
                binding.cardSpamBadge.setCardBackgroundColor(
                    ContextCompat.getColor(this, R.color.status_spam_bg)
                )
                binding.ivSpamBadge.setImageResource(R.drawable.ic_warning_24)
                binding.ivSpamBadge.setColorFilter(
                    ContextCompat.getColor(this, R.color.status_spam_fg)
                )
                binding.tvSpamBadge.text =
                    getString(R.string.status_spam, result.spamReportCount)
                binding.tvSpamBadge.setTextColor(
                    ContextCompat.getColor(this, R.color.status_spam_fg)
                )
            }
        }

        if (result.spamReportCount > 0 && !result.topSpamCategory.isNullOrBlank()) {
            binding.tvTopSpamCategory.isVisible = true
            binding.tvTopSpamCategory.text = getString(
                R.string.top_spam_category_format,
                result.topSpamCategory,
                result.topSpamCategoryCount,
                result.spamReportCount
            )
        } else {
            binding.tvTopSpamCategory.isVisible = false
        }

        binding.tvContributorSummary.text =
            "${result.totalContributors} catatan nama • ${result.tags.size} variasi tag"

        tagAdapter.submitList(result.tags)
        binding.tvNoTags.isVisible = result.tags.isEmpty()
        binding.rvTags.isVisible = result.tags.isNotEmpty()

        commentAdapter.submitList(result.comments)
        binding.tvCommentsEmpty.isVisible = result.comments.isEmpty()
        binding.rvComments.isVisible = result.comments.isNotEmpty()

        binding.btnCall.setOnClickListener { openDialer(result.normalizedPhone) }
        binding.btnWhatsapp.setOnClickListener { openWhatsApp(result.normalizedPhone) }

        binding.btnReportSpam.isEnabled = !result.hasReportedByCurrentUser
        binding.btnReportSpam.text = if (result.hasReportedByCurrentUser) {
            getString(R.string.action_already_reported)
        } else {
            getString(R.string.action_report_spam)
        }
        binding.btnReportSpam.setOnClickListener {
            showReportSpamDialog(result.normalizedPhone)
        }
    }

    private fun openDialer(normalizedPhone: String) {
        viewModel.recordActionAnalytics(normalizedPhone, AnalyticsAction.CALL)
        val intent = Intent(Intent.ACTION_DIAL, "tel:+$normalizedPhone".toUri())
        startActivity(intent)
    }

    private fun openWhatsApp(normalizedPhone: String) {
        viewModel.recordActionAnalytics(normalizedPhone, AnalyticsAction.WHATSAPP)
        val waUri = Uri.parse("https://wa.me/$normalizedPhone")
        val intent = Intent(Intent.ACTION_VIEW, waUri)
        if (intent.resolveActivity(packageManager) != null) {
            startActivity(intent)
        } else {
            Toast.makeText(
                this,
                "Tidak ditemukan aplikasi WhatsApp atau browser.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun showReportSpamDialog(normalizedPhone: String) {
        if (supportFragmentManager.findFragmentByTag(ReportSpamDialogFragment.TAG) == null) {
            ReportSpamDialogFragment.newInstance(normalizedPhone)
                .show(supportFragmentManager, ReportSpamDialogFragment.TAG)
        }
    }

    private fun hideKeyboard() {
        KeyboardUtils.hideKeyboardAndClearFocus(this, binding.etCommentInput)
    }

    companion object {
        private const val EXTRA_NORMALIZED_PHONE = "extra_normalized_phone"

        fun start(context: Context, normalizedPhone: String) {
            val intent = Intent(context, SearchResultActivity::class.java).apply {
                putExtra(EXTRA_NORMALIZED_PHONE, normalizedPhone)
            }
            context.startActivity(intent)
        }
    }
}
