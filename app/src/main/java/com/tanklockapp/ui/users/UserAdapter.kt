package com.tanklockapp.ui.users

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tanklockapp.data.model.User
import com.tanklockapp.data.model.UserRole
import com.tanklockapp.databinding.ItemUserBinding

class UserAdapter(
    private val onRoleClick:   (User) -> Unit,
    private val onDeleteClick: (User) -> Unit
) : ListAdapter<User, UserAdapter.ViewHolder>(DiffCallback()) {

    inner class ViewHolder(private val binding: ItemUserBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(user: User) {
            binding.tvUserName.text  = user.name.ifEmpty { user.email }
            binding.tvUserEmail.text = user.email
            binding.tvUserRole.text  = user.role.displayName

            val roleColor = when (user.role) {
                UserRole.ADMIN    -> "#1A73E8"
                UserRole.OPERATOR -> "#F57C00"
                UserRole.VIEWER   -> "#2E7D32"
            }
            binding.tvUserRole.setTextColor(
                android.graphics.Color.parseColor(roleColor)
            )

            binding.btnChangeRole.setOnClickListener { onRoleClick(user) }
            binding.btnDelete.setOnClickListener { onDeleteClick(user) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemUserBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) =
        holder.bind(getItem(position))

    class DiffCallback : DiffUtil.ItemCallback<User>() {
        override fun areItemsTheSame(old: User, new: User) = old.id == new.id
        override fun areContentsTheSame(old: User, new: User) = old == new
    }
}
