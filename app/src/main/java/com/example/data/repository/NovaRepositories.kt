package com.example.data.repository

import com.example.data.local.AiProviderEntity
import com.example.data.local.AttachmentEntity
import com.example.data.local.AttachmentManager
import com.example.data.local.ConversationEntity
import com.example.data.local.GeneratedImageEntity
import com.example.data.local.MessageEntity
import com.example.data.local.ModelConfigEntity
import com.example.data.local.NovaDao
import com.example.data.local.NovaDatabase
import com.example.data.local.SecureKeyStore
import com.example.data.local.UsageRecordEntity
import com.example.data.local.UserProfileEntity
import com.example.data.remote.FirestoreSyncRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.util.UUID

class ChatRepository(
  private val dao: NovaDao,
  private val firestoreSync: FirestoreSyncRepository? = null,
) {
  private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private fun isSignedIn(): Boolean = try {
    Firebase.auth.currentUser != null
  } catch (_: Exception) {
    false
  }

  private fun currentUid(): String? = try {
    Firebase.auth.currentUser?.uid
  } catch (_: Exception) {
    null
  }

  fun observeConversations(): Flow<List<ConversationEntity>> = dao.observeConversations()

  fun searchConversations(query: String): Flow<List<ConversationEntity>> =
    if (query.isBlank()) dao.observeConversations() else dao.searchConversations(query.trim())

  fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
    dao.observeMessages(conversationId)

  suspend fun getMessages(conversationId: String): List<MessageEntity> =
    dao.getMessagesForConversation(conversationId)

  suspend fun getConversation(conversationId: String): ConversationEntity? =
    dao.getConversationById(conversationId)

  suspend fun createConversation(
    title: String,
    activeModelId: String,
  ): ConversationEntity {
    NovaDatabase.ensureSeeded(dao)
    val userId = currentUid() ?: dao.getUser()?.id ?: "local_admin"
    val conv = ConversationEntity(
      id = UUID.randomUUID().toString(),
      userId = userId,
      title = title.take(80).ifBlank { "New conversation" },
      activeModelId = activeModelId,
    )
    dao.upsertConversation(conv)
    if (isSignedIn()) {
      syncScope.launch { firestoreSync?.syncConversation(conv) }
    }
    return conv
  }

  suspend fun upsertConversation(conversation: ConversationEntity) {
    dao.upsertConversation(conversation)
    if (isSignedIn()) {
      syncScope.launch { firestoreSync?.syncConversation(conversation) }
    }
  }

  suspend fun upsertConversationFromRemote(conversation: ConversationEntity) {
    dao.upsertConversation(conversation)
  }

  suspend fun renameConversation(id: String, title: String) {
    val clean = title.trim().take(80)
    if (clean.isNotEmpty()) {
      dao.renameConversation(id, clean)
      dao.getConversationById(id)?.let { conv ->
        if (isSignedIn()) {
          syncScope.launch { firestoreSync?.syncConversation(conv) }
        }
      }
    }
  }

  suspend fun setPinned(id: String, pinned: Boolean) {
    dao.setConversationPinned(id, pinned)
    dao.getConversationById(id)?.let { conv ->
      if (isSignedIn()) {
        syncScope.launch { firestoreSync?.syncConversation(conv) }
      }
    }
  }

  suspend fun updateConversationModel(id: String, modelId: String) {
    dao.updateConversationModel(id, modelId)
    dao.getConversationById(id)?.let { conv ->
      if (isSignedIn()) {
        syncScope.launch { firestoreSync?.syncConversation(conv) }
      }
    }
  }

  suspend fun deleteConversation(id: String) {
    dao.deleteConversation(id)
    if (isSignedIn()) {
      syncScope.launch { firestoreSync?.deleteConversation(id) }
    }
  }

  suspend fun clearAllConversations() {
    val existing = dao.getConversations()
    dao.deleteAllConversations()
    if (isSignedIn()) {
      syncScope.launch {
        existing.forEach { conv -> firestoreSync?.deleteConversation(conv.id) }
      }
    }
  }

  suspend fun saveMessage(message: MessageEntity) {
    dao.upsertMessage(message)
    val conv = dao.getConversationById(message.conversationId)
    val updatedConv = if (conv != null) {
      val newTitle = if (conv.title == "New conversation" && message.role == "USER" && message.content.isNotBlank()) {
        message.content.replace("\n", " ").trim().take(42)
      } else {
        conv.title
      }
      val preview = message.content.replace("\n", " ").trim().take(90)
        .ifBlank { if (message.attachmentIdsCsv.isNotBlank()) "[Attachment]" else "" }
      val next = conv.copy(
        title = newTitle,
        lastMessagePreview = preview,
        activeModelId = message.modelId.ifBlank { conv.activeModelId },
        updatedAt = System.currentTimeMillis(),
      )
      dao.upsertConversation(next)
      next
    } else {
      null
    }

    if (isSignedIn()) {
      syncScope.launch {
        if (updatedConv != null) firestoreSync?.syncConversation(updatedConv)
        firestoreSync?.syncMessage(message)
      }
    }
  }

  suspend fun deleteMessagesAfter(conversationId: String, afterCreatedAt: Long) =
    dao.deleteMessagesAfter(conversationId, afterCreatedAt)

  suspend fun deleteMessage(messageId: String) = dao.deleteMessageById(messageId)

  suspend fun saveAttachment(attachment: AttachmentEntity) = dao.upsertAttachment(attachment)

  suspend fun getAttachmentsByIds(idsCsv: String): List<AttachmentEntity> {
    val ids = idsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    if (ids.isEmpty()) return emptyList()
    return dao.getAttachmentsByIds(ids)
  }

  fun observeAllAttachments(): Flow<List<AttachmentEntity>> = dao.observeAllAttachments()

  fun observeUsageRecords(): Flow<List<UsageRecordEntity>> = dao.observeUsageRecords()

  suspend fun clearUsageRecords() = dao.clearUsageRecords()
}

