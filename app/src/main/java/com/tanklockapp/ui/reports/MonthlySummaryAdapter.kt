package com.tanklockapp.ui.reports

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tanklockapp.data.model.DailyStockSummary
import com.tanklockapp.databinding.ItemMonthlySummaryBinding

class MonthlySummaryAdapter : ListAdapter<DailyStockSummary, MonthlySummaryAdapter.ViewHolder>(DiffCallback()) {

    class ViewHolder(val binding: ItemMonthlySummaryBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemMonthlySummaryBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        holder.binding.tvDate.text = "📅 ${item.formattedDate}"
        holder.binding.tvStocks.text = "Open: ${item.openingStock} → Close: ${item.closingStock}"
        val overrideSuffix = if (item.overridesNet != 0) {
            val sign = if (item.overridesNet > 0) "+" else ""
            "  |  ⚙️ $sign${item.overridesNet}"
        } else ""
        holder.binding.tvBreakdown.text =
            "📥 +${item.receipts}  |  🚛 -${item.issues}  |  ↩️ +${item.returnsGood}  |  ❌ -${item.damagedReceive}  |  🔧 -${item.sentToRepair}$overrideSuffix"
    }

    class DiffCallback : DiffUtil.ItemCallback<DailyStockSummary>() {
        override fun areItemsTheSame(oldItem: DailyStockSummary, newItem: DailyStockSummary): Boolean =
            oldItem.formattedDate == newItem.formattedDate

        override fun areContentsTheSame(oldItem: DailyStockSummary, newItem: DailyStockSummary): Boolean =
            oldItem == newItem
    }
}
