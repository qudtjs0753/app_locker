package com.kbs.applocker.ui

import android.content.pm.ApplicationInfo
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.kbs.applocker.data.AppDatabase
import com.kbs.applocker.data.BlockedApp
import com.kbs.applocker.databinding.FragmentAppListBinding
import com.kbs.applocker.databinding.ItemAppBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// 앱 이름·아이콘을 미리 캐싱해두는 데이터 클래스
// Java의 DTO와 동일한 역할 — PackageManager를 반복 호출하지 않기 위해 사용
data class AppInfo(
    val packageName: String,
    val label: String,
    val icon: Drawable,
    val info: ApplicationInfo
)

@OptIn(FlowPreview::class)
class AppListFragment : Fragment() {

    private var _binding: FragmentAppListBinding? = null
    private val binding get() = _binding!!

    // 검색어를 담는 Flow — 값이 바뀔 때마다 아래 debounce 구독자에게 전달됨
    private val searchQuery = MutableStateFlow("")

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAppListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val db = AppDatabase.getInstance(requireContext())
        val dao = db.blockedAppDao()
        val pm = requireContext().packageManager

        val adapter = AppAdapter(emptyList(), emptySet()) { app, isChecked ->
            lifecycleScope.launch {
                if (isChecked) {
                    dao.insert(BlockedApp(app.packageName, app.label))
                } else {
                    dao.delete(BlockedApp(app.packageName, app.label))
                }
            }
        }

        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter

        // IO 스레드에서 앱 목록 로딩 — getInstalledApplications, getApplicationIcon 등이
        // 디스크/바인더 I/O를 수행하므로 메인 스레드에서 실행하면 UI가 멈춤
        lifecycleScope.launch {
            val apps = withContext(Dispatchers.IO) {
                pm.getInstalledApplications(0)
                    .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
                    .filter { it.packageName != requireContext().packageName }
                    .map { info ->
                        AppInfo(
                            packageName = info.packageName,
                            label = pm.getApplicationLabel(info).toString(),
                            icon = pm.getApplicationIcon(info),
                            info = info
                        )
                    }
                    .sortedBy { it.label }
            }
            adapter.submitApps(apps)
        }

        // 키 입력마다 Flow에 값을 넣고, debounce로 300ms 안에 추가 입력이 없을 때만 필터링
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                searchQuery.value = s?.toString() ?: ""
            }
        })

        lifecycleScope.launch {
            searchQuery
                .debounce(50)  // 마지막 입력 후 50ms 동안 추가 입력 없으면 실행
                .collectLatest { query ->
                    adapter.filter(query)
                }
        }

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
    private var allApps: List<AppInfo>,
    private var blockedSet: Set<String>,
    private val onToggle: (AppInfo, Boolean) -> Unit
) : ListAdapter<AppInfo, AppAdapter.ViewHolder>(DIFF_CALLBACK) {

    companion object {
        // DiffUtil이 두 리스트를 비교할 때 사용하는 기준
        // areItemsTheSame: "같은 앱인가" (ID 비교 — DB의 PK 비교와 동일한 개념)
        // areContentsTheSame: "표시 내용이 바뀌었는가" (equals 비교)
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<AppInfo>() {
            override fun areItemsTheSame(oldItem: AppInfo, newItem: AppInfo) =
                oldItem.packageName == newItem.packageName

            override fun areContentsTheSame(oldItem: AppInfo, newItem: AppInfo) =
                oldItem == newItem
        }
    }

    inner class ViewHolder(val binding: ItemAppBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemAppBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val app = getItem(position)

        holder.binding.ivAppIcon.setImageDrawable(app.icon)
        holder.binding.tvAppName.text = app.label

        holder.binding.switchBlock.setOnCheckedChangeListener(null)
        holder.binding.switchBlock.isChecked = blockedSet.contains(app.packageName)
        holder.binding.switchBlock.setOnCheckedChangeListener { _, isChecked ->
            onToggle(app, isChecked)
        }
    }

    fun submitApps(newApps: List<AppInfo>) {
        allApps = newApps
        submitList(newApps)  // ListAdapter 내장 메서드 — DiffUtil로 변경분만 업데이트
    }

    fun filter(query: String) {
        val filtered = if (query.isBlank()) {
            allApps
        } else {
            val lower = query.lowercase()
            allApps.filter { it.label.lowercase().contains(lower) }
        }
        submitList(filtered)
    }

    fun updateBlockedSet(newSet: Set<String>) {
        blockedSet = newSet
        // 현재 표시 중인 목록을 그대로 다시 제출해 각 아이템의 차단 상태를 갱신
        submitList(currentList.toList())
    }
}
