package com.kbs.applocker.ui

import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.kbs.applocker.data.AppDatabase
import com.kbs.applocker.data.BlockedApp
import com.kbs.applocker.databinding.FragmentAppListBinding
import com.kbs.applocker.databinding.ItemAppBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class AppListFragment : Fragment() {

    private var _binding: FragmentAppListBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAppListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val db = AppDatabase.getInstance(requireContext())
        val dao = db.blockedAppDao()

        // 설치된 앱 목록 가져오기 (런처에서 실행 가능한 앱만)
        val pm = requireContext().packageManager
        val installedApps = pm.getInstalledApplications(0)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
            .filter { it.packageName != requireContext().packageName }
            .sortedBy { pm.getApplicationLabel(it).toString() }

        val adapter = AppAdapter(installedApps, emptySet()) { app, isChecked ->
            lifecycleScope.launch {
                if (isChecked) {
                    dao.insert(BlockedApp(app.packageName, pm.getApplicationLabel(app).toString()))
                } else {
                    dao.delete(BlockedApp(app.packageName, pm.getApplicationLabel(app).toString()))
                }
            }
        }

        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter

        // 검색어 입력 시 목록 필터링
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                adapter.filter(s?.toString() ?: "", pm)
            }
        })

        // DB 변경 시 차단 상태 실시간 반영
        lifecycleScope.launch {
            dao.getAll().collectLatest { blockedList ->
                adapter.updateBlockedSet(blockedList.map { it.packageName }.toSet())
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

class AppAdapter(
    private val apps: List<ApplicationInfo>,
    private var blockedSet: Set<String>,
    private val onToggle: (ApplicationInfo, Boolean) -> Unit
) : RecyclerView.Adapter<AppAdapter.ViewHolder>() {

    private var filteredApps: List<ApplicationInfo> = apps

    inner class ViewHolder(val binding: ItemAppBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemAppBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val app = filteredApps[position]
        val pm = holder.itemView.context.packageManager

        holder.binding.ivAppIcon.setImageDrawable(pm.getApplicationIcon(app))
        holder.binding.tvAppName.text = pm.getApplicationLabel(app)

        // 리스너 제거 후 상태 설정 (무한 호출 방지)
        holder.binding.switchBlock.setOnCheckedChangeListener(null)
        holder.binding.switchBlock.isChecked = blockedSet.contains(app.packageName)
        holder.binding.switchBlock.setOnCheckedChangeListener { _, isChecked ->
            onToggle(app, isChecked)
        }
    }

    override fun getItemCount() = filteredApps.size

    fun filter(query: String, pm: android.content.pm.PackageManager) {
        filteredApps = if (query.isBlank()) {
            apps
        } else {
            val lower = query.lowercase()
            apps.filter { app ->
                pm.getApplicationLabel(app).toString().lowercase().contains(lower)
            }
        }
        notifyDataSetChanged()
    }

    fun updateBlockedSet(newSet: Set<String>) {
        blockedSet = newSet
        notifyDataSetChanged()
    }
}
