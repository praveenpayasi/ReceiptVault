package com.praveenpayasi.receiptvault.domain.money

import kotlin.test.Test
import kotlin.test.assertEquals

class MoneyParserTest {
    private fun parse(
        input: String,
        currency: Currency = Currency.INR,
    ) = MoneyParser.parse(input, currency)

    private fun ok(
        minor: Long,
        currency: Currency = Currency.INR,
    ) = MoneyParseResult.Success(Money(minor, currency))

    private fun error(error: MoneyParseError) = MoneyParseResult.Failure(error)

    @Test
    fun parsesPlainAndDecimalInput() {
        assertEquals(ok(1_234_50), parse("1234.50"))
        assertEquals(ok(1_234_50), parse("1234.5"))
        assertEquals(ok(50), parse(".5"))
        assertEquals(ok(12_00), parse("12."))
        assertEquals(ok(0), parse("0"))
    }

    @Test
    fun acceptsSymbolsWhitespaceAndGrouping() {
        assertEquals(ok(99_00), parse(" ₹ 99 "))
        assertEquals(ok(1_23_456_00), parse("1,23,456"))
        assertEquals(ok(1_234_567_89), parse("1,234,567.89"))
        assertEquals(ok(1_234_56), parse("INR 1,234.56"))
    }

    @Test
    fun commaIsDecimalOnlyWhenItLooksLikeOne() {
        assertEquals(ok(12_50), parse("12,5"))
        assertEquals(ok(12_50), parse("12,50"))
        assertEquals(ok(1_234_00), parse("1,234"))
        assertEquals(ok(1_234_56), parse("1.234,56"))
        assertEquals(ok(1_234_567_00), parse("1.234.567"))
    }

    @Test
    fun groupingMustFollowWesternOrIndianGroupSizes() {
        assertEquals(ok(10_00_000_00), parse("10,00,000"))
        assertEquals(ok(1_00_00_000_00), parse("1,00,00,000"))
        assertEquals(ok(100_000_00), parse("100,000"))
        assertEquals(error(MoneyParseError.INVALID_FORMAT), parse("1,2,3"))
        assertEquals(error(MoneyParseError.INVALID_FORMAT), parse("1,234,56"))
        assertEquals(error(MoneyParseError.INVALID_FORMAT), parse("12.50.5"))
        assertEquals(error(MoneyParseError.INVALID_FORMAT), parse("1234,567"))
        assertEquals(error(MoneyParseError.INVALID_FORMAT), parse("12,5", Currency.JPY))
    }

    @Test
    fun zeroDecimalCurrencies() {
        assertEquals(ok(1_500, Currency.JPY), parse("1,500", Currency.JPY))
        assertEquals(error(MoneyParseError.TOO_MANY_DECIMALS), parse("15.5", Currency.JPY))
    }

    @Test
    fun rejectsInvalidInput() {
        assertEquals(error(MoneyParseError.EMPTY), parse("   "))
        assertEquals(error(MoneyParseError.EMPTY), parse("₹"))
        assertEquals(error(MoneyParseError.NEGATIVE), parse("-5"))
        assertEquals(error(MoneyParseError.TOO_MANY_DECIMALS), parse("1.234"))
        assertEquals(error(MoneyParseError.INVALID_FORMAT), parse("12abc"))
        assertEquals(error(MoneyParseError.INVALID_FORMAT), parse("1,,2"))
        assertEquals(error(MoneyParseError.INVALID_FORMAT), parse("."))
        assertEquals(error(MoneyParseError.TOO_LARGE), parse("99999999999999"))
    }
}
