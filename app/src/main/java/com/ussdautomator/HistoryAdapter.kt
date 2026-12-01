package com.ussdautomator

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.ussdautomator.data.RunHistory
import com.ussdautomator.databinding.ItemHistoryBinding
import com.ussdautomator.run.RunRequest

class HistoryAdapter : RecyclerView.Adapter<HistoryAdapter.Holder>() {

    private val items = mutableListOf<RunHistory>()

    fun submit(list: List<RunHistory>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemHistoryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Holder(binding)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(items[position])

    class Holder(private val binding: ItemHistoryBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(row: RunHistory) {
            val ctx = binding.root.context
            binding.txtWhen.text = Formatters.dateTime(ctx, row.startedAt)
            val source = when (row.source) {
                RunRequest.SOURCE_SCHEDULED -> ctx.getString(R.string.source_scheduled)
                RunRequest.SOURCE_MANUAL_TASK -> ctx.getString(R.string.source_manual)
                else -> ctx.getString(R.string.source_adhoc)
            }
            val outcome = if (row.success) {
                ctx.getString(R.string.history_ok)
            } else {
                ctx.getString(R.string.history_fail)
            }
            binding.txtOutcome.text = "$outcome  ·  $source"
            binding.txtOutcome.setTextColor(
                ContextCompat.getColor(ctx, if (row.success) R.color.status_ok else R.color.status_bad),
            )
            val body = buildString {
                if (row.responseText.isNotBlank()) append(row.responseText)
                if (!row.failureReason.isNullOrBlank()) {
                    if (isNotEmpty()) append("\n")
                    append(row.failureReason)
                }
            }
            binding.txtBody.text = body
        }
    }
}
