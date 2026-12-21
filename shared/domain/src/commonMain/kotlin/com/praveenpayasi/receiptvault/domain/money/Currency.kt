package com.praveenpayasi.receiptvault.domain.money

/**
 * Currencies supported by the vault.
 *
 * Amounts are always stored as integer minor units (paise, cents, …), so every calculation is
 * exact — there is no floating point anywhere in the money path.
 */
enum class Currency(
    val code: String,
    val symbol: String,
    val fractionDigits: Int,
    val grouping: DigitGrouping,
) {
    INR(code = "INR", symbol = "₹", fractionDigits = 2, grouping = DigitGrouping.INDIAN),
    USD(code = "USD", symbol = "$", fractionDigits = 2, grouping = DigitGrouping.WESTERN),
    EUR(code = "EUR", symbol = "€", fractionDigits = 2, grouping = DigitGrouping.WESTERN),
    GBP(code = "GBP", symbol = "£", fractionDigits = 2, grouping = DigitGrouping.WESTERN),
    AUD(code = "AUD", symbol = "A$", fractionDigits = 2, grouping = DigitGrouping.WESTERN),
    JPY(code = "JPY", symbol = "¥", fractionDigits = 0, grouping = DigitGrouping.WESTERN),
    ;

    /** 100 for INR/USD, 1 for JPY. */
    val minorUnitsPerMajor: Long = pow10(fractionDigits)

    companion object {
        fun fromCode(code: String): Currency? = entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) }
    }
}

/** How the integer part of an amount is grouped when displayed. */
enum class DigitGrouping {
    /** 1,234,567.89 */
    WESTERN,

    /** 12,34,567.89 — lakh/crore grouping used for INR. */
    INDIAN,
}

internal fun pow10(exponent: Int): Long {
    require(exponent in 0..18) { "Exponent out of range: $exponent" }
    var result = 1L
    repeat(exponent) { result *= 10 }
    return result
}
