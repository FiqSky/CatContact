package com.fiqsky.catcontact.ui.search

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.fiqsky.catcontact.data.model.TagSummary
import com.fiqsky.catcontact.databinding.ItemTagSummaryBinding

class TagAdapter : ListAdapter<TagSummary, TagAdapter.TagViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TagViewHolder {
        val binding = ItemTagSummaryBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return TagViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TagViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class TagViewHolder(
        private val binding: ItemTagSummaryBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: TagSummary) {
            binding.tvTagName.text = item.tagName
            binding.tvTagCount.text = "${item.count} orang"
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<TagSummary>() {
        override fun areItemsTheSame(oldItem: TagSummary, newItem: TagSummary): Boolean {
            return oldItem.tagName.equals(newItem.tagName, ignoreCase = true)
        }

        override fun areContentsTheSame(oldItem: TagSummary, newItem: TagSummary): Boolean {
            return oldItem == newItem
        }
    }
}
