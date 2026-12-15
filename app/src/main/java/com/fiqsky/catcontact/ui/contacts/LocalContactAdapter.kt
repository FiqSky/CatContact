package com.fiqsky.catcontact.ui.contacts

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.fiqsky.catcontact.data.model.LocalContact
import com.fiqsky.catcontact.databinding.ItemLocalContactBinding
import com.fiqsky.catcontact.util.PhoneNumberNormalizer

class LocalContactAdapter(
    private val onContactClick: (LocalContact) -> Unit
) : ListAdapter<LocalContact, LocalContactAdapter.ContactViewHolder>(DiffCallback) {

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

        fun bind(contact: LocalContact) {
            binding.tvContactName.text = contact.name
            binding.tvContactPhone.text =
                PhoneNumberNormalizer.formatForDisplay(contact.normalizedNumber)
            binding.tvContactInitial.text =
                contact.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?"

            binding.root.setOnClickListener { onContactClick(contact) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<LocalContact>() {
        override fun areItemsTheSame(oldItem: LocalContact, newItem: LocalContact): Boolean {
            return oldItem.normalizedNumber == newItem.normalizedNumber
        }

        override fun areContentsTheSame(oldItem: LocalContact, newItem: LocalContact): Boolean {
            return oldItem == newItem
        }
    }
}
