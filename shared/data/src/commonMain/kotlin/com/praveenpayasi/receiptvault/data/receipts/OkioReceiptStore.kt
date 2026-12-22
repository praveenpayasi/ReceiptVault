package com.praveenpayasi.receiptvault.data.receipts

import com.praveenpayasi.receiptvault.domain.repository.ReceiptStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import kotlin.uuid.Uuid

/** Receipt images stored as files in an app-private directory, using Okio's multiplatform FileSystem. */
class OkioReceiptStore(
    private val directory: Path,
    private val fileSystem: FileSystem,
    private val ioDispatcher: CoroutineDispatcher,
) : ReceiptStore {
    override suspend fun save(jpegBytes: ByteArray): String =
        withContext(ioDispatcher) {
            fileSystem.createDirectories(directory)
            val fileName = "receipt-${Uuid.random()}.jpg"
            fileSystem.write(directory / fileName) { write(jpegBytes) }
            fileName
        }

    override fun absolutePath(fileName: String): String = resolve(fileName).toString()

    override suspend fun delete(fileName: String) =
        withContext(ioDispatcher) {
            fileSystem.delete(resolve(fileName), mustExist = false)
        }

    private fun resolve(fileName: String): Path {
        // File names come from our own database; refuse anything that could escape the directory.
        require(fileName.isNotBlank() && '/' !in fileName && '\\' !in fileName && ".." !in fileName) {
            "Illegal receipt file name"
        }
        return directory / fileName
    }
}
