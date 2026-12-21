package com.praveenpayasi.receiptvault.domain.money

import kotlin.test.Test
import kotlin.test.assertEquals

class PercentagesTest {
    @Test
    fun threeEqualSharesStillAddUpToOneHundred() {
        assertEquals(listOf(34, 33, 33), Percentages.of(listOf(1L, 1L, 1L)))
    }

    @Test
    fun missingPointGoesToTheLargestRemainder() {
        // 12.5 / 37.5 / 50: naive rounding gives 13 + 38 + 50 = 101
        assertEquals(listOf(13, 37, 50), Percentages.of(listOf(125L, 375L, 500L)))
    }

    @Test
    fun zeroValuesNeverReceiveRoundingPoints() {
        assertEquals(listOf(0, 0), Percentages.of(listOf(0L, 0L)))
        assertEquals(listOf(100, 0), Percentages.of(listOf(42L, 0L)))
    }
}
