package com.kbs.applocker.ui

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.kbs.applocker.R
import com.kbs.applocker.data.AppDatabase
import com.kbs.applocker.data.BlockedSite
import com.kbs.applocker.databinding.FragmentSiteListBinding
import com.kbs.applocker.databinding.ItemSiteBinding
import com.kbs.applocker.service.SiteBlockAccessibilityService
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class SiteListFragment : Fragment() {

    private var _binding: FragmentSiteListBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSiteListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onResume() {
        super.onResume()
        binding.switchAccessibility.isChecked = isAccessibilityServiceEnabled()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val db = AppDatabase.getInstance(requireContext())
        val dao = db.blockedSiteDao()

        val adapter = SiteAdapter { site ->
            lifecycleScope.launch { dao.delete(site) }
        }

        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter

        // DB 변경 시 목록 실시간 반영
        lifecycleScope.launch {
            dao.getAll().collectLatest { adapter.updateList(it) }
        }

        binding.switchAccessibility.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked && !isAccessibilityServiceEnabled()) {
                Toast.makeText(requireContext(),
                    getString(R.string.accessibility_permission_needed),
                    Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                binding.switchAccessibility.isChecked = false
            } else if (!isChecked && isAccessibilityServiceEnabled()) {
                // 비활성화는 설정 화면에서 직접 해야 함
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        // 추가 버튼
        binding.btnAdd.setOnClickListener {
            val input = binding.etDomain.text.toString().trim()
            val domain = input
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("www.")
                .trimEnd('/')

            if (domain.isNotEmpty()) {
                lifecycleScope.launch { dao.insert(BlockedSite(domain = domain)) }
                binding.etDomain.text?.clear()
            }
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val am = requireContext().getSystemService(AccessibilityManager::class.java)
            ?: return false
        val enabledServices = am.getEnabledAccessibilityServiceList(
            android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK
        )
        val target = ComponentName(requireContext(), SiteBlockAccessibilityService::class.java)
        return enabledServices.any { info ->
            val si = info.resolveInfo.serviceInfo
            si.packageName == target.packageName && si.name == target.className
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

class SiteAdapter(
    private val onDelete: (BlockedSite) -> Unit
) : RecyclerView.Adapter<SiteAdapter.ViewHolder>() {

    private var sites: List<BlockedSite> = emptyList()

    inner class ViewHolder(val binding: ItemSiteBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemSiteBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val site = sites[position]
        holder.binding.tvDomain.text = site.domain
        holder.binding.btnDelete.setOnClickListener { onDelete(site) }
    }

    override fun getItemCount() = sites.size

    fun updateList(newList: List<BlockedSite>) {
        sites = newList
        notifyDataSetChanged()
    }
}
