package com.tanklockapp.ui.vehicles
import android.text.Editable
import android.text.TextWatcher
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.tanklockapp.R
import com.tanklockapp.databinding.FragmentVehiclesBinding
import com.tanklockapp.utils.toast

class VehiclesFragment : Fragment() {

    private var _binding: FragmentVehiclesBinding? = null
    private val binding get() = _binding!!
    private val viewModel: VehiclesViewModel by viewModels()
    private lateinit var adapter: VehicleAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentVehiclesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = VehicleAdapter { vehicle ->
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete Vehicle")
                .setMessage("Delete ${vehicle.vehicleNumber}? Active lock assignments will be unaffected.")
                .setPositiveButton("Delete") { _, _ -> viewModel.deleteVehicle(vehicle.id) }
                .setNegativeButton("Cancel", null)
                .show()
        }
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter

        binding.fabAdd.setOnClickListener { showAddDialog() }

        binding.swipeRefresh.setOnRefreshListener {
            viewModel.loadVehicles()
            binding.swipeRefresh.isRefreshing = false
        }
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                viewModel.search(s.toString())
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        viewModel.vehicles.observe(viewLifecycleOwner) { vehicles ->
            adapter.submitList(vehicles)
            binding.tvEmpty.visibility = if (vehicles.isEmpty()) View.VISIBLE else View.GONE
        }
        viewModel.isLoading.observe(viewLifecycleOwner) {
            binding.progressBar.visibility = if (it) View.VISIBLE else View.GONE
        }
        viewModel.message.observe(viewLifecycleOwner) { msg ->
            msg?.let { requireContext().toast(it); viewModel.clearMessage() }
        }

//        viewModel.loadVehicles()
    }


    private fun showAddDialog() {
        val inputView = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_add_vehicle, null)
        val etVehicle = inputView.findViewById<TextInputEditText>(R.id.etVehicleNumber)

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Add Tank Lorry")
            .setView(inputView)
            .setPositiveButton("Add") { _, _ ->
                val number = etVehicle.text.toString().trim()
                if (number.isNotEmpty()) viewModel.addVehicle(number)
                else requireContext().toast("Enter vehicle number")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
