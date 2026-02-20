package com.tanklockapp.ui.reports

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tanklockapp.R
import com.tanklockapp.data.model.AuditLog
import com.tanklockapp.data.model.TransactionType
import com.tanklockapp.databinding.ItemAuditLogBinding
import java.text.SimpleDateFormat
import java.util.Locale

class AuditLogAdapter : ListAdapter<AuditLog, AuditLogAdapter.ViewHolder>(DiffCallback()) {

    private val timeFormat = SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault())

    inner class ViewHolder(private val binding: ItemAuditLogBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(log: AuditLog) {
            binding.tvTimestamp.text  = timeFormat.format(log.timestamp.toDate())
            binding.tvLockId.text     = "🔒 ${log.lockId}"
            binding.tvTransaction.text = log.transactionType.displayName
            binding.tvStatusChange.text = "${log.previousStatus} → ${log.newStatus}"
            binding.tvVehicle.text    = log.vehicleNumber ?: log.newLocation

            val color = when (log.transactionType) {
                TransactionType.NEW_RECEIPT      -> R.color.status_healthy
                TransactionType.ISSUE_TO_VEHICLE -> R.color.status_issued
                TransactionType.DAMAGE_RECEIVE   -> R.color.status_faulty
                TransactionType.SEND_TO_REPAIR   -> R.color.status_repair
                TransactionType.RETURN_GOOD      -> R.color.status_healthy
                TransactionType.STATUS_OVERRIDE  -> R.color.colorPrimary
            }
            binding.tvTransaction.setTextColor(
                ContextCompat.getColor(binding.root.context, color)
            )
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemAuditLogBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) =
        holder.bind(getItem(position))

    class DiffCallback : DiffUtil.ItemCallback<AuditLog>() {
        override fun areItemsTheSame(oldItem: AuditLog, newItem: AuditLog) =
            oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: AuditLog, newItem: AuditLog) =
            oldItem == newItem
    }
}
