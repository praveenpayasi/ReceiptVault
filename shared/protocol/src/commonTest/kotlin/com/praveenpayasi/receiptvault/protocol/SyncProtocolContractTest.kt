package com.praveenpayasi.receiptvault.protocol

import kotlin.test.Test
import kotlin.test.assertEquals

/** Pins the JSON shape: changing it breaks already-installed apps, so it must be a deliberate act. */
class SyncProtocolContractTest {
    private val expense =
        ExpenseDto(
            id = "0193f6a2-7d2e-7c40-9b1e-5f2a8c1d4e01",
            title = "Lunch",
            amountMinor = 25_000,
            currency = "INR",
            category = "FOOD",
            spentOn = "2026-12-20",
            updatedAtMillis = 1_766_200_000_000,
            updatedBy = "device-a",
        )

    private val expenseJson =
        """{"id":"0193f6a2-7d2e-7c40-9b1e-5f2a8c1d4e01","title":"Lunch","amountMinor":25000,"currency":"INR",""" +
            """"category":"FOOD","spentOn":"2026-12-20","note":null,"deleted":false,"updatedAtMillis":1766200000000,"updatedBy":"device-a"}"""

    @Test
    fun pushRequestShape() {
        val request = PushRequest(listOf(PushChange(baseVersion = 2, expense = expense)))

        assertEquals(
            """{"changes":[{"baseVersion":2,"expense":$expenseJson}]}""",
            SyncJson.encodeToString(PushRequest.serializer(), request),
        )
    }

    @Test
    fun pullResponseShape() {
        val response = PullResponse(listOf(VersionedExpenseDto(3, expense)), nextCursor = 9, hasMore = false, serverEpoch = "e-1")

        assertEquals(
            """{"changes":[{"version":3,"expense":$expenseJson}],"nextCursor":9,"hasMore":false,"serverEpoch":"e-1"}""",
            SyncJson.encodeToString(PullResponse.serializer(), response),
        )
    }

    @Test
    fun pushResultsUseAStableTypeDiscriminator() {
        val response =
            PushResponse(
                listOf(
                    PushResult.Applied(id = "a", version = 3),
                    PushResult.Rejected(id = "b", reason = "Title is required"),
                ),
            )

        assertEquals(
            """{"results":[{"type":"applied","id":"a","version":3},{"type":"rejected","id":"b","reason":"Title is required"}]}""",
            SyncJson.encodeToString(PushResponse.serializer(), response),
        )
    }

    @Test
    fun conflictRoundTripsWithTheServerCopy() {
        val conflict: PushResult = PushResult.Conflict(id = expense.id, current = VersionedExpenseDto(7, expense))

        val json = SyncJson.encodeToString(PushResult.serializer(), conflict)

        assertEquals(conflict, SyncJson.decodeFromString(PushResult.serializer(), json))
    }

    @Test
    fun unknownFieldsFromANewerServerAreIgnored() {
        val json = """{"changes":[],"nextCursor":42,"hasMore":false,"serverEpoch":"e-1","serverRegion":"ap-south-1"}"""

        assertEquals(PullResponse(emptyList(), 42, false, "e-1"), SyncJson.decodeFromString(PullResponse.serializer(), json))
    }
}
