package com.praveenpayasi.receiptvault.ui.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Tracks system UI the app itself launched (document scanner, device-credential screen) so that
 * leaving the app for it does not count as "the user left" for the app lock.
 */
class ExternalFlowTracker {
    private val activeCount = MutableStateFlow(0)

    val isActive: Boolean get() = activeCount.value > 0

    suspend fun <T> track(block: suspend () -> T): T {
        activeCount.update { it + 1 }
        try {
            return block()
        } finally {
            activeCount.update { it - 1 }
        }
    }
}
