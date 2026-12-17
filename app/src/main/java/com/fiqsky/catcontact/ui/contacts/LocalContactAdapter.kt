package com.fiqsky.catcontact.ui.contacts

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.fiqsky.catcontact.R
import com.fiqsky.catcontact.data.model.ContactListItem
import com.fiqsky.catcontact.data.model.LocalContact
import com.fiqsky.catcontact.data.model.PhonePreviewSummary
import com.fiqsky.catcontact.data.model.SpamStatus
import com.fiqsky.catcontact.databinding.ItemLocalContactBinding
import com.fiqsky.catcontact.util.PhoneNumberNormalizer

class LocalContactAdapter(
    private val onContactClick: (LocalContact) -> Unit
) : ListAdapter<ContactListItem, LocalContactAdapter.ContactViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ContactViewHolder {
        val binding = ItemLocalContactBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ContactViewHolder(binding, onContactClick)
    }

    override fun onBindViewHolder(holder: ContactViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ContactViewHolder(
        private val binding: ItemLocalContactBinding,
        private val onContactClick: (LocalContact) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: ContactListItem) {
            val contact = item.contact
            binding.tvContactName.text = contact.name
            binding.tvContactPhone.text =
                PhoneNumberNormalizer.formatForDisplay(contact.normalizedNumber)
            binding.tvContactInitial.text =
                contact.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?"

            bindPreviewChips(item.preview)
            binding.root.setOnClickListener { onContactClick(contact) }
        }

        private fun bindPreviewChips(preview: PhonePreviewSummary?) {
            if (preview == null || (!preview.hasSpamWarning && !preview.hasCommunityTag)) {
                binding.layoutContactBadges.isVisible = false
                binding.cardContactSpamChip.isVisible = false
                binding.cardContactTagChip.isVisible = false
                return
            }

            val context = binding.root.context
            binding.layoutContactBadges.isVisible = true

            if (preview.hasSpamWarning) {
                binding.cardContactSpamChip.isVisible = true
                val isSpam = preview.spamStatus == SpamStatus.SPAM
                val bgColor = ContextCompat.getColor(
                    context,
                    if (isSpam) R.color.status_spam_bg else R.color.status_warning_bg
                )
                val fgColor = ContextCompat.getColor(
                    context,
                    if (isSpam) R.color.status_spam_fg else R.color.status_warning_fg
                )
                binding.cardContactSpamChip.setCardBackgroundColor(bgColor)
                binding.ivContactSpamIcon.setColorFilter(fgColor)
                binding.tvContactSpamChip.setTextColor(fgColor)
                binding.tvContactSpamChip.text = if (isSpam) {
                    context.getString(R.string.contacts_chip_spam_format, preview.spamReportCount)
                } else {
                    context.getString(R.string.contacts_chip_warning_format, preview.spamReportCount)
                }
            } else {
                binding.cardContactSpamChip.isVisible = false
            }

            if (preview.hasCommunityTag) {
                binding.cardContactTagChip.isVisible = true
                val topTag = preview.communityTopTag.orEmpty()
                binding.tvContactTagChip.text =
                    context.getString(R.string.contacts_chip_tag_format, topTag)
            } else {
                binding.cardContactTagChip.isVisible = false
            }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<ContactListItem>() {
        override fun areItemsTheSame(oldItem: ContactListItem, newItem: ContactListItem): Boolean {
            return oldItem.contact.normalizedNumber == newItem.contact.normalizedNumber
        }

        override fun areContentsTheSame(oldItem: ContactListItem, newItem: ContactListItem): Boolean {
            return oldItem == newItem
        }
    }
}
