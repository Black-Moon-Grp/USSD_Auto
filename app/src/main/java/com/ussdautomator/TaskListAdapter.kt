package com.ussdautomator

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.ussdautomator.data.ScheduledTask
import com.ussdautomator.databinding.ItemTaskBinding

class TaskListAdapter(
    private val onToggle: (ScheduledTask, Boolean) -> Unit,
    private val onRun: (ScheduledTask) -> Unit,
    private val onEdit: (ScheduledTask) -> Unit,
    private val onDelete: (ScheduledTask) -> Unit,
    private val onHistory: (ScheduledTask) -> Unit,
) : RecyclerView.Adapter<TaskListAdapter.Holder>() {

    private val items = mutableListOf<ScheduledTask>()

    fun submit(list: List<ScheduledTask>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemTaskBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Holder(binding)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position])
    }

    inner class Holder(private val binding: ItemTaskBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(task: ScheduledTask) {
            val ctx = binding.root.context
            binding.txtName.text = task.name
            val sim = task.simLabel?.takeIf { it.isNotBlank() } ?: ctx.getString(R.string.sim_default)
            binding.txtCode.text = "${task.ussdCode}  ·  $sim"
            binding.txtSchedule.text = Formatters.repeatSummary(ctx, task) +
                "  ·  " + Formatters.time(ctx, task.hour, task.minute)
            binding.txtNext.text = if (task.enabled && task.nextRunAt != null) {
                ctx.getString(R.string.next_run, Formatters.dateTime(ctx, task.nextRunAt))
            } else {
                ctx.getString(R.string.next_run_none)
            }
            binding.swEnabled.setOnCheckedChangeListener(null)
            binding.swEnabled.isChecked = task.enabled
            binding.swEnabled.setOnCheckedChangeListener { _, checked -> onToggle(task, checked) }
            binding.btnRun.setOnClickListener { onRun(task) }
            binding.btnEdit.setOnClickListener { onEdit(task) }
            binding.btnDelete.setOnClickListener { onDelete(task) }
            binding.btnHistory.setOnClickListener { onHistory(task) }
        }
    }
}
