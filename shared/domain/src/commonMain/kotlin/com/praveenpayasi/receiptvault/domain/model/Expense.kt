package com.praveenpayasi.receiptvault.domain.model

import com.praveenpayasi.receiptvault.domain.money.Money
import kotlinx.datetime.LocalDate
import kotlin.jvm.JvmInline
import kotlin.time.Instant
import kotlin.uuid.Uuid

/**
 * Client-generated identifier. UUIDv7 is time-ordered, so offline devices can create ids without
 * coordination while SQLite still gets near-sequential primary keys.
 */
@JvmInline
value class ExpenseId(
    val value: String,
) {
    override fun toString(): String = value

    companion object {
        fun generate(): ExpenseId = ExpenseId(Uuid.generateV7().toString())
    }
}

enum class Category {
    FOOD,
    GROCERIES,
    TRANSPORT,
    SHOPPING,
    BILLS,
    TRAVEL,
    HEALTH,
    ENTERTAINMENT,
    OTHER,
    ;

    companion object {
        /** Null for names this version does not know, e.g. a category added by a newer app. */
        fun fromName(name: String): Category? = entries.firstOrNull { it.name == name }
    }
}

/** Whether the latest local edit has been acknowledged by the sync server. */
enum class SyncState {
    SYNCED,
    PENDING,
}

data class Expense(
    val id: ExpenseId,
    val title: String,
    val amount: Money,
    val category: Category,
    val spentOn: LocalDate,
    val note: String?,
    /** File name inside the platform receipt directory; receipts are device-local in v1. */
    val receiptFileName: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val syncState: SyncState,
)

/** Search & filter criteria; empty criteria match everything. */
data class ExpenseQuery(
    val text: String = "",
    val categories: Set<Category> = emptySet(),
    val from: LocalDate? = null,
    val to: LocalDate? = null,
)
