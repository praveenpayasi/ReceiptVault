package com.praveenpayasi.receiptvault.domain.money

/**
 * Whole-number percentages that always add up to exactly 100 (largest-remainder method).
 *
 * Naive rounding of e.g. three equal shares gives 33 + 33 + 33 = 99 % in a chart legend; this
 * hands the missing point to the share that lost the most to rounding.
 */
object Percentages {
    fun of(values: List<Long>): List<Int> {
        require(values.all { it >= 0 }) { "Values must not be negative" }
        val total = values.fold(0L) { acc, v -> addExact(acc, v) }
        if (total == 0L) return List(values.size) { 0 }

        val floors = IntArray(values.size)
        val remainders = LongArray(values.size)
        values.forEachIndexed { i, value ->
            val scaled = multiplyExact(value, 100)
            floors[i] = (scaled / total).toInt()
            remainders[i] = scaled % total
        }
        var missing = 100 - floors.sum()
        values.indices
            .sortedWith(compareByDescending<Int> { remainders[it] }.thenBy { it })
            .forEach { index ->
                if (missing > 0 && values[index] > 0) {
                    floors[index] += 1
                    missing -= 1
                }
            }
        return floors.toList()
    }
}
