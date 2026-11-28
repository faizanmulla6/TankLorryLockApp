package com.tanklockapp.ui.dashboard

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import com.tanklockapp.R
import com.tanklockapp.databinding.ActivityMainBinding
import com.tanklockapp.utils.SessionManager

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    // Runtime notification permission launcher (Android 13+)
    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* granted or denied — notification scheduling already done in Application */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navHostFragment =
            supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController

        // Role-based visibility for Bulk Upload tab
        binding.bottomNav.menu.findItem(R.id.bulkUploadFragment)?.isVisible = SessionManager.isAdmin

        // Keep bottom nav selection synced with current destination
        navController.addOnDestinationChangedListener { _, destination, _ ->
            val menuItemId = when (destination.id) {
                R.id.dashboardFragment,
                R.id.transactionFragment,
                R.id.manageUsersFragment -> R.id.dashboardFragment
                else -> destination.id
            }
            binding.bottomNav.menu.findItem(menuItemId)?.isChecked = true
        }

        // Handle bottom nav taps cleanly — tapping Dashboard always returns to main home Dashboard
        binding.bottomNav.setOnItemSelectedListener { item ->
            if (item.itemId == R.id.dashboardFragment) {
                navController.popBackStack(R.id.dashboardFragment, false)
                true
            } else {
                val options = NavOptions.Builder()
                    .setLaunchSingleTop(true)
                    .setPopUpTo(R.id.dashboardFragment, inclusive = false, saveState = false)
                    .build()
                try {
                    navController.navigate(item.itemId, null, options)
                    true
                } catch (_: Exception) {
                    false
                }
            }
        }

        // Reselecting Dashboard while inside Transaction or Manage Users pops back to Dashboard home
        binding.bottomNav.setOnItemReselectedListener { item ->
            navController.popBackStack(item.itemId, false)
        }

        // Request POST_NOTIFICATIONS on Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
