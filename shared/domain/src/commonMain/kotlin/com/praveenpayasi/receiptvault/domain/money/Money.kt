package com.praveenpayasi.receiptvault.domain.money

/**
 * An exact monetary amount: integer [minorUnits] (e.g. paise) of a [currency].
 *
 * Arithmetic is overflow-checked and only allowed between amounts of the same currency —
 * mixing currencies silently is the classic expense-app bug this type makes impossible.
 */
data class Money(
    val minorUnits: Long,
    val currency: Currency,
) : Comparable<Money> {
    val isPositive: Boolean get() = minorUnits > 0L
    val isNegative: Boolean get() = minorUnits < 0L

    operator fun plus(other: Money): Money {
        requireSameCurrency(other)
        return Money(addExact(minorUnits, other.minorUnits), currency)
    }

    operator fun minus(other: Money): Money {
        requireSameCurrency(other)
        return Money(addExact(minorUnits, negateExact(other.minorUnits)), currency)
    }

    override fun compareTo(other: Money): Int {
        requireSameCurrency(other)
        return minorUnits.compareTo(other.minorUnits)
    }

    private fun requireSameCurrency(other: Money) {
        require(currency == other.currency) { "Currency mismatch: ${currency.code} vs ${other.currency.code}" }
    }

    override fun toString(): String = "${currency.code} ${MoneyFormatter.formatForInput(this)}"

    companion object {
        fun zero(currency: Currency): Money = Money(0, currency)

        fun ofMajor(
            major: Long,
            currency: Currency,
        ): Money = Money(multiplyExact(major, currency.minorUnitsPerMajor), currency)
    }
}

/** Sums amounts of a single currency; an empty collection yields zero. */
fun Iterable<Money>.sum(currency: Currency): Money = fold(Money.zero(currency)) { acc, money -> acc + money }

/** One total per currency present, in [Currency] declaration order. */
fun Iterable<Money>.totalsByCurrency(): List<Money> =
    groupBy { it.currency }
        .map { (currency, amounts) -> amounts.sum(currency) }
        .sortedBy { it.currency.ordinal }

internal fun addExact(
    a: Long,
    b: Long,
): Long {
    val result = a + b
    if ((a xor result) and (b xor result) < 0) throw ArithmeticException("Money overflow")
    return result
}

internal fun negateExact(a: Long): Long {
    if (a == Long.MIN_VALUE) throw ArithmeticException("Money overflow")
    return -a
}

internal fun multiplyExact(
    a: Long,
    b: Long,
): Long {
    if (a == 0L || b == 0L) return 0L
    val result = a * b
    if (result / b != a || (a == -1L && b == Long.MIN_VALUE) || (b == -1L && a == Long.MIN_VALUE)) {
        throw ArithmeticException("Money overflow")
    }
    return result
}
