package com.praveenpayasi.receiptvault.ui

import com.praveenpayasi.receiptvault.domain.sync.SyncTrigger
import com.praveenpayasi.receiptvault.ui.app.AppSession
import com.praveenpayasi.receiptvault.ui.app.ExternalFlowTracker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class AppSessionTest {
    private val sync = FakeSyncRepository()
    private val settings = FakeSettingsRepository().apply { settings.value = settings.value.copy(biometricLockEnabled = true) }
    private val biometrics = FakeBiometricAuthenticator()
    private val scheduler = FakeBackgroundScheduler()
    private val flows = ExternalFlowTracker()
    private val clock = FakeClock()

    private fun session() = AppSession(settings, biometrics, sync, scheduler, flows, clock)

    @Test
    fun startEnablesTheSchedulerAndSyncs() {
        session().start()

        assertEquals(true, scheduler.enabled)
        assertEquals(listOf(SyncTrigger.APP_START), sync.requests)
    }

    @Test
    fun locksAfterBeingInTheBackgroundButNotDuringOwnSystemFlows() =
        runTest {
            val session = session()
            assertTrue(session.lock.value.isLocked, "locked on cold start")

            session.unlock()
            assertFalse(session.lock.value.isLocked)

            // Opening the document scanner backgrounds the app, but must not trigger the lock.
            val scanning = CompletableDeferred<Unit>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { flows.track { scanning.await() } }
            session.onAppBackgrounded()
            clock.now += 5.minutes
            session.onAppForegrounded()
            assertFalse(session.lock.value.isLocked)
            scanning.complete(Unit)

            session.onAppBackgrounded()
            clock.now += 5.minutes
            session.onAppForegrounded()
            assertTrue(session.lock.value.isLocked)
            assertTrue(SyncTrigger.FOREGROUND in sync.requests)
        }

    @Test
    fun lockIsSwitchedOffWhenNothingIsSetUpToAuthenticateWith() =
        runTest {
            biometrics.capability = biometrics.capability.copy(isAvailable = false, isSetUp = false, unavailableReason = "No screen lock")
            val session = session()

            session.unlock()

            assertFalse(session.lock.value.isLocked)
            assertFalse(settings.settings.value.biometricLockEnabled)
            assertEquals(0, biometrics.prompts)
        }

    @Test
    fun lockStaysOnWhileAuthenticationIsTemporarilyUnavailable() =
        runTest {
            biometrics.capability = biometrics.capability.copy(isAvailable = false, isSetUp = true, unavailableReason = "Too many attempts")
            val session = session()

            session.unlock()

            assertTrue(session.lock.value.isLocked)
            assertEquals("Too many attempts", session.lock.value.error)
            assertTrue(settings.settings.value.biometricLockEnabled)
        }
}
