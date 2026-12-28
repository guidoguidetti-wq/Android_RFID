package com.rfid.reader.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.rfid.reader.databinding.ItemDashboardFunctionBinding
import com.rfid.reader.model.DashboardFunction

class DashboardAdapter(
    private val functions: List<DashboardFunction>,
    private val onClick: (DashboardFunction) -> Unit
) : RecyclerView.Adapter<DashboardAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemDashboardFunctionBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemDashboardFunctionBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount() = functions.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val function = functions[position]
        holder.binding.tvIcon.text = function.icon
        holder.binding.tvLabel.text = function.label
        holder.binding.root.setOnClickListener { onClick(function) }
    }
}
