package com.praveenpayasi.receiptvault.domain.money

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MoneyTest {
    private fun inr(minor: Long) = Money(minor, Currency.INR)

    @Test
    fun arithmeticAcrossCurrenciesIsRejected() {
        assertFailsWith<IllegalArgumentException> { inr(100) + Money(100, Currency.USD) }
        assertFailsWith<IllegalArgumentException> { inr(100) > Money(100, Currency.USD) }
    }

    @Test
    fun overflowIsDetectedInsteadOfWrappingAround() {
        assertFailsWith<ArithmeticException> { inr(Long.MAX_VALUE) + inr(1) }
        assertFailsWith<ArithmeticException> { inr(Long.MIN_VALUE) - inr(1) }
        assertFailsWith<ArithmeticException> { Money.ofMajor(Long.MAX_VALUE / 10, Currency.INR) }
    }

    @Test
    fun ofMajorRespectsCurrencyFractionDigits() {
        assertEquals(12_300L, Money.ofMajor(123, Currency.USD).minorUnits)
        assertEquals(123L, Money.ofMajor(123, Currency.JPY).minorUnits)
    }

    @Test
    fun totalsAreKeptPerCurrency() {
        val amounts = listOf(Money(5_00, Currency.USD), inr(100), inr(250), Money(1_00, Currency.USD))

        assertEquals(listOf(inr(350), Money(6_00, Currency.USD)), amounts.totalsByCurrency())
    }
}
