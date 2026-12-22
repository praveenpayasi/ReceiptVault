package com.praveenpayasi.receiptvault.server

import com.praveenpayasi.receiptvault.protocol.ErrorResponse
import com.praveenpayasi.receiptvault.protocol.HealthResponse
import com.praveenpayasi.receiptvault.protocol.PushRequest
import com.praveenpayasi.receiptvault.protocol.PushResponse
import com.praveenpayasi.receiptvault.protocol.SyncJson
import com.praveenpayasi.receiptvault.protocol.SyncRoutes
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.slf4j.event.Level
import java.nio.file.Path
import kotlin.time.Clock

const val DEV_RESET = "/dev/reset"

// A development server without authentication, so it only listens on loopback unless HOST says otherwise.
fun main() {
    val host = System.getenv("HOST") ?: "127.0.0.1"
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    val dataFile = System.getProperty("receiptvault.dataFile")?.let(Path::of)
    val store = ExpenseStore(dataFile)
    // Off unless explicitly requested: lets end-to-end tests start from an empty server.
    val enableDevReset = System.getenv("RECEIPTVAULT_DEV_RESET") == "true"
    embeddedServer(Netty, port = port, host = host) { syncModule(store, enableDevReset = enableDevReset) }.start(wait = true)
}

fun Application.syncModule(
    store: ExpenseStore,
    clock: Clock = Clock.System,
    timeZone: TimeZone = TimeZone.UTC,
    enableDevReset: Boolean = false,
) {
    install(ContentNegotiation) { json(SyncJson) }
    install(CallLogging) { level = Level.INFO }
    install(StatusPages) {
        exception<BadRequestException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, ErrorResponse(cause.message ?: "Bad request"))
        }
        exception<Throwable> { call, cause ->
            call.application.environment.log
                .error("Unhandled error", cause)
            call.respond(HttpStatusCode.InternalServerError, ErrorResponse("Internal server error"))
        }
    }

    routing {
        get(SyncRoutes.HEALTH) {
            call.respond(HealthResponse(status = "ok", protocolVersion = SyncRoutes.PROTOCOL_VERSION, expenseCount = store.size()))
        }

        post(SyncRoutes.PUSH) {
            val request = call.receive<PushRequest>()
            if (request.changes.size > SyncRoutes.MAX_PUSH_BATCH) {
                call.respond(HttpStatusCode.PayloadTooLarge, ErrorResponse("At most ${SyncRoutes.MAX_PUSH_BATCH} changes per push"))
                return@post
            }
            val today = clock.todayIn(timeZone)
            val results = store.push(request.changes) { PayloadValidator.violationOf(it, today) }
            call.respond(PushResponse(results))
        }

        if (enableDevReset) {
            post(DEV_RESET) {
                store.reset()
                call.respond(HttpStatusCode.NoContent)
            }
        }

        get(SyncRoutes.PULL) {
            val cursor = call.parameters["cursor"]?.toLongOrNull()?.coerceAtLeast(0) ?: 0
            val limit = (call.parameters["limit"]?.toIntOrNull() ?: 200).coerceIn(1, SyncRoutes.MAX_PULL_PAGE)
            call.respond(store.pull(cursor, limit))
        }
    }
}
