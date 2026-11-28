package com.tanklockapp.data.model

import java.util.Date

data class DailyStockSummary(
    val date: Date,
    val formattedDate: String,     // e.g. "01/10/2026"
    val openingStock: Int,
    val receipts: Int,
    val issues: Int,
    val returnsGood: Int,
    val damagedReceive: Int,
    val sentToRepair: Int,
    val lost: Int,
    val overridesNet: Int = 0,
    val closingStock: Int
)
