package com.rupeetrack.app

import android.content.Context
import com.rupeetrack.app.data.DemoDataSeeder
import com.rupeetrack.app.data.imap.JakartaImapClient
import com.rupeetrack.app.data.imap.SyncCoordinator
import com.rupeetrack.app.data.local.RupeeTrackDatabase
import com.rupeetrack.app.data.prefs.EncryptedImapCredentialStore
import com.rupeetrack.app.data.prefs.SharedPreferencesUserPreferencesStore
import com.rupeetrack.app.data.repository.RuleRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Lightweight manual dependency container scoped to the application context.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: RupeeTrackDatabase by lazy {
        RupeeTrackDatabase.build(appContext)
    }

    val credentialStore: EncryptedImapCredentialStore by lazy {
        EncryptedImapCredentialStore.create(appContext)
    }

    val userPreferencesStore: SharedPreferencesUserPreferencesStore by lazy {
        SharedPreferencesUserPreferencesStore.create(appContext)
    }

    val imapClient: JakartaImapClient by lazy {
        JakartaImapClient(
            logger = { msg -> android.util.Log.d("RupeeTrackIMAP", msg) }
        )
    }

    val syncCoordinator: SyncCoordinator by lazy {
        SyncCoordinator(
            imapClient = imapClient,
            credentialStore = credentialStore,
            transactionDao = database.transactionDao(),
            merchantRuleDao = database.merchantRuleDao(),
            balanceSnapshotDao = database.balanceSnapshotDao(),
            syncStateDao = database.syncStateDao()
        )
    }

    val ruleRepository: RuleRepository by lazy {
        RuleRepository(
            ruleDao = database.merchantRuleDao(),
            transactionDao = database.transactionDao()
        )
    }

    val demoDataSeeder: DemoDataSeeder by lazy {
        DemoDataSeeder(
            transactionDao = database.transactionDao(),
            merchantRuleDao = database.merchantRuleDao(),
            balanceSnapshotDao = database.balanceSnapshotDao(),
            syncStateDao = database.syncStateDao(),
            userPreferencesStore = userPreferencesStore
        )
    }
}
