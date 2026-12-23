package com.praveenpayasi.receiptvault.android

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.praveenpayasi.receiptvault.android.platform.AndroidBiometricAuthenticator
import com.praveenpayasi.receiptvault.android.platform.CurrentActivityTracker
import com.praveenpayasi.receiptvault.android.platform.IntentSenderResultBridge
import com.praveenpayasi.receiptvault.android.platform.MlKitReceiptScanner
import com.praveenpayasi.receiptvault.android.platform.WorkManagerSyncScheduler
import com.praveenpayasi.receiptvault.data.androidDataPlatform
import com.praveenpayasi.receiptvault.data.di.ApplicationScope
import com.praveenpayasi.receiptvault.data.di.IoDispatcher
import com.praveenpayasi.receiptvault.domain.platform.BackgroundSyncScheduler
import com.praveenpayasi.receiptvault.domain.platform.BiometricAuthenticator
import com.praveenpayasi.receiptvault.domain.platform.ReceiptScanner
import com.praveenpayasi.receiptvault.ui.app.AppSession
import com.praveenpayasi.receiptvault.ui.di.initReceiptVault
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

/** Composition root: shared modules + the Android implementations of the native ports. */
class ReceiptVaultApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val activities = CurrentActivityTracker().also(::registerActivityLifecycleCallbacks)
        val koin =
            initReceiptVault(
                dataPlatform = androidDataPlatform(this),
                platformModule =
                    module {
                        single { activities }
                        single { IntentSenderResultBridge() }
                        single<ReceiptScanner> { MlKitReceiptScanner(this@ReceiptVaultApplication, activities, get(), get()) }
                        single<BiometricAuthenticator> { AndroidBiometricAuthenticator(this@ReceiptVaultApplication, activities) }
                        single<BackgroundSyncScheduler> { WorkManagerSyncScheduler(this@ReceiptVaultApplication) }
                    },
            ) { androidContext(this@ReceiptVaultApplication) }.koin

        // Opening the database (and creating it on first launch) stays off the main thread.
        koin.get<CoroutineScope>(ApplicationScope).launch(koin.get<CoroutineDispatcher>(IoDispatcher)) {
            koin.get<AppSession>().start()
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) = koin.get<AppSession>().onAppForegrounded()

                override fun onStop(owner: LifecycleOwner) = koin.get<AppSession>().onAppBackgrounded()
            },
        )
    }
}
