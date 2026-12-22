package com.praveenpayasi.receiptvault.data

import com.praveenpayasi.receiptvault.data.receipts.OkioReceiptStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

@OptIn(ExperimentalCoroutinesApi::class)
class OkioReceiptStoreTest {
    private val fileSystem = FakeFileSystem()
    private val directory = "/app/receipts".toPath()

    @Test
    fun savedReceiptCanBeReadAndDeleted() =
        runTest {
            val store = OkioReceiptStore(directory, fileSystem, UnconfinedTestDispatcher(testScheduler))

            val name = store.save(byteArrayOf(1, 2, 3))

            assertContentEquals(byteArrayOf(1, 2, 3), fileSystem.read(store.absolutePath(name).toPath()) { readByteArray() })
            store.delete(name)
            assertFalse(fileSystem.exists(directory / name))
        }

    @Test
    fun fileNamesThatCouldLeaveTheDirectoryAreRefused() =
        runTest {
            val store = OkioReceiptStore(directory, fileSystem, UnconfinedTestDispatcher(testScheduler))

            for (name in listOf("../secrets.db", "nested/receipt.jpg", "..", " ", "a\\b.jpg")) {
                assertFailsWith<IllegalArgumentException>(name) { store.absolutePath(name) }
            }
        }
}
