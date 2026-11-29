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
    const val DEFAULT_FAST_MODEL_ID = ""
    const val DEFAULT_BALANCED_MODEL_ID = ""
    const val DEFAULT_REASONING_MODEL_ID = ""
    const val DEFAULT_IMAGE_MODEL_ID = ""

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

            override fun onOpen(db: SupportSQLiteDatabase) {
              super.onOpen(db)
              CoroutineScope(Dispatchers.IO).launch {
                INSTANCE?.let { it.novaDao().deleteBuiltInProviders() }
              }
            }
          })
          .build()
        INSTANCE = instance
        instance
      }
    }

    suspend fun ensureSeeded(dao: NovaDao) {
      dao.deleteBuiltInProviders()
      if (dao.getUser() == null) {
        seedInitialData(dao)
      }
    }

    private suspend fun seedInitialData(dao: NovaDao) {
      dao.deleteBuiltInProviders()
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
    }
  }
}
