package com.example.util

import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Generates deterministic, valid EAN-13 numeric barcodes encoding the product's selling price
 * so POS scanning and label printing work automatically without manual barcode typing.
 *
 * Format (13 digits total):
 * - Prefix: "29" (GS1 in-store / price-embedded variable prefix)
 * - Item hash (4 digits): deterministic digits derived from product name/category
 * - Selling price in whole units or paisas (6 digits): e.g. Rs 250 -> "000250" (or up to 999999)
 * - EAN-13 check digit (1 digit)
 */
object BarcodePriceHelper {

    fun generatePriceEncodedBarcode(
        salePrice: Double,
        productName: String = "",
        salt: Int = 0
    ): String {
        val safePrice = if (salePrice.isFinite() && salePrice > 0.0) salePrice else 1.0
        val wholePrice = safePrice.roundToLong().coerceIn(1L, 999_999L)
        val pricePart = wholePrice.toString().padStart(6, '0').takeLast(6)

        val cleaned = productName.trim().lowercase()
        var hash = 17 + salt * 31
        for (ch in cleaned) {
            hash = hash * 31 + ch.code
        }
        val itemPart = (abs(hash) % 10_000).toString().padStart(4, '0')

        val payload12 = "29$itemPart$pricePart"
        val checkDigit = computeEan13CheckDigit(payload12)
        return "$payload12$checkDigit"
    }

    fun computeEan13CheckDigit(first12Digits: String): Int {
        val digits = first12Digits.filter { it.isDigit() }.take(12).padStart(12, '0')
        var sum = 0
        for (i in 0 until 12) {
            val d = digits[i] - '0'
            sum += if (i % 2 == 0) d else d * 3
        }
        return (10 - (sum % 10)) % 10
    }

    fun isValidEan13(code: String): Boolean {
        if (code.length != 13 || code.any { !it.isDigit() }) return false
        val expected = computeEan13CheckDigit(code.substring(0, 12))
        return (code[12] - '0') == expected
    }
}
