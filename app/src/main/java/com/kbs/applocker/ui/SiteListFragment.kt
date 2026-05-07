package com.kbs.applocker.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.kbs.applocker.data.AppDatabase
import com.kbs.applocker.data.BlockedSite
import com.kbs.applocker.databinding.FragmentSiteListBinding
import com.kbs.applocker.databinding.ItemSiteBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class SiteListFragment : Fragment() {

    private var _binding: FragmentSiteListBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSiteListBinding.inflate(inflater, container, false)
        return binding.root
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
