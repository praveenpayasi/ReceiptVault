package com.praveenpayasi.receiptvault.data

import com.praveenpayasi.receiptvault.data.remote.KtorSyncApi
import com.praveenpayasi.receiptvault.data.remote.createSyncHttpClient
import com.praveenpayasi.receiptvault.data.sync.toSyncError
import com.praveenpayasi.receiptvault.domain.sync.SyncErrorKind
import com.praveenpayasi.receiptvault.protocol.ExpenseDto
import com.praveenpayasi.receiptvault.protocol.PushChange
import com.praveenpayasi.receiptvault.protocol.PushRequest
import com.praveenpayasi.receiptvault.protocol.PushResult
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Instant

class KtorSyncApiTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    @Test
    fun pushPostsJsonToTheConfiguredServerAndDecodesResults() =
        runTest {
            var body = ""
            val engine =
                MockEngine { request ->
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals("http://10.0.0.5:8080/v1/sync/push", request.url.toString())
                    body = request.body.toByteArray().decodeToString()
                    respond("""{"results":[{"type":"applied","id":"e-1","version":4}]}""", HttpStatusCode.OK, json)
                }
            val api = KtorSyncApi(createSyncHttpClient(engine)) { "http://10.0.0.5:8080" }
            val dto = ExpenseDto("e-1", "Lunch", 250_00, "INR", "FOOD", "2026-12-20", updatedAtMillis = 1, updatedBy = "phone")

            val response = api.push(PushRequest(listOf(PushChange(baseVersion = 3, expense = dto))))

            assertEquals(listOf<PushResult>(PushResult.Applied("e-1", 4)), response.results)
            assertTrue(""""baseVersion":3""" in body, body)
        }

    @Test
    fun httpErrorsAreReportedAsServerErrors() =
        runTest {
            val engine = MockEngine { respond("boom", HttpStatusCode.InternalServerError) }
            val api = KtorSyncApi(createSyncHttpClient(engine)) { "http://localhost" }

            val failure = assertFailsWith<Exception> { api.pull(0, 10) }

            val error = failure.toSyncError(Instant.fromEpochMilliseconds(0))
            assertEquals(SyncErrorKind.SERVER, error.kind)
            assertEquals("Server error (HTTP 500)", error.message)
        }
}
