package com.example

import android.app.Application
import com.example.data.ai.AiRepository
import com.example.data.ai.FirebaseAiLogicEngine
import com.example.data.ai.NovaAiRepository
import com.example.data.ai.OpenAiCompatibleEngine
import com.example.data.ai.SmartModelRouter
import com.example.data.local.AttachmentManager
import com.example.data.local.NovaDatabase
import com.example.data.local.SecureKeyStore
import com.example.data.local.SettingsStore
import com.example.data.remote.FirestoreSyncRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.ImageStudioRepository
import com.example.data.repository.ProviderRepository
import com.example.ui.screens.auth.isFirebaseInitialized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
  val database: NovaDatabase by lazy { NovaDatabase.getInstance(application) }
  val dao by lazy { database.novaDao() }
  val settingsStore by lazy { SettingsStore(application) }
  val secureKeyStore by lazy { SecureKeyStore(application) }
  val attachmentManager by lazy { AttachmentManager(application) }
  val smartModelRouter by lazy { SmartModelRouter() }
  val firestoreSyncRepository: FirestoreSyncRepository? by lazy {
    try {
      if (isFirebaseInitialized(application)) {
        FirestoreSyncRepository(application)
      } else {
        null
      }
    } catch (_: Exception) {
      null
    }
  }
  private val firebaseAiLogicEngine by lazy { FirebaseAiLogicEngine(application, attachmentManager) }
  private val openAiCompatibleEngine by lazy {
    OpenAiCompatibleEngine(secureKeyStore, attachmentManager)
  }

  val aiRepository: AiRepository by lazy {
    NovaAiRepository(
      context = application,
      dao = dao,
      router = smartModelRouter,
      firebaseAiLogicEngine = firebaseAiLogicEngine,
      openAiCompatibleEngine = openAiCompatibleEngine,
      firestoreSyncRepository = firestoreSyncRepository,
    )
  }

  val chatRepository by lazy { ChatRepository(dao, firestoreSyncRepository) }
  val imageStudioRepository by lazy { ImageStudioRepository(dao, attachmentManager) }
  val providerRepository by lazy { ProviderRepository(dao, secureKeyStore, firestoreSyncRepository) }
}

class NovaApplication : Application() {
  lateinit var container: AppContainer
    private set

  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    appScope.launch {
      NovaDatabase.ensureSeeded(container.dao)
    }
  }
}
