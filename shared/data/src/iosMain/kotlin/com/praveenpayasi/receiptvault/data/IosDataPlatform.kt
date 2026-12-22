package com.praveenpayasi.receiptvault.data

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.praveenpayasi.receiptvault.data.di.DEFAULT_SERVER_URL
import com.praveenpayasi.receiptvault.data.di.DataPlatform
import com.praveenpayasi.receiptvault.data.local.DATABASE_NAME
import com.praveenpayasi.receiptvault.data.local.db.ReceiptVaultDatabase
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSLocale
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.Foundation.currencyCode
import platform.Foundation.currentLocale
import platform.Foundation.numberWithBool

fun iosDataPlatform(defaultServerUrl: String = DEFAULT_SERVER_URL): DataPlatform {
    val applicationSupport = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String
    val receiptsDirectory = "$applicationSupport/receipts"
    // The sync server is the backup. An iCloud restore would also clone this device's sync id.
    excludeFromBackup("$applicationSupport/databases")
    excludeFromBackup(receiptsDirectory)
    return DataPlatform(
        sqlDriverFactory = { NativeSqliteDriver(ReceiptVaultDatabase.Schema, DATABASE_NAME) },
        httpEngine = Darwin.create(),
        receiptsDirectory = receiptsDirectory,
        defaultServerUrl = defaultServerUrl,
        localeCurrencyCode = NSLocale.currentLocale.currencyCode,
    )
}

@OptIn(ExperimentalForeignApi::class)
private fun excludeFromBackup(directory: String) {
    NSFileManager.defaultManager.createDirectoryAtPath(directory, withIntermediateDirectories = true, attributes = null, error = null)
    NSURL.fileURLWithPath(directory).setResourceValue(NSNumber.numberWithBool(true), forKey = NSURLIsExcludedFromBackupKey, error = null)
}
