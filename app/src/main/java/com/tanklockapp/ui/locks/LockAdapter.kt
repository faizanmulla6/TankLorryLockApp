package com.tanklockapp.ui.locks

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tanklockapp.R
import com.tanklockapp.data.model.Lock
import com.tanklockapp.data.model.LockStatus
import com.tanklockapp.databinding.ItemLockBinding
import com.tanklockapp.utils.SessionManager

class LockAdapter(
    private val onOverrideClick: (Lock) -> Unit,
    private val onDeleteClick: (Lock) -> Unit,
    private val onLockClick: (Lock) -> Unit = {}
) : ListAdapter<Lock, LockAdapter.ViewHolder>(DiffCallback()) {

    inner class ViewHolder(private val binding: ItemLockBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(lock: Lock) {
            binding.tvLockId.text = lock.lockId
            binding.tvStatus.text = lock.status.displayName

            val updatedBy = lock.lastUpdatedBy?.takeIf { it.isNotBlank() }
            binding.tvLocation.text = if (updatedBy != null) {
                "📍 ${lock.location}  •  By: $updatedBy"
            } else {
                "📍 ${lock.location}"
            }

            val (color, bgColor) = when (lock.status) {
                LockStatus.HEALTHY -> Pair(R.color.status_healthy, R.color.status_healthy_bg)
                LockStatus.ISSUED  -> Pair(R.color.status_issued, R.color.status_issued_bg)
                LockStatus.FAULTY  -> Pair(R.color.status_faulty, R.color.status_faulty_bg)
                LockStatus.REPAIR  -> Pair(R.color.status_repair, R.color.status_repair_bg)
                LockStatus.LOST    -> Pair(R.color.status_lost, R.color.status_lost_bg)
            }

            binding.tvStatus.setTextColor(ContextCompat.getColor(binding.root.context, color))
            binding.statusIndicator.setBackgroundColor(ContextCompat.getColor(binding.root.context, color))
            binding.cardView.setCardBackgroundColor(ContextCompat.getColor(binding.root.context, bgColor))

            binding.btnOverride.visibility = if (SessionManager.canWrite) View.VISIBLE else View.GONE
            binding.btnDelete.visibility = if (SessionManager.isAdmin) View.VISIBLE else View.GONE

            binding.btnOverride.setOnClickListener { onOverrideClick(lock) }
            binding.btnDelete.setOnClickListener { onDeleteClick(lock) }
            binding.cardView.setOnClickListener { onLockClick(lock) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemLockBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(getItem(position))

    class DiffCallback : DiffUtil.ItemCallback<Lock>() {
        override fun areItemsTheSame(oldItem: Lock, newItem: Lock) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Lock, newItem: Lock) = oldItem == newItem
    }
}
