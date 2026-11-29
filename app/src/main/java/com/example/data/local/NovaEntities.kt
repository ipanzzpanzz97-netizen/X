package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "users")
data class UserProfileEntity(
  @PrimaryKey val id: String,
  val displayName: String,
  val role: String = "ADMIN",
  val preferredLanguage: String = "EN",
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "conversations",
  indices = [Index(value = ["updatedAt"])],
)
data class ConversationEntity(
  @PrimaryKey val id: String,
  val userId: String,
  val title: String,
  val activeModelId: String,
  val lastMessagePreview: String = "",
  val isPinned: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "messages",
  foreignKeys = [
    ForeignKey(
      entity = ConversationEntity::class,
      parentColumns = ["id"],
      childColumns = ["conversationId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index(value = ["conversationId", "createdAt"])],
)
data class MessageEntity(
  @PrimaryKey val id: String,
  val conversationId: String,
  val role: String, // USER, ASSISTANT
  val content: String,
  val modelId: String,
  val providerName: String,
  val routingReason: String = "",
  val status: String = "COMPLETE", // COMPLETE, STREAMING, ERROR, STOPPED, PLACEHOLDER
  val attachmentIdsCsv: String = "",
  val isEdited: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "uploaded_files")
data class AttachmentEntity(
  @PrimaryKey val id: String,
  val userId: String,
  val displayName: String,
  val mimeType: String,
  val localPath: String,
  val sizeBytes: Long,
  val isImage: Boolean,
  val extractedText: String = "",
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "ai_providers")
data class AiProviderEntity(
  @PrimaryKey val id: String,
  val name: String,
  val format: String, // BUILT_IN_GEMINI, OPENAI_COMPATIBLE
  val endpointUrl: String,
  val hasApiKey: Boolean = false,
  val apiKeyMask: String = "",
  val isEnabled: Boolean = true,
  val isBuiltIn: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "model_configurations",
  foreignKeys = [
    ForeignKey(
      entity = AiProviderEntity::class,
      parentColumns = ["id"],
      childColumns = ["providerId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index(value = ["providerId"])],
)
data class ModelConfigEntity(
  @PrimaryKey val id: String,
  val providerId: String,
  val modelIdentifier: String,
  val displayName: String,
  val tier: String, // FAST, BALANCED, REASONING, VISION, CODING, IMAGE
  val contextWindow: Int = 128000,
  val maxOutputTokens: Int = 4096,
  val temperature: Float = 0.6f,
  val supportsStreaming: Boolean = true,
  val supportsImageInput: Boolean = true,
  val supportsImageGen: Boolean = false,
  val isEnabled: Boolean = true,
)

@Entity(tableName = "generated_images")
data class GeneratedImageEntity(
  @PrimaryKey val id: String,
  val userId: String,
  val prompt: String,
  val editInstruction: String = "",
  val sourceImagePath: String = "",
  val outputImagePath: String,
  val aspectRatio: String,
  val quality: String,
  val modelId: String,
  val providerName: String,
  val isEdited: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "usage_records")
data class UsageRecordEntity(
  @PrimaryKey val id: String,
  val userId: String,
  val providerName: String,
  val modelId: String,
  val taskType: String, // CHAT, VISION, IMAGE_GEN, IMAGE_EDIT
  val promptChars: Int,
  val responseChars: Int,
  val latencyMs: Long,
  val succeeded: Boolean,
  val errorMessage: String = "",
  val createdAt: Long = System.currentTimeMillis(),
)
