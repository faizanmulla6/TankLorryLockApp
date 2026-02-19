package com.tanklockapp.utils

import android.util.Log
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.tanklockapp.data.model.LockStatus
import kotlinx.coroutines.tasks.await

object DatabaseSeeder {

    private const val TAG = "DatabaseSeeder"

    suspend fun seedIfNeeded(onProgress: (String) -> Unit = {}) {
        val db = FirebaseFirestore.getInstance()

        onProgress("Checking database...")
        Log.d(TAG, "=== SEED CHECK STARTED ===")

        // Step 1: Check seed flag
        try {
            val flagDoc = db.collection("_meta")
                .document("seed_flag")
                .get()
                .await()

            Log.d(TAG, "Flag doc exists: ${flagDoc.exists()}")
            Log.d(TAG, "Flag doc data: ${flagDoc.data}")

            if (flagDoc.exists() && flagDoc.getBoolean("seeded") == true) {
                Log.d(TAG, "Already seeded. Skipping.")
                onProgress("Data already loaded.")
                return
            }
        } catch (e: Exception) {
            Log.e(TAG, "Could not read seed flag: ${e.message}")
            onProgress("⚠️ Firebase connection error: ${e.message}")
            // Don't return — try seeding anyway
        }

        Log.d(TAG, "Starting seed process...")
        onProgress("Loading initial data to Firebase...")

        // Step 2: Write vehicles ONE BY ONE (no batching) to isolate failures
        var vehicleSuccess = 0
        var vehicleFail = 0

        SeedData.vehicles.forEach { v ->
            try {
                db.collection("vehicles")
                    .add(mapOf(
                        "vehicleNumber" to v.vehicleNumber,
                        "assignedLocks" to v.assignedLocks,
                        "createdAt"     to Timestamp.now()
                    ))
                    .await()
                vehicleSuccess++
                if (vehicleSuccess % 20 == 0) {
                    onProgress("Vehicles: $vehicleSuccess/${SeedData.vehicles.size} saved...")
                    Log.d(TAG, "Vehicles saved: $vehicleSuccess")
                }
            } catch (e: Exception) {
                vehicleFail++
                Log.e(TAG, "Failed to save vehicle ${v.vehicleNumber}: ${e.message}")
            }
        }

        Log.d(TAG, "Vehicles done — success: $vehicleSuccess, failed: $vehicleFail")
        onProgress("✅ $vehicleSuccess vehicles saved. Now loading locks...")

        // Step 3: Write locks ONE BY ONE
        var lockSuccess = 0
        var lockFail = 0

        SeedData.vehicles.forEach { v ->
            v.assignedLocks.forEach { lockId ->
                try {
                    db.collection("locks")
                        .add(mapOf(
                            "lockId"          to lockId,
                            "status"          to LockStatus.ISSUED.name,
                            "location"        to v.vehicleNumber,
                            "assignedVehicle" to v.vehicleNumber,
                            "createdAt"       to Timestamp.now(),
                            "updatedAt"       to Timestamp.now()
                        ))
                        .await()
                    lockSuccess++
                    if (lockSuccess % 40 == 0) {
                        onProgress("Locks: $lockSuccess/382 saved...")
                        Log.d(TAG, "Locks saved: $lockSuccess")
                    }
                } catch (e: Exception) {
                    lockFail++
                    Log.e(TAG, "Failed to save lock $lockId: ${e.message}")
                }
            }
        }

        Log.d(TAG, "Locks done — success: $lockSuccess, failed: $lockFail")

        // Step 4: Mark as seeded
        try {
            db.collection("_meta").document("seed_flag").set(mapOf(
                "seeded"       to true,
                "seededAt"     to Timestamp.now(),
                "vehicleCount" to vehicleSuccess,
                "lockCount"    to lockSuccess
            )).await()
            Log.d(TAG, "Seed flag set successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Could not set seed flag: ${e.message}")
        }

        onProgress("✅ Done! $vehicleSuccess vehicles, $lockSuccess locks synced to Firebase.")
        Log.d(TAG, "=== SEED COMPLETE ===")
    }
}