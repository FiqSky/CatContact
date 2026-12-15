package com.fiqsky.catcontact.ui.search

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.fiqsky.catcontact.R
import com.fiqsky.catcontact.data.model.SearchHistoryItem
import com.fiqsky.catcontact.data.model.SpamStatus
import com.fiqsky.catcontact.databinding.ItemSearchHistoryBinding
import com.fiqsky.catcontact.util.PhoneNumberNormalizer

class SearchHistoryAdapter(
    private val onItemClick: (SearchHistoryItem) -> Unit
) : ListAdapter<SearchHistoryItem, SearchHistoryAdapter.HistoryViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryViewHolder {
        val binding = ItemSearchHistoryBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return HistoryViewHolder(binding, onItemClick)
    }

    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class HistoryViewHolder(
        private val binding: ItemSearchHistoryBinding,
        private val onItemClick: (SearchHistoryItem) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: SearchHistoryItem) {
            val context = binding.root.context
            binding.tvHistoryName.text =
                item.displayName ?: context.getString(R.string.result_unknown_tag)
            binding.tvHistoryPhone.text =
                PhoneNumberNormalizer.formatForDisplay(item.normalizedPhone)

            when (item.spamStatus) {
                SpamStatus.SAFE -> {
                    binding.tvHistoryStatus.text = context.getString(R.string.status_safe)
                    binding.tvHistoryStatus.setTextColor(
                        ContextCompat.getColor(context, R.color.status_safe_fg)
                    )
                    binding.tvHistoryStatus.setBackgroundColor(
                        ContextCompat.getColor(context, R.color.status_safe_bg)
                    )
                }

                SpamStatus.WARNING -> {
                    binding.tvHistoryStatus.text = "Waspada"
                    binding.tvHistoryStatus.setTextColor(
                        ContextCompat.getColor(context, R.color.status_warning_fg)
                    )
                    binding.tvHistoryStatus.setBackgroundColor(
                        ContextCompat.getColor(context, R.color.status_warning_bg)
                    )
                }

                SpamStatus.SPAM -> {
                    binding.tvHistoryStatus.text = "Spam"
                    binding.tvHistoryStatus.setTextColor(
                        ContextCompat.getColor(context, R.color.status_spam_fg)
                    )
                    binding.tvHistoryStatus.setBackgroundColor(
                        ContextCompat.getColor(context, R.color.status_spam_bg)
                    )
                }
            }

            binding.root.setOnClickListener { onItemClick(item) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<SearchHistoryItem>() {
        override fun areItemsTheSame(
            oldItem: SearchHistoryItem,
            newItem: SearchHistoryItem
        ): Boolean = oldItem.normalizedPhone == newItem.normalizedPhone

        override fun areContentsTheSame(
            oldItem: SearchHistoryItem,
            newItem: SearchHistoryItem
        ): Boolean = oldItem == newItem
    }
}
