package com.praveenpayasi.receiptvault.domain.money

import kotlin.test.Test
import kotlin.test.assertEquals

class MoneyFormatterTest {
    @Test
    fun inrUsesIndianLakhCroreGrouping() {
        assertEquals("₹12,34,567.89", MoneyFormatter.format(Money(1_234_567_89, Currency.INR)))
        assertEquals("₹1,00,00,000.00", MoneyFormatter.format(Money.ofMajor(10_000_000, Currency.INR)))
        assertEquals("₹999.05", MoneyFormatter.format(Money(999_05, Currency.INR)))
    }

    @Test
    fun otherCurrenciesUseWesternGrouping() {
        assertEquals("$1,234,567.89", MoneyFormatter.format(Money(1_234_567_89, Currency.USD)))
        assertEquals("¥1,500", MoneyFormatter.format(Money(1_500, Currency.JPY)))
        assertEquals("A$0.07", MoneyFormatter.format(Money(7, Currency.AUD)))
    }

    @Test
    fun negativeAndSymbolFreeVariants() {
        assertEquals("-€12.30", MoneyFormatter.format(Money(-12_30, Currency.EUR)))
        assertEquals("1,234.00", MoneyFormatter.format(Money(1_234_00, Currency.USD), showSymbol = false))
    }

    @Test
    fun inputFormatRoundTripsThroughTheParser() {
        val original = Money(1_234_05, Currency.INR)
        val text = MoneyFormatter.formatForInput(original)

        assertEquals("1234.05", text)
        assertEquals(MoneyParseResult.Success(original), MoneyParser.parse(text, Currency.INR))
    }
}
