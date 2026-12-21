package com.praveenpayasi.receiptvault.domain.money

/** Why user input could not be turned into [Money]. */
enum class MoneyParseError {
    EMPTY,
    INVALID_FORMAT,
    TOO_MANY_DECIMALS,
    NEGATIVE,
    TOO_LARGE,
}

sealed interface MoneyParseResult {
    data class Success(
        val money: Money,
    ) : MoneyParseResult

    data class Failure(
        val error: MoneyParseError,
    ) : MoneyParseResult
}

/**
 * Parses what a person types into an amount field — "1,234.50", "₹ 99", "12,5", "1,23,456" —
 * into exact minor units without ever going through `Double`.
 *
 * Separator rules (locale-independent, so the same input means the same amount on every platform):
 * - Both `.` and `, ` present → the right-most one is the decimal separator.
 * - Only `, ` present → it is a decimal separator when it appears once and is followed by
 *   1..fractionDigits digits ("12,5"); otherwise it is a grouping separator ("1,234").
 */
object MoneyParser {
    private const val MAX_INTEGER_DIGITS = 13

    fun parse(
        input: String,
        currency: Currency,
    ): MoneyParseResult {
        var text = input.trim()
        if (text.isEmpty()) return MoneyParseResult.Failure(MoneyParseError.EMPTY)

        text = text.replace(currency.symbol, "").replace(currency.code, "", ignoreCase = true)
        text = text.filterNot { it.isWhitespace() || it == '\'' || it == '_' }
        if (text.startsWith("-")) return MoneyParseResult.Failure(MoneyParseError.NEGATIVE)
        if (text.startsWith("+")) text = text.drop(1)
        if (text.isEmpty()) return MoneyParseResult.Failure(MoneyParseError.EMPTY)
        if (text.any { !it.isAsciiDigit() && it != '.' && it != ',' }) {
            return MoneyParseResult.Failure(MoneyParseError.INVALID_FORMAT)
        }

        val decimalIndex = decimalSeparatorIndex(text, currency)
        val integerRaw = if (decimalIndex >= 0) text.substring(0, decimalIndex) else text
        val fractionRaw = if (decimalIndex >= 0) text.substring(decimalIndex + 1) else ""

        if (fractionRaw.any { !it.isAsciiDigit() }) return MoneyParseResult.Failure(MoneyParseError.INVALID_FORMAT)
        val integerDigits = integerRaw.filter { it.isAsciiDigit() }
        if (integerRaw.isNotEmpty() && !isValidGrouping(integerRaw)) {
            return MoneyParseResult.Failure(MoneyParseError.INVALID_FORMAT)
        }
        if (integerDigits.isEmpty() && fractionRaw.isEmpty()) return MoneyParseResult.Failure(MoneyParseError.INVALID_FORMAT)
        if (fractionRaw.length > currency.fractionDigits) {
            return MoneyParseResult.Failure(MoneyParseError.TOO_MANY_DECIMALS)
        }
        val significantInteger = integerDigits.trimStart('0')
        if (significantInteger.length > MAX_INTEGER_DIGITS) return MoneyParseResult.Failure(MoneyParseError.TOO_LARGE)

        val major = significantInteger.ifEmpty { "0" }.toLong()
        val minor = fractionRaw.padEnd(currency.fractionDigits, '0').ifEmpty { "0" }.toLong()
        val minorUnits = major * currency.minorUnitsPerMajor + minor
        return MoneyParseResult.Success(Money(minorUnits, currency))
    }

    private fun decimalSeparatorIndex(
        text: String,
        currency: Currency,
    ): Int {
        val lastDot = text.lastIndexOf('.')
        val lastComma = text.lastIndexOf(',')
        return when {
            lastDot >= 0 && lastComma >= 0 -> {
                maxOf(lastDot, lastComma)
            }

            lastDot >= 0 -> {
                if (text.count { it == '.' } == 1) lastDot else -1
            }

            lastComma >= 0 -> {
                val digitsAfter = text.length - lastComma - 1
                val single = text.count { it == ',' } == 1
                if (single && currency.fractionDigits > 0 && digitsAfter in 1..currency.fractionDigits) lastComma else -1
            }

            else -> {
                -1
            }
        }
    }

    // Groups must look like "1,234,567" (Western) or "12,34,567" (Indian). Anything else is more
    // likely a typo, and accepting it would read "1,234,56" as 1,23,456.
    private fun isValidGrouping(integerPart: String): Boolean {
        if ('.' in integerPart && ',' in integerPart) return false
        val groups = integerPart.split(',', '.')
        if (groups.any { group -> group.isEmpty() || !group.all { it.isAsciiDigit() } }) return false
        if (groups.size == 1) return true
        val leading = groups.first().length
        val middle = groups.subList(1, groups.lastIndex)
        return groups.last().length == 3 &&
            when {
                middle.all { it.length == 3 } -> leading in 1..3
                middle.all { it.length == 2 } -> leading in 1..2
                else -> false
            }
    }

    private fun Char.isAsciiDigit(): Boolean = this in '0'..'9'
}
