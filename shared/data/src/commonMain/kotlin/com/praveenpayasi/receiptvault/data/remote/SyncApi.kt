package com.praveenpayasi.receiptvault.data.remote

import com.praveenpayasi.receiptvault.protocol.PullResponse
import com.praveenpayasi.receiptvault.protocol.PushRequest
import com.praveenpayasi.receiptvault.protocol.PushResponse
import com.praveenpayasi.receiptvault.protocol.SyncJson
import com.praveenpayasi.receiptvault.protocol.SyncRoutes
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json

interface SyncApi {
    suspend fun push(request: PushRequest): PushResponse

    suspend fun pull(
        cursor: Long,
        limit: Int,
    ): PullResponse
}

/** Ktor implementation; the base URL is read per call so a changed server URL applies immediately. */
class KtorSyncApi(
    private val client: HttpClient,
    private val baseUrl: () -> String,
) : SyncApi {
    override suspend fun push(request: PushRequest): PushResponse =
        client
            .post(baseUrl() + SyncRoutes.PUSH) {
                contentType(ContentType.Application.Json)
                setBody(request)
            }.body()

    override suspend fun pull(
        cursor: Long,
        limit: Int,
    ): PullResponse =
        client
            .get(baseUrl() + SyncRoutes.PULL) {
                parameter("cursor", cursor)
                parameter("limit", limit)
            }.body()
}

fun createSyncHttpClient(engine: HttpClientEngine): HttpClient =
    HttpClient(engine) {
        // Non-2xx responses throw ResponseException, which the sync engine reports as a server error.
        expectSuccess = true
        install(ContentNegotiation) { json(SyncJson) }
        install(HttpTimeout) {
            connectTimeoutMillis = 8_000
            requestTimeoutMillis = 20_000
            socketTimeoutMillis = 20_000
        }
    }
