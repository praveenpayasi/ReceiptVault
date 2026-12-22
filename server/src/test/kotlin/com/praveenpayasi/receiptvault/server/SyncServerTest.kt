package com.praveenpayasi.receiptvault.server

import com.praveenpayasi.receiptvault.protocol.ExpenseDto
import com.praveenpayasi.receiptvault.protocol.HealthResponse
import com.praveenpayasi.receiptvault.protocol.PullResponse
import com.praveenpayasi.receiptvault.protocol.PushChange
import com.praveenpayasi.receiptvault.protocol.PushRequest
import com.praveenpayasi.receiptvault.protocol.PushResponse
import com.praveenpayasi.receiptvault.protocol.PushResult
import com.praveenpayasi.receiptvault.protocol.SyncJson
import com.praveenpayasi.receiptvault.protocol.SyncRoutes
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.time.Clock
import kotlin.time.Instant

// Versioning rules live in SyncLedgerTest; these tests cover the HTTP layer around them.
class SyncServerTest {
    private val fixedClock =
        object : Clock {
            override fun now(): Instant = Instant.parse("2026-12-20T10:00:00Z")
        }

    private fun expense(
        id: String = "e-1",
        title: String = "Lunch",
        amountMinor: Long = 250_00,
        spentOn: String = "2026-12-20",
    ) = ExpenseDto(
        id = id,
        title = title,
        amountMinor = amountMinor,
        currency = "INR",
        category = "FOOD",
        spentOn = spentOn,
        updatedAtMillis = 1_000,
        updatedBy = "phone",
    )

    private fun syncTest(
        store: ExpenseStore = ExpenseStore(),
        enableDevReset: Boolean = false,
        block: suspend ApplicationTestBuilder.(HttpClient) -> Unit,
    ) = testApplication {
        application { syncModule(store, fixedClock, enableDevReset = enableDevReset) }
        val client = createClient { install(ContentNegotiation) { json(SyncJson) } }
        block(client)
    }

    private suspend fun HttpClient.pushRaw(changes: List<PushChange>): HttpResponse =
        post(SyncRoutes.PUSH) {
            contentType(ContentType.Application.Json)
            setBody(PushRequest(changes))
        }

    private suspend fun HttpClient.push(vararg changes: PushChange): List<PushResult> =
        pushRaw(changes.toList()).body<PushResponse>().results

    private suspend fun HttpClient.pull(cursor: Long): PullResponse = get(SyncRoutes.PULL) { parameter("cursor", cursor) }.body()

    @Test
    fun pushedExpenseIsServedToOtherDevices() =
        syncTest { client ->
            val result = client.push(PushChange(baseVersion = null, expense = expense()))

            assertEquals(listOf<PushResult>(PushResult.Applied("e-1", 1)), result)
            assertEquals(listOf("e-1"), client.pull(cursor = 0).changes.map { it.expense.id })
        }

    @Test
    fun payloadsAreValidatedWithTheSharedDomainRules() =
        syncTest { client ->
            val result =
                client.push(
                    PushChange(null, expense(id = "blank", title = " ")),
                    PushChange(null, expense(id = "future", spentOn = "2026-12-22")),
                    PushChange(null, expense(id = "tomorrow", spentOn = "2026-12-21")),
                )

            assertEquals(
                listOf(
                    PushResult.Rejected("blank", "Title is required"),
                    PushResult.Rejected("future", "Date is in the future"),
                    PushResult.Applied("tomorrow", 1),
                ),
                result,
            )
        }

    @Test
    fun oversizedBatchesAreRefused() =
        syncTest { client ->
            val changes = (0..SyncRoutes.MAX_PUSH_BATCH).map { PushChange(null, expense(id = "e-$it")) }

            assertEquals(HttpStatusCode.PayloadTooLarge, client.pushRaw(changes).status)
        }

    @Test
    fun healthReportsProtocolVersion() =
        syncTest { client ->
            val response = client.get(SyncRoutes.HEALTH)

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(SyncRoutes.PROTOCOL_VERSION, response.body<HealthResponse>().protocolVersion)
        }

    @Test
    fun devResetIsOnlyAvailableWhenExplicitlyEnabled() {
        syncTest { client ->
            assertEquals(HttpStatusCode.NotFound, client.post(DEV_RESET).status)
        }
        syncTest(enableDevReset = true) { client ->
            client.push(PushChange(null, expense()))
            val epochBefore = client.pull(0).serverEpoch

            assertEquals(HttpStatusCode.NoContent, client.post(DEV_RESET).status)

            val afterReset = client.pull(0)
            assertEquals(0, afterReset.changes.size)
            assertNotEquals(epochBefore, afterReset.serverEpoch)
        }
    }

    @Test
    fun stateAndEpochSurviveARestartWhenPersisted() {
        val file = Files.createTempDirectory("receiptvault").resolve("expenses.json")
        val store = ExpenseStore(file)
        runBlocking { store.push(listOf(PushChange(null, expense())), violationOf = { null }) }

        val reloaded = ExpenseStore(file)

        assertEquals(1, runBlocking { reloaded.size() })
        assertEquals(runBlocking { store.pull(0, 10) }, runBlocking { reloaded.pull(0, 10) })
    }
}
