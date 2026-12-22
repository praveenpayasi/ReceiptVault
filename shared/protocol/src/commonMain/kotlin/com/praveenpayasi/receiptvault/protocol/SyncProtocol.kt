package com.praveenpayasi.receiptvault.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Wire contract between the mobile apps and the sync server. Compiled into both sides from this
 * single source, so the client and server can never disagree on field names or types.
 *
 * Push uses optimistic concurrency: every change carries the server `version` it was based on.
 * Pull is cursor based: the server hands out changes in commit order after the given cursor.
 */
object SyncRoutes {
    const val PROTOCOL_VERSION = 1
    const val HEALTH = "/health"
    const val PUSH = "/v1/sync/push"
    const val PULL = "/v1/sync/pull"
    const val MAX_PUSH_BATCH = 100
    const val MAX_PULL_PAGE = 500
}

val SyncJson: Json =
    Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "type"
    }

@Serializable
data class ExpenseDto(
    val id: String,
    val title: String,
    val amountMinor: Long,
    val currency: String,
    val category: String,
    /** ISO-8601 calendar date, e.g. 2026-12-20. */
    val spentOn: String,
    val note: String? = null,
    val deleted: Boolean = false,
    val updatedAtMillis: Long,
    val updatedBy: String,
)

@Serializable
data class VersionedExpenseDto(
    val version: Long,
    val expense: ExpenseDto,
)

@Serializable
data class PushChange(
    /** Server version this edit was based on; null for an expense the server has never seen. */
    val baseVersion: Long? = null,
    val expense: ExpenseDto,
)

@Serializable
data class PushRequest(
    val changes: List<PushChange>,
)

@Serializable
sealed interface PushResult {
    val id: String

    /** Stored; [version] is the new server version. */
    @Serializable
    @SerialName("applied")
    data class Applied(
        override val id: String,
        val version: Long,
    ) : PushResult

    /** The server moved on since `baseVersion`; [current] is what it holds now. */
    @Serializable
    @SerialName("conflict")
    data class Conflict(
        override val id: String,
        val current: VersionedExpenseDto,
    ) : PushResult

    /** Failed server-side validation; retrying the same payload will not help. */
    @Serializable
    @SerialName("rejected")
    data class Rejected(
        override val id: String,
        val reason: String,
    ) : PushResult
}

@Serializable
data class PushResponse(
    val results: List<PushResult>,
)

@Serializable
data class PullResponse(
    val changes: List<VersionedExpenseDto>,
    val nextCursor: Long,
    val hasMore: Boolean,
    /**
     * Identity of the server's data set. When it changes (another server, or the same one started
     * from scratch), versions and cursors the client remembers mean nothing anymore.
     */
    val serverEpoch: String,
)

@Serializable
data class HealthResponse(
    val status: String,
    val protocolVersion: Int,
    val expenseCount: Int,
)

@Serializable
data class ErrorResponse(
    val error: String,
)
