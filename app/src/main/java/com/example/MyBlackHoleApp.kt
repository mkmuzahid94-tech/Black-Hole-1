package com.example

import android.app.Application
import com.example.data.local.BlackHoleDatabase
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repository.BlackHoleRepository
import com.example.data.share.ExternalShareBackendClient
import com.example.security.KeystoreCryptoManager
import com.example.telegram.EncryptedSessionStore
import com.example.telegram.TelegramMtProtoClient
import com.example.util.NetworkMonitor
import com.example.util.NotificationHelper

class MyBlackHoleApp : Application() {

    lateinit var database: BlackHoleDatabase
        private set
    lateinit var preferences: AppPreferencesRepository
        private set
    lateinit var cryptoManager: KeystoreCryptoManager
        private set
    lateinit var sessionStore: EncryptedSessionStore
        private set
    lateinit var mtProtoClient: TelegramMtProtoClient
        private set
    lateinit var networkMonitor: NetworkMonitor
        private set
    lateinit var shareBackendClient: ExternalShareBackendClient
        private set
    lateinit var repository: BlackHoleRepository
        private set

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        database = BlackHoleDatabase.getInstance(this)
        preferences = AppPreferencesRepository(this)
        cryptoManager = KeystoreCryptoManager(this)
        sessionStore = EncryptedSessionStore(this, cryptoManager)
        mtProtoClient = TelegramMtProtoClient(sessionStore)
        networkMonitor = NetworkMonitor(this)
        shareBackendClient = ExternalShareBackendClient()
        repository = BlackHoleRepository(
            context = this,
            db = database,
            preferences = preferences,
            crypto = cryptoManager,
            mtProto = mtProtoClient,
            networkMonitor = networkMonitor,
            shareBackendClient = shareBackendClient
        )
    }
}
