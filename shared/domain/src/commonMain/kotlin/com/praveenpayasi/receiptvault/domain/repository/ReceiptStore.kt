package com.praveenpayasi.receiptvault.domain.repository

/** Device-local storage for receipt images (receipt binaries are not synced in v1). */
interface ReceiptStore {
    /** Persists a JPEG and returns the generated file name. */
    suspend fun save(jpegBytes: ByteArray): String

    /** Absolute path for image loading. */
    fun absolutePath(fileName: String): String

    suspend fun delete(fileName: String)
}
