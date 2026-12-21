package com.praveenpayasi.receiptvault.domain.time

import kotlinx.datetime.LocalDate

/**
 * "Today" in the user's *current* time zone. Evaluated on every call (people travel with their
 * phones), and injectable so tests can pin the date.
 */
fun interface TodayProvider {
    fun today(): LocalDate
}
