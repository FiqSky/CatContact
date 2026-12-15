package com.fiqsky.catcontact.ui.search

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.fiqsky.catcontact.data.model.PhoneComment
import com.fiqsky.catcontact.databinding.ItemPhoneCommentBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PhoneCommentAdapter :
    ListAdapter<PhoneComment, PhoneCommentAdapter.CommentViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CommentViewHolder {
        val binding = ItemPhoneCommentBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return CommentViewHolder(binding)
    }

    override fun onBindViewHolder(holder: CommentViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class CommentViewHolder(
        private val binding: ItemPhoneCommentBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        private val dateFormat =
            SimpleDateFormat("dd MMM, HH:mm", Locale.forLanguageTag("id-ID"))

        fun bind(item: PhoneComment) {
            val displaySender = formatContributorDisplay(item.senderAlias, item.senderUid)
            binding.tvCommentSender.text = displaySender
            binding.tvCommentAvatarInitial.text =
                displaySender.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "K"
            binding.ivCommentVerified.isVisible = item.isVerified
            binding.tvCommentText.text = item.text
            binding.tvCommentTime.text = if (item.timestamp > 0L) {
                dateFormat.format(Date(item.timestamp))
            } else {
                ""
            }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<PhoneComment>() {
        override fun areItemsTheSame(oldItem: PhoneComment, newItem: PhoneComment): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: PhoneComment, newItem: PhoneComment): Boolean {
            return oldItem == newItem
        }
    }

    companion object {
        private const val SHORT_UID_LENGTH = 5

        fun formatContributorDisplay(alias: String, senderUid: String): String {
            val shortUid = senderUid.trim().take(SHORT_UID_LENGTH)
            val maskedId = if (shortUid.isNotEmpty()) "$shortUid..." else "Anon..."
            val cleanedAlias = alias.trim()
            return if (
                cleanedAlias.isEmpty() ||
                cleanedAlias.equals("Kontributor", ignoreCase = true) ||
                cleanedAlias == shortUid
            ) {
                maskedId
            } else {
                "$cleanedAlias ($maskedId)"
            }
        }
    }
}
