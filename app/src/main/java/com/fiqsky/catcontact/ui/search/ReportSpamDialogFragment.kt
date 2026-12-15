package com.fiqsky.catcontact.ui.search

import android.app.Dialog
import android.os.Bundle
import androidx.fragment.app.DialogFragment
import com.fiqsky.catcontact.R
import com.fiqsky.catcontact.data.model.SpamCategory
import com.fiqsky.catcontact.util.PhoneNumberNormalizer
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class ReportSpamDialogFragment : DialogFragment() {

    private var selectedIndex: Int = 0

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val normalizedPhone = requireArguments().getString(ARG_NORMALIZED_PHONE).orEmpty()
        val formattedPhone = PhoneNumberNormalizer.formatForDisplay(normalizedPhone)
        val categories = SpamCategory.entries
        val labels = SpamCategory.allLabels()

        return MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.report_dialog_title_phone, formattedPhone))
            .setSingleChoiceItems(labels, selectedIndex) { _, which ->
                selectedIndex = which
            }
            .setNegativeButton(R.string.report_cancel, null)
            .setPositiveButton(R.string.report_submit) { _, _ ->
                val chosenCategory = categories.getOrElse(selectedIndex) { SpamCategory.LAINNYA }
                if (normalizedPhone.isNotBlank()) {
                    val result = Bundle().apply {
                        putString(RESULT_PHONE, normalizedPhone)
                        putString(RESULT_CATEGORY_LABEL, chosenCategory.label)
                    }
                    parentFragmentManager.setFragmentResult(REQUEST_KEY, result)
                }
            }
            .create()
    }

    companion object {
        const val TAG = "ReportSpamDialog"
        const val REQUEST_KEY = "report_spam_request"
        const val RESULT_PHONE = "result_phone"
        const val RESULT_CATEGORY_LABEL = "result_category_label"
        private const val ARG_NORMALIZED_PHONE = "arg_normalized_phone"

        fun newInstance(normalizedPhone: String): ReportSpamDialogFragment {
            return ReportSpamDialogFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_NORMALIZED_PHONE, normalizedPhone)
                }
            }
        }
    }
}
