package com.tanklockapp.utils

import android.util.Log
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.WriteBatch
import com.tanklockapp.data.model.LockStatus
import kotlinx.coroutines.tasks.await

object DatabaseSeeder {

    private const val TAG = "DatabaseSeeder"
    private const val PREF_SEEDED = "db_seeded_v1"

    /**
     * Call once on app start. Checks if seeding has been done via Firestore flag.
     * Uses batched writes (max 500 per batch) to insert all vehicles and locks.
     */
    suspend fun seedIfNeeded(onProgress: (String) -> Unit = {}) {
        val db = FirebaseFirestore.getInstance()

        // Check if already seeded
        val flagDoc = db.collection("_meta").document("seed_flag").get().await()
        if (flagDoc.exists() && flagDoc.getBoolean("seeded") == true) {
            Log.d(TAG, "Database already seeded, skipping.")
            return
        }

        onProgress("Seeding database with initial data...")
        Log.d(TAG, "Starting database seed: ${SeedData.vehicles.size} vehicles")

        try {
            // Seed vehicles in batches of 400
            val vehicleBatches = SeedData.vehicles.chunked(400)
            vehicleBatches.forEachIndexed { batchIdx, chunk ->
                val batch: WriteBatch = db.batch()
                chunk.forEach { v ->
                    val docRef = db.collection("vehicles").document()
                    batch.set(docRef, mapOf(
                        "vehicleNumber" to v.vehicleNumber,
                        "assignedLocks" to v.assignedLocks,
                        "createdAt" to Timestamp.now()
                    ))
                }
                batch.commit().await()
                onProgress("Vehicles batch ${batchIdx + 1}/${vehicleBatches.size} done")
            }

            // Build all lock seeds from vehicle data
            val lockSeeds = mutableListOf<Pair<String, String>>() // lockId to vehicleNumber
            SeedData.vehicles.forEach { v ->
                v.assignedLocks.forEach { lockId ->
                    lockSeeds.add(Pair(lockId, v.vehicleNumber))
                }
            }

            // Seed locks in batches of 400
            val lockBatches = lockSeeds.chunked(400)
            lockBatches.forEachIndexed { batchIdx, chunk ->
                val batch: WriteBatch = db.batch()
                chunk.forEach { (lockId, vehicleNumber) ->
                    val docRef = db.collection("locks").document()
                    batch.set(docRef, mapOf(
                        "lockId" to lockId,
                        "status" to LockStatus.ISSUED.name,
                        "location" to vehicleNumber,
                        "assignedVehicle" to vehicleNumber,
                        "createdAt" to Timestamp.now(),
                        "updatedAt" to Timestamp.now()
                    ))
                }
                batch.commit().await()
                onProgress("Locks batch ${batchIdx + 1}/${lockBatches.size} done")
            }

            // Mark as seeded
            db.collection("_meta").document("seed_flag").set(mapOf(
                "seeded" to true,
                "seededAt" to Timestamp.now(),
                "vehicleCount" to SeedData.vehicles.size,
                "lockCount" to lockSeeds.size
            )).await()

            onProgress("✅ Database seeded: ${SeedData.vehicles.size} vehicles, ${lockSeeds.size} locks")
            Log.d(TAG, "Seeding complete!")

        } catch (e: Exception) {
            Log.e(TAG, "Seeding failed: ${e.message}", e)
            onProgress("❌ Seed error: ${e.message}")
        }
    }
}
