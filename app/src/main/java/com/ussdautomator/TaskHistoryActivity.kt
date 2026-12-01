package com.ussdautomator

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.ussdautomator.data.AppDatabase
import com.ussdautomator.databinding.ActivityTaskHistoryBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class TaskHistoryActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_TASK_ID = "task_id"
    }

    private lateinit var binding: ActivityTaskHistoryBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTaskHistoryBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
        binding.toolbar.setNavigationOnClickListener { finish() }

        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) {
            finish()
            return
        }

        val adapter = HistoryAdapter()
        binding.recyclerHistory.layoutManager = LinearLayoutManager(this)
        binding.recyclerHistory.adapter = adapter

        AppExecutors.io.execute {
            val task = AppDatabase.get(this).taskDao().getById(taskId)
            AppExecutors.main {
                binding.toolbar.title = task?.name ?: getString(R.string.history)
            }
        }

        lifecycleScope.launch {
            AppDatabase.get(this@TaskHistoryActivity).historyDao()
                .observeForTask(taskId, 50)
                .collectLatest { list ->
                    adapter.submit(list)
                    binding.txtEmpty.isVisible = list.isEmpty()
                    binding.recyclerHistory.isVisible = list.isNotEmpty()
                }
        }
    }
}
