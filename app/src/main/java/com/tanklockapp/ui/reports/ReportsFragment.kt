package com.tanklockapp.ui.reports

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.tanklockapp.databinding.FragmentReportsBinding
import com.tanklockapp.utils.toast

class ReportsFragment : Fragment() {

    private var _binding: FragmentReportsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: ReportsViewModel by viewModels()
    private lateinit var adapter: AuditLogAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentReportsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = AuditLogAdapter()
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter

        binding.btnGeneratePdf.setOnClickListener { viewModel.generatePdf(requireContext()) }

        binding.rgFilter.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                binding.rbToday.id -> viewModel.loadTodayLogs()
                binding.rbAll.id -> viewModel.loadAllLogs()
            }
        }

        viewModel.logs.observe(viewLifecycleOwner) { logs ->
            adapter.submitList(logs)
            binding.tvEmpty.visibility = if (logs.isEmpty()) View.VISIBLE else View.GONE
        }
        viewModel.isLoading.observe(viewLifecycleOwner) {
            binding.progressBar.visibility = if (it) View.VISIBLE else View.GONE
        }
        viewModel.pdfFile.observe(viewLifecycleOwner) { file ->
            file?.let {
                val uri = FileProvider.getUriForFile(requireContext(), "${requireContext().packageName}.provider", it)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/pdf")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(intent, "Open PDF"))
                viewModel.clearPdf()
            }
        }
        viewModel.message.observe(viewLifecycleOwner) { msg ->
            msg?.let { requireContext().toast(it); viewModel.clearMessage() }
        }

        viewModel.loadTodayLogs()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
