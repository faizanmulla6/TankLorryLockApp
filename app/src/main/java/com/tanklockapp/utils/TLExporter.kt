package com.tanklockapp.utils

import android.content.Context
import com.tanklockapp.data.model.Vehicle
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

object TLExporter {

    private val fileFmt  = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.getDefault())
    private val stampFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())

    fun exportVehiclesWithLocks(context: Context, vehicles: List<Vehicle>): File {
        val dir  = File(context.getExternalFilesDir(null), "reports").also { it.mkdirs() }
        val file = File(dir, "TankLorry_LockAssignment_${fileFmt.format(Date())}.csv")

        file.bufferedWriter().use { w ->
            w.write("\uFEFF") // BOM for Excel
            w.write("Vehicle Number,Lock 1,Lock 2,Total Locks,Exported At\r\n")

            vehicles.forEach { vehicle ->
                val lock1 = vehicle.assignedLocks.getOrNull(0) ?: ""
                val lock2 = vehicle.assignedLocks.getOrNull(1) ?: ""
                w.write(
                    listOf(
                        vehicle.vehicleNumber,
                        lock1,
                        lock2,
                        vehicle.lockCount.toString(),
                        stampFmt.format(Date())
                    ).joinToString(",") + "\r\n"
                )
            }
        }
        return file
    }
}
