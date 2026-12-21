package com.praveenpayasi.receiptvault.domain.money

import kotlin.math.absoluteValue

/**
 * Deterministic, locale-independent money formatting shared by Android, iOS and the server.
 *
 * INR uses Indian lakh/crore grouping (₹12,34,567.89); other currencies use Western grouping.
 */
object MoneyFormatter {
    fun format(
        money: Money,
        showSymbol: Boolean = true,
    ): String = render(money, symbol = if (showSymbol) money.currency.symbol else "", grouped = true)

    /** Plain value for pre-filling an input field: "1234.50" (no symbol, no grouping). */
    fun formatForInput(money: Money): String = render(money, symbol = "", grouped = false)

    private fun render(
        money: Money,
        symbol: String,
        grouped: Boolean,
    ): String {
        val currency = money.currency
        val absolute = money.minorUnits.absoluteValue
        val major = (absolute / currency.minorUnitsPerMajor).toString()
        val integerPart = if (grouped) group(major, currency.grouping) else major
        val fractionPart =
            if (currency.fractionDigits > 0) {
                "." + (absolute % currency.minorUnitsPerMajor).toString().padStart(currency.fractionDigits, '0')
            } else {
                ""
            }
        val sign = if (money.isNegative) "-" else ""
        return "$sign$symbol$integerPart$fractionPart"
    }

    internal fun group(
        digits: String,
        grouping: DigitGrouping,
    ): String {
        if (digits.length <= 3) return digits
        return when (grouping) {
            DigitGrouping.WESTERN -> {
                digits
                    .reversed()
                    .chunked(3)
                    .joinToString(",")
                    .reversed()
            }

            DigitGrouping.INDIAN -> {
                val lastThree = digits.takeLast(3)
                val rest = digits.dropLast(3)
                rest
                    .reversed()
                    .chunked(2)
                    .joinToString(",")
                    .reversed() + "," + lastThree
            }
        }
    }
}
