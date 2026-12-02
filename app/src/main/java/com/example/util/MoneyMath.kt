package com.example.util

import java.math.BigDecimal
import java.math.RoundingMode

object MoneyMath {
    fun round2(value: Double): Double {
        if (value.isNaN() || value.isInfinite()) return 0.0
        return BigDecimal.valueOf(value)
            .setScale(2, RoundingMode.HALF_UP)
            .toDouble()
    }

    fun toPaisas(amount: Double): Long {
        if (amount.isNaN() || amount.isInfinite()) return 0L
        return BigDecimal.valueOf(amount)
            .multiply(BigDecimal(100))
            .setScale(0, RoundingMode.HALF_UP)
            .toLong()
    }

    fun fromPaisas(paisas: Long): Double {
        return BigDecimal.valueOf(paisas)
            .divide(BigDecimal(100), 2, RoundingMode.HALF_UP)
            .toDouble()
    }

    fun add(a: Double, b: Double): Double = round2(BigDecimal.valueOf(a).add(BigDecimal.valueOf(b)).toDouble())

    fun subtract(a: Double, b: Double): Double = round2(BigDecimal.valueOf(a).subtract(BigDecimal.valueOf(b)).toDouble())

    fun multiply(a: Double, b: Double): Double = round2(BigDecimal.valueOf(a).multiply(BigDecimal.valueOf(b)).toDouble())

    fun lineTotal(quantity: Int, unitPrice: Double): Double = multiply(quantity.toDouble(), unitPrice)

    fun computeTax(taxableSubtotal: Double, taxRatePercent: Double): Double {
        if (taxableSubtotal <= 0.0 || taxRatePercent <= 0.0) return 0.0
        return BigDecimal.valueOf(taxableSubtotal)
            .multiply(BigDecimal.valueOf(taxRatePercent))
            .divide(BigDecimal(100), 2, RoundingMode.HALF_UP)
            .toDouble()
    }

    fun computeWeightedAvgCost(
        existingQty: Int,
        existingUnitCost: Double,
        addedQty: Int,
        addedUnitCost: Double
    ): Double {
        val safeExistingQty = existingQty.coerceAtLeast(0)
        val safeAddedQty = addedQty.coerceAtLeast(0)
        val totalQty = safeExistingQty + safeAddedQty
        if (totalQty <= 0) return round2(addedUnitCost)
        val totalValue = BigDecimal.valueOf(safeExistingQty.toLong())
            .multiply(BigDecimal.valueOf(existingUnitCost))
            .add(BigDecimal.valueOf(safeAddedQty.toLong()).multiply(BigDecimal.valueOf(addedUnitCost)))
        return totalValue.divide(BigDecimal.valueOf(totalQty.toLong()), 2, RoundingMode.HALF_UP).toDouble()
    }
}
