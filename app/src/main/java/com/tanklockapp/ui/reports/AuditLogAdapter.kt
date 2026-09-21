package com.tanklockapp.ui.reports

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tanklockapp.R
import com.tanklockapp.data.model.AuditLog
import com.tanklockapp.data.model.LockCondition
import com.tanklockapp.data.model.TransactionType
import com.tanklockapp.databinding.ItemAuditLogBinding
import java.text.SimpleDateFormat
import java.util.Locale

class AuditLogAdapter : ListAdapter<AuditLog, AuditLogAdapter.ViewHolder>(DiffCallback()) {

    private val timeFormat = SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault())

    inner class ViewHolder(private val binding: ItemAuditLogBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(log: AuditLog) {
            binding.tvTimestamp.text   = timeFormat.format(log.timestamp.toDate())
            binding.tvLockId.text      = log.lockId
            binding.tvTransaction.text = log.transactionType.displayName

            // Status change line
            binding.tvStatusChange.text = "${log.previousStatus} → ${log.newStatus}"

            // Bottom-right: show condition+remark for returns, vehicle otherwise
            val isReturn = log.transactionType == TransactionType.RETURN_GOOD ||
                           log.transactionType == TransactionType.DAMAGE_RECEIVE ||
                           log.transactionType == TransactionType.LOCK_LOST

            binding.tvVehicle.text = when {
                isReturn && log.returnCondition.isNotEmpty() -> {
                    val label = when (log.returnCondition) {
                        LockCondition.GOOD.name         -> "Good"
                        LockCondition.FAULTY.name       -> "Faulty"
                        LockCondition.TERMINAL_CUT.name -> "Terminal Cut"
                        LockCondition.RO_CUT.name       -> "RO Cut"
                        LockCondition.LOST.name         -> "Lost/Missing"
                        else -> log.returnCondition
                    }
                    if (log.remark.isNotEmpty()) "$label  •  ${log.remark}" else label
                }
                else -> log.vehicleNumber ?: log.newLocation
            }

            binding.tvRecordedBy.text = "By: ${log.userName}"

            // Colour badge
            val color = when (log.transactionType) {
                TransactionType.NEW_RECEIPT      -> R.color.status_healthy
                TransactionType.ISSUE_TO_VEHICLE -> R.color.status_issued
                TransactionType.RETURN_GOOD      -> R.color.status_healthy
                TransactionType.DAMAGE_RECEIVE   -> R.color.status_faulty
                TransactionType.LOCK_LOST        -> R.color.status_repair   // orange
                TransactionType.SEND_TO_REPAIR   -> R.color.status_repair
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
        override fun areItemsTheSame(old: AuditLog, new: AuditLog) = old.id == new.id
        override fun areContentsTheSame(old: AuditLog, new: AuditLog) = old == new
    }
}
