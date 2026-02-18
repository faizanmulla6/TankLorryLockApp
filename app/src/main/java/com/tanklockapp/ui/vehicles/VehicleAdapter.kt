package com.tanklockapp.ui.vehicles

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tanklockapp.R
import com.tanklockapp.data.model.Vehicle
import com.tanklockapp.databinding.ItemVehicleBinding

class VehicleAdapter(
    private val onDeleteClick: (Vehicle) -> Unit
) : ListAdapter<Vehicle, VehicleAdapter.ViewHolder>(DiffCallback()) {

    inner class ViewHolder(private val binding: ItemVehicleBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(vehicle: Vehicle) {
            binding.tvVehicleNumber.text = vehicle.vehicleNumber
            binding.tvLockCount.text = "${vehicle.lockCount}/2 Locks"

            val color = when (vehicle.lockCount) {
                0 -> R.color.status_healthy
                1 -> R.color.status_issued
                2 -> R.color.status_faulty
                else -> R.color.status_faulty
            }
            binding.tvLockCount.setTextColor(ContextCompat.getColor(binding.root.context, color))

            binding.lockProgress.progress = vehicle.lockCount
            binding.lockProgress.max = 2

            binding.btnDelete.setOnClickListener { onDeleteClick(vehicle) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemVehicleBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(getItem(position))

    class DiffCallback : DiffUtil.ItemCallback<Vehicle>() {
        override fun areItemsTheSame(oldItem: Vehicle, newItem: Vehicle) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Vehicle, newItem: Vehicle) = oldItem == newItem
    }
}
