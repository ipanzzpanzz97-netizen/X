package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
  entities = [
    UserProfileEntity::class,
    ConversationEntity::class,
    MessageEntity::class,
    AttachmentEntity::class,
    AiProviderEntity::class,
    ModelConfigEntity::class,
    GeneratedImageEntity::class,
    UsageRecordEntity::class,
  ],
  version = 1,
  exportSchema = false,
)
abstract class NovaDatabase : RoomDatabase() {
  abstract fun novaDao(): NovaDao

  companion object {
    const val BUILT_IN_PROVIDER_ID = "provider_gemini_builtin"
    const val DEFAULT_FAST_MODEL_ID = "gemini-3.5-flash-lite"
    const val DEFAULT_BALANCED_MODEL_ID = "gemini-3.8-flash"
    const val DEFAULT_REASONING_MODEL_ID = "gemini-4-argon"
    const val DEFAULT_IMAGE_MODEL_ID = "gemini-nano-banana-2.1"

    @Volatile
    private var INSTANCE: NovaDatabase? = null

    fun getInstance(context: Context): NovaDatabase {
      return INSTANCE ?: synchronized(this) {
        val instance = Room.databaseBuilder(
          context.applicationContext,
          NovaDatabase::class.java,
          "nova_ai_studio.db",
        )
          .addCallback(object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
              super.onCreate(db)
              CoroutineScope(Dispatchers.IO).launch {
                INSTANCE?.let { seedInitialData(it.novaDao()) }
              }
            }
          })
          .build()
        INSTANCE = instance
        instance
      }
    }

    suspend fun ensureSeeded(dao: NovaDao) {
      if (dao.getUser() == null || dao.getProviders().isEmpty()) {
        seedInitialData(dao)
      }
    }

    private suspend fun seedInitialData(dao: NovaDao) {
      if (dao.getUser() == null) {
        dao.upsertUser(
          UserProfileEntity(
            id = "local_admin",
            displayName = "NOVA User",
            role = "ADMIN",
            preferredLanguage = "EN",
          )
        )
      }

      if (dao.getProviders().isEmpty()) {
        dao.upsertProvider(
          AiProviderEntity(
            id = BUILT_IN_PROVIDER_ID,
            name = "Google Gemini (Firebase AI Logic)",
            format = "BUILT_IN_GEMINI",
            endpointUrl = "firebase://ai-logic",
            hasApiKey = false,
            apiKeyMask = "",
            isEnabled = true,
            isBuiltIn = true,
          )
        )

        val defaultModels = listOf(
          ModelConfigEntity(
            id = DEFAULT_BALANCED_MODEL_ID,
            providerId = BUILT_IN_PROVIDER_ID,
            modelIdentifier = "gemini-3.8-flash",
            displayName = "Gemini 3.8 Flash",
            tier = "BALANCED",
            contextWindow = 1000000,
            maxOutputTokens = 8192,
            temperature = 0.6f,
            supportsStreaming = true,
            supportsImageInput = true,
            supportsImageGen = false,
            isEnabled = true,
          ),
          ModelConfigEntity(
            id = DEFAULT_FAST_MODEL_ID,
            providerId = BUILT_IN_PROVIDER_ID,
            modelIdentifier = "gemini-3.5-flash-lite",
            displayName = "Gemini 3.5 Flash-Lite",
            tier = "FAST",
            contextWindow = 1000000,
            maxOutputTokens = 4096,
            temperature = 0.5f,
            supportsStreaming = true,
            supportsImageInput = true,
            supportsImageGen = false,
            isEnabled = true,
          ),
          ModelConfigEntity(
            id = DEFAULT_REASONING_MODEL_ID,
            providerId = BUILT_IN_PROVIDER_ID,
            modelIdentifier = "gemini-4-argon",
            displayName = "Gemini 4 Argon",
            tier = "REASONING",
            contextWindow = 2000000,
            maxOutputTokens = 16384,
            temperature = 0.4f,
            supportsStreaming = true,
            supportsImageInput = true,
            supportsImageGen = false,
            isEnabled = true,
          ),
          ModelConfigEntity(
            id = DEFAULT_IMAGE_MODEL_ID,
            providerId = BUILT_IN_PROVIDER_ID,
            modelIdentifier = "gemini-nano-banana-2.1",
            displayName = "Nano Banana 2.1",
            tier = "IMAGE",
            contextWindow = 65536,
            maxOutputTokens = 2048,
            temperature = 0.7f,
            supportsStreaming = false,
            supportsImageInput = true,
            supportsImageGen = true,
            isEnabled = true,
          ),
        )
        defaultModels.forEach { dao.upsertModel(it) }
      }
    }
  }
}
