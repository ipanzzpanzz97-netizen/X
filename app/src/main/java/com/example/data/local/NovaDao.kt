package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface NovaDao {
  // User Profile
  @Query("SELECT * FROM users LIMIT 1")
  fun observeUser(): Flow<UserProfileEntity?>

  @Query("SELECT * FROM users LIMIT 1")
  suspend fun getUser(): UserProfileEntity?

  @Upsert
  suspend fun upsertUser(user: UserProfileEntity)

  // Conversations
  @Query("SELECT * FROM conversations ORDER BY isPinned DESC, updatedAt DESC")
  fun observeConversations(): Flow<List<ConversationEntity>>

  @Query("SELECT * FROM conversations ORDER BY isPinned DESC, updatedAt DESC")
  suspend fun getConversations(): List<ConversationEntity>

  @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
  suspend fun getConversationById(id: String): ConversationEntity?

  @Upsert
  suspend fun upsertConversation(conversation: ConversationEntity)

  @Query("UPDATE conversations SET title = :title, updatedAt = :updatedAt WHERE id = :id")
  suspend fun renameConversation(id: String, title: String, updatedAt: Long = System.currentTimeMillis())

  @Query("UPDATE conversations SET isPinned = :pinned WHERE id = :id")
  suspend fun setConversationPinned(id: String, pinned: Boolean)

  @Query("UPDATE conversations SET activeModelId = :modelId WHERE id = :id")
  suspend fun updateConversationModel(id: String, modelId: String)

  @Query("DELETE FROM conversations WHERE id = :id")
  suspend fun deleteConversation(id: String)

  @Query("DELETE FROM conversations")
  suspend fun deleteAllConversations()

  @Query(
    """
    SELECT DISTINCT c.* FROM conversations c
    LEFT JOIN messages m ON c.id = m.conversationId
    WHERE c.title LIKE '%' || :query || '%' OR m.content LIKE '%' || :query || '%'
    ORDER BY c.isPinned DESC, c.updatedAt DESC
    """
  )
  fun searchConversations(query: String): Flow<List<ConversationEntity>>

  // Messages
  @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
  fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

  @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
  suspend fun getMessagesForConversation(conversationId: String): List<MessageEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertMessage(message: MessageEntity)

  @Query("DELETE FROM messages WHERE conversationId = :conversationId AND createdAt > :afterCreatedAt")
  suspend fun deleteMessagesAfter(conversationId: String, afterCreatedAt: Long)

  @Query("DELETE FROM messages WHERE id = :messageId")
  suspend fun deleteMessageById(messageId: String)

  // Attachments
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAttachment(attachment: AttachmentEntity)

  @Query("SELECT * FROM uploaded_files WHERE id IN (:ids)")
  suspend fun getAttachmentsByIds(ids: List<String>): List<AttachmentEntity>

  @Query("SELECT * FROM uploaded_files")
  fun observeAllAttachments(): Flow<List<AttachmentEntity>>

  // Providers & Models
  @Query("SELECT * FROM ai_providers ORDER BY isBuiltIn DESC, createdAt ASC")
  fun observeProviders(): Flow<List<AiProviderEntity>>

  @Query("SELECT * FROM ai_providers ORDER BY isBuiltIn DESC, createdAt ASC")
  suspend fun getProviders(): List<AiProviderEntity>

  @Query("SELECT * FROM ai_providers WHERE id = :id LIMIT 1")
  suspend fun getProviderById(id: String): AiProviderEntity?

  @Upsert
  suspend fun upsertProvider(provider: AiProviderEntity)

  @Query("DELETE FROM ai_providers WHERE isBuiltIn = 1")
  suspend fun deleteBuiltInProviders()

  @Query("DELETE FROM ai_providers WHERE id = :id AND isBuiltIn = 0")
  suspend fun deleteCustomProvider(id: String)

  @Query("SELECT * FROM model_configurations ORDER BY displayName ASC")
  fun observeModels(): Flow<List<ModelConfigEntity>>

  @Query("SELECT * FROM model_configurations WHERE isEnabled = 1")
  suspend fun getEnabledModels(): List<ModelConfigEntity>

  @Query("SELECT * FROM model_configurations WHERE id = :id LIMIT 1")
  suspend fun getModelById(id: String): ModelConfigEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertModel(model: ModelConfigEntity)

  @Query("DELETE FROM model_configurations WHERE providerId = :providerId")
  suspend fun deleteModelsForProvider(providerId: String)

  @Update
  suspend fun updateModel(model: ModelConfigEntity)

  // Gallery
  @Query("SELECT * FROM generated_images ORDER BY createdAt DESC")
  fun observeGalleryImages(): Flow<List<GeneratedImageEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertGalleryImage(image: GeneratedImageEntity)

  @Query("DELETE FROM generated_images WHERE id = :id")
  suspend fun deleteGalleryImage(id: String)

  // Usage Records
  @Query("SELECT * FROM usage_records ORDER BY createdAt DESC LIMIT 100")
  fun observeUsageRecords(): Flow<List<UsageRecordEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertUsageRecord(record: UsageRecordEntity)

  @Query("DELETE FROM usage_records")
  suspend fun clearUsageRecords()
}