class ImageStudioRepository(
  private val dao: NovaDao,
  private val attachmentManager: AttachmentManager,
) {
  fun observeGallery(): Flow<List<GeneratedImageEntity>> = dao.observeGalleryImages()

  suspend fun saveToGallery(
    prompt: String,
    editInstruction: String,
    sourceImagePath: String,
    outputImagePath: String,
    aspectRatio: String,
    quality: String,
    modelId: String,
    providerName: String,
    isEdited: Boolean,
  ): GeneratedImageEntity {
    val userId = try {
      Firebase.auth.currentUser?.uid
    } catch (_: Exception) {
      null
    } ?: dao.getUser()?.id ?: "local_admin"
    val entity = GeneratedImageEntity(
      id = UUID.randomUUID().toString(),
      userId = userId,
      prompt = prompt,
      editInstruction = editInstruction,
      sourceImagePath = sourceImagePath,
      outputImagePath = outputImagePath,
      aspectRatio = aspectRatio,
      quality = quality,
      modelId = modelId,
      providerName = providerName,
      isEdited = isEdited,
    )
    dao.upsertGalleryImage(entity)
    return entity
  }

  suspend fun deleteGalleryImage(id: String) = dao.deleteGalleryImage(id)

  suspend fun exportToPictures(localPath: String, title: String): Result<String> =
    attachmentManager.exportImageToPictures(localPath, title)
}

class ProviderRepository(
  private val dao: NovaDao,
  private val keyStore: SecureKeyStore,
  private val firestoreSync: FirestoreSyncRepository? = null,
) {
  private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private fun isSignedIn(): Boolean = try {
    Firebase.auth.currentUser != null
  } catch (_: Exception) {
    false
  }

  fun observeProviders(): Flow<List<AiProviderEntity>> = dao.observeProviders()

  fun observeModels(): Flow<List<ModelConfigEntity>> = dao.observeModels()

  fun observeUser(): Flow<UserProfileEntity?> = dao.observeUser()

  suspend fun updateUserName(name: String) {
    val current = dao.getUser() ?: UserProfileEntity(id = "local_admin", displayName = "NOVA User")
    val clean = name.trim().take(40)
    if (clean.isNotEmpty()) {
      val updated = current.copy(displayName = clean)
      dao.upsertUser(updated)
      if (isSignedIn()) {
        syncScope.launch {
          firestoreSync?.ensureUserProfile(clean, updated.preferredLanguage)
        }
      }
    }
  }

  suspend fun saveCustomProviderWithModel(
    existingProviderId: String?,
    providerName: String,
    endpointUrl: String,
    plainApiKey: String?,
    modelIdentifier: String,
    modelDisplayName: String,
    tier: String,
    contextWindow: Int,
    maxOutputTokens: Int,
    temperature: Float,
    supportsStreaming: Boolean,
    supportsImageInput: Boolean,
    supportsImageGen: Boolean,
    isEnabled: Boolean,
  ): ModelConfigEntity {
    val providerId = existingProviderId ?: "provider_${UUID.randomUUID().toString().take(8)}"
    val existing = existingProviderId?.let { dao.getProviderById(it) }

    val hasKey: Boolean
    val mask: String
    if (!plainApiKey.isNullOrBlank()) {
      keyStore.saveApiKey(providerId, plainApiKey)
      hasKey = true
      mask = keyStore.maskKey(plainApiKey)
    } else if (existing != null) {
      hasKey = existing.hasApiKey
      mask = existing.apiKeyMask
    } else {
      hasKey = false
      mask = ""
    }

    val provider = AiProviderEntity(
      id = providerId,
      name = providerName.trim(),
      format = "OPENAI_COMPATIBLE",
      endpointUrl = endpointUrl.trim(),
      hasApiKey = hasKey,
      apiKeyMask = mask,
      isEnabled = isEnabled,
      isBuiltIn = false,
    )
    dao.upsertProvider(provider)
    if (isSignedIn()) {
      syncScope.launch { firestoreSync?.syncProvider(provider) }
    }

    if (existingProviderId != null) {
      dao.deleteModelsForProvider(providerId)
    }

    val modelId = "model_${providerId}_${modelIdentifier.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")}"
    val model = ModelConfigEntity(
      id = modelId,
      providerId = providerId,
      modelIdentifier = modelIdentifier.trim(),
      displayName = modelDisplayName.trim().ifBlank { modelIdentifier.trim() },
      tier = tier,
      contextWindow = contextWindow.coerceIn(1024, 2_000_000),
      maxOutputTokens = maxOutputTokens.coerceIn(128, 128_000),
      temperature = temperature.coerceIn(0f, 2f),
      supportsStreaming = supportsStreaming,
      supportsImageInput = supportsImageInput,
      supportsImageGen = supportsImageGen,
      isEnabled = isEnabled,
    )
    dao.upsertModel(model)
    return model
  }

  suspend fun toggleProviderEnabled(provider: AiProviderEntity, enabled: Boolean) {
    val updated = provider.copy(isEnabled = enabled)
    dao.upsertProvider(updated)
    if (isSignedIn()) {
      syncScope.launch { firestoreSync?.syncProvider(updated) }
    }
  }

  suspend fun deleteCustomProvider(providerId: String) {
    keyStore.deleteApiKey(providerId)
    dao.deleteCustomProvider(providerId)
  }

  suspend fun updateModelConfig(model: ModelConfigEntity) = dao.updateModel(model)
}
