package com.example.ui.screens.chat

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.ai.AiRepository
import com.example.data.ai.AiStreamEvent
import com.example.data.local.AiProviderEntity
import com.example.data.local.AttachmentEntity
import com.example.data.local.AttachmentManager
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.local.ModelConfigEntity
import com.example.data.local.NovaDatabase
import com.example.data.local.ResponseMode
import com.example.data.local.SettingsStore
import com.example.data.local.UserSettings
import com.example.data.repository.ChatRepository
import com.example.data.repository.ProviderRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class ChatMessageUi(
  val entity: MessageEntity,
  val attachments: List<AttachmentEntity> = emptyList(),
)

data class ChatUiState(
  val conversation: ConversationEntity? = null,
  val messages: List<ChatMessageUi> = emptyList(),
  val pendingAttachments: List<AttachmentEntity> = emptyList(),
  val inputText: String = "",
  val editingMessageId: String? = null,
  val isStreaming: Boolean = false,
  val streamingText: String = "",
  val streamingModelName: String = "",
  val activeModel: ModelConfigEntity? = null,
  val activeProvider: AiProviderEntity? = null,
  val routingReason: String = "",
  val errorMessage: String? = null,
  val isManualModelOverride: Boolean = false,
)

class ChatViewModel(
  private val chatRepository: ChatRepository,
  private val providerRepository: ProviderRepository,
  private val aiRepository: AiRepository,
  private val attachmentManager: AttachmentManager,
  private val settingsStore: SettingsStore,
) : ViewModel() {

  private val activeConversationId = MutableStateFlow<String?>(null)
  private val manualModelId = MutableStateFlow<String?>(null)
  private val inputTextFlow = MutableStateFlow("")
  private val pendingAttachmentsFlow = MutableStateFlow<List<AttachmentEntity>>(emptyList())
  private val editingMessageIdFlow = MutableStateFlow<String?>(null)
  private val isStreamingFlow = MutableStateFlow(false)
  private val streamingTextFlow = MutableStateFlow("")
  private val streamingModelNameFlow = MutableStateFlow("")
  private val routingReasonFlow = MutableStateFlow("")
  private val errorMessageFlow = MutableStateFlow<String?>(null)

  private var generationJob: Job? = null

  val settings: StateFlow<UserSettings> = settingsStore.settingsFlow
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserSettings())

  val providers: StateFlow<List<AiProviderEntity>> = providerRepository.observeProviders()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val models: StateFlow<List<ModelConfigEntity>> = providerRepository.observeModels()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  private val messagesFlow = activeConversationId.flatMapLatest { convId ->
    if (convId == null) flowOf(emptyList()) else chatRepository.observeMessages(convId)
  }

  private val allAttachmentsFlow = chatRepository.observeAllAttachments()

  private val activeConversationFlow = combine(
    activeConversationId,
    chatRepository.observeConversations(),
  ) { id, list ->
    if (id == null) null else list.firstOrNull { it.id == id }
  }

  val uiState: StateFlow<ChatUiState> = combine(
    combine(activeConversationFlow, messagesFlow, allAttachmentsFlow) { conv, msgs, atts ->
      val attMap = atts.associateBy { it.id }
      val msgUis = msgs.map { m ->
        val attached = m.attachmentIdsCsv
          .split(",")
          .mapNotNull { attMap[it.trim()] }
        ChatMessageUi(entity = m, attachments = attached)
      }
      conv to msgUis
    },
    combine(inputTextFlow, pendingAttachmentsFlow, editingMessageIdFlow) { input, pending, editingId ->
      Triple(input, pending, editingId)
    },
    combine(isStreamingFlow, streamingTextFlow, streamingModelNameFlow, routingReasonFlow) { streaming, text, modelName, reason ->
      listOf(streaming, text, modelName, reason)
    },
    combine(models, providers, settings, manualModelId, errorMessageFlow) { mList, pList, s, manualId, err ->
      val enabledProviderIds = pList.filter { !it.isBuiltIn && it.isEnabled }.map { it.id }.toSet()
      val enabledChatModels = mList
        .filter { it.isEnabled && it.providerId in enabledProviderIds }
        .sortedBy { if (it.supportsImageGen) 1 else 0 }
      val effectiveId = manualId ?: s.defaultTextModelId
      val activeModel = enabledChatModels.firstOrNull { it.id == effectiveId } ?: enabledChatModels.firstOrNull()
      val activeProvider = pList.firstOrNull { it.id == activeModel?.providerId }
      listOf(activeModel, activeProvider, manualId != null, err)
    },
  ) { (conv, msgUis), (input, pending, editingId), streamMeta, modelMeta ->
    ChatUiState(
      conversation = conv,
      messages = msgUis,
      pendingAttachments = pending,
      inputText = input,
      editingMessageId = editingId,
      isStreaming = streamMeta[0] as Boolean,
      streamingText = streamMeta[1] as String,
      streamingModelName = streamMeta[2] as String,
      routingReason = streamMeta[3] as String,
      activeModel = modelMeta[0] as ModelConfigEntity?,
      activeProvider = modelMeta[1] as AiProviderEntity?,
      isManualModelOverride = modelMeta[2] as Boolean,
      errorMessage = modelMeta[3] as String?,
    )
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ChatUiState())

  fun updateInput(text: String) {
    inputTextFlow.value = text
    errorMessageFlow.value = null
  }

  fun startNewChat(prefillPrompt: String = "") {
    stopGeneration()
    activeConversationId.value = null
    pendingAttachmentsFlow.value = emptyList()
    editingMessageIdFlow.value = null
    errorMessageFlow.value = null
    inputTextFlow.value = prefillPrompt
    routingReasonFlow.value = ""
  }

  fun openConversation(conversationId: String) {
    stopGeneration()
    activeConversationId.value = conversationId
    pendingAttachmentsFlow.value = emptyList()
    editingMessageIdFlow.value = null
    errorMessageFlow.value = null
    viewModelScope.launch {
      val conv = chatRepository.getConversation(conversationId)
      if (conv != null && conv.activeModelId.isNotBlank()) {
        manualModelId.value = null
      }
    }
  }

  fun renameActiveConversation(newTitle: String) {
    val convId = activeConversationId.value ?: return
    viewModelScope.launch {
      chatRepository.renameConversation(convId, newTitle)
    }
  }

  fun deleteActiveConversation() {
    val convId = activeConversationId.value ?: return
    viewModelScope.launch {
      stopGeneration()
      chatRepository.deleteConversation(convId)
      activeConversationId.value = null
    }
  }

  fun toggleSmartRouting(enabled: Boolean) {
    viewModelScope.launch {
      settingsStore.setSmartRoutingEnabled(enabled)
      if (enabled) manualModelId.value = null
    }
  }

  fun selectModel(model: ModelConfigEntity) {
    manualModelId.value = model.id
    viewModelScope.launch {
      settingsStore.setSmartRoutingEnabled(false)
      settingsStore.setDefaultTextModelId(model.id)
      activeConversationId.value?.let { chatRepository.updateConversationModel(it, model.id) }
    }
  }

  fun setResponseMode(mode: ResponseMode) {
    viewModelScope.launch { settingsStore.setResponseMode(mode) }
  }

  fun dismissError() {
    errorMessageFlow.value = null
  }

  private fun safeCurrentUid(): String = try {
    Firebase.auth.currentUser?.uid
  } catch (_: Exception) {
    null
  } ?: "local_admin"

  fun importAttachments(uris: List<Uri>, forceImage: Boolean) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
      val uid = safeCurrentUid()
      val added = mutableListOf<AttachmentEntity>()
      for (uri in uris) {
        val result = attachmentManager.importUri(uri, userId = uid, forceImage = forceImage)
        result.onSuccess { att ->
          chatRepository.saveAttachment(att)
          added.add(att)
        }.onFailure { err ->
          errorMessageFlow.value = err.localizedMessage ?: "Failed to attach file."
        }
      }
      if (added.isNotEmpty()) {
        pendingAttachmentsFlow.value = pendingAttachmentsFlow.value + added
      }
    }
  }

  fun stageLocalImageAttachment(localPath: String, displayName: String) {
    viewModelScope.launch {
      val uid = safeCurrentUid()
      val att = AttachmentEntity(
        id = UUID.randomUUID().toString(),
        userId = uid,
        displayName = displayName,
        mimeType = "image/png",
        localPath = localPath,
        sizeBytes = java.io.File(localPath).length(),
        isImage = true,
      )
      chatRepository.saveAttachment(att)
      pendingAttachmentsFlow.value = pendingAttachmentsFlow.value + att
    }
  }

  fun removePendingAttachment(id: String) {
    pendingAttachmentsFlow.value = pendingAttachmentsFlow.value.filterNot { it.id == id }
  }

  fun beginEditMessage(message: MessageEntity) {
    editingMessageIdFlow.value = message.id
    inputTextFlow.value = message.content
  }

  fun cancelEditMessage() {
    editingMessageIdFlow.value = null
    inputTextFlow.value = ""
  }

  fun sendMessage() {
    val prompt = inputTextFlow.value.trim()
    val attachments = pendingAttachmentsFlow.value
    if (prompt.isBlank() && attachments.isEmpty()) return
    if (isStreamingFlow.value) return

    val editingId = editingMessageIdFlow.value
    inputTextFlow.value = ""
    pendingAttachmentsFlow.value = emptyList()
    editingMessageIdFlow.value = null
    errorMessageFlow.value = null

    generationJob = viewModelScope.launch {
      val currentSettings = settings.value
      val convId = activeConversationId.value ?: run {
        val created = chatRepository.createConversation(
          title = prompt.take(42).ifBlank { "Attachment analysis" },
          activeModelId = manualModelId.value ?: currentSettings.defaultTextModelId,
        )
        activeConversationId.value = created.id
        created.id
      }

      val existingMessages = chatRepository.getMessages(convId)
      val historyForApi = if (editingId != null) {
        val target = existingMessages.firstOrNull { it.id == editingId }
        if (target != null) {
          chatRepository.deleteMessagesAfter(convId, target.createdAt)
          chatRepository.saveMessage(
            target.copy(
              content = prompt,
              isEdited = true,
              updatedAt = System.currentTimeMillis(),
            )
          )
          existingMessages.filter { it.createdAt < target.createdAt }
        } else {
          existingMessages
        }
      } else {
        val userMsg = MessageEntity(
          id = UUID.randomUUID().toString(),
          conversationId = convId,
          role = "USER",
          content = prompt,
          modelId = manualModelId.value ?: currentSettings.defaultTextModelId,
          providerName = "",
          attachmentIdsCsv = attachments.joinToString(",") { it.id },
        )
        chatRepository.saveMessage(userMsg)
        existingMessages
      }

      val resolvedAttachments = if (editingId != null) {
        val target = existingMessages.firstOrNull { it.id == editingId }
        if (target != null && target.attachmentIdsCsv.isNotBlank()) {
          chatRepository.getAttachmentsByIds(target.attachmentIdsCsv)
        } else {
          attachments
        }
      } else {
        attachments
      }

      runAssistantStream(
        conversationId = convId,
        history = historyForApi,
        prompt = prompt,
        attachments = resolvedAttachments,
        currentSettings = currentSettings,
      )
    }
  }

  fun regenerateLastResponse(assistantMessage: MessageEntity) {
    val convId = activeConversationId.value ?: return
    if (isStreamingFlow.value) return
    generationJob = viewModelScope.launch {
      val msgs = chatRepository.getMessages(convId)
      val priorUserMsg = msgs
        .filter { it.createdAt < assistantMessage.createdAt && it.role == "USER" }
        .lastOrNull() ?: return@launch

      chatRepository.deleteMessagesAfter(convId, priorUserMsg.createdAt)
      val attachments = chatRepository.getAttachmentsByIds(priorUserMsg.attachmentIdsCsv)
      val history = msgs.filter { it.createdAt < priorUserMsg.createdAt }

      runAssistantStream(
        conversationId = convId,
        history = history,
        prompt = priorUserMsg.content,
        attachments = attachments,
        currentSettings = settings.value,
      )
    }
  }

  fun stopGeneration() {
    val activeText = streamingTextFlow.value
    val convId = activeConversationId.value
    val modelName = streamingModelNameFlow.value
    generationJob?.cancel()
    generationJob = null
    if (isStreamingFlow.value && convId != null && activeText.isNotBlank()) {
      viewModelScope.launch {
        chatRepository.saveMessage(
          MessageEntity(
            id = UUID.randomUUID().toString(),
            conversationId = convId,
            role = "ASSISTANT",
            content = activeText,
            modelId = modelName,
            providerName = "",
            status = "STOPPED",
          )
        )
      }
    }
    isStreamingFlow.value = false
    streamingTextFlow.value = ""
  }

  private suspend fun runAssistantStream(
    conversationId: String,
    history: List<MessageEntity>,
    prompt: String,
    attachments: List<AttachmentEntity>,
    currentSettings: UserSettings,
  ) {
    isStreamingFlow.value = true
    streamingTextFlow.value = ""
    var resolvedModelId = manualModelId.value ?: NovaDatabase.DEFAULT_BALANCED_MODEL_ID
    var resolvedModelName = resolvedModelId
    var resolvedProviderName = ""
    var resolvedReason = ""

    try {
      aiRepository.streamChat(
        conversationHistory = history,
        userPrompt = prompt,
        attachments = attachments,
        settings = currentSettings,
        manualModelId = manualModelId.value,
      ).collect { event ->
        when (event) {
          is AiStreamEvent.RoutingResolved -> {
            resolvedModelId = event.decision.model.id
            resolvedModelName = event.decision.model.displayName
            resolvedProviderName = event.decision.provider.name
            resolvedReason = event.decision.reason
            streamingModelNameFlow.value = resolvedModelName
            routingReasonFlow.value = if (event.decision.autoRouted) {
              "${event.decision.model.displayName} • ${event.decision.reason}"
            } else {
              event.decision.model.displayName
            }
            chatRepository.updateConversationModel(conversationId, resolvedModelId)
          }
          is AiStreamEvent.Delta -> {
            streamingTextFlow.value += event.textChunk
          }
          is AiStreamEvent.Completed -> {
            chatRepository.saveMessage(
              MessageEntity(
                id = UUID.randomUUID().toString(),
                conversationId = conversationId,
                role = "ASSISTANT",
                content = event.fullText,
                modelId = resolvedModelName,
                providerName = resolvedProviderName,
                routingReason = resolvedReason,
                status = if (event.isPlaceholder) "PLACEHOLDER" else "COMPLETE",
              )
            )
            isStreamingFlow.value = false
            streamingTextFlow.value = ""
          }
          is AiStreamEvent.Failed -> {
            errorMessageFlow.value = event.message
            chatRepository.saveMessage(
              MessageEntity(
                id = UUID.randomUUID().toString(),
                conversationId = conversationId,
                role = "ASSISTANT",
                content = event.message,
                modelId = resolvedModelName,
                providerName = resolvedProviderName,
                status = "ERROR",
              )
            )
            isStreamingFlow.value = false
            streamingTextFlow.value = ""
          }
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      isStreamingFlow.value = false
      streamingTextFlow.value = ""
      errorMessageFlow.value = e.localizedMessage ?: "Request failed."
    }
  }

  companion object {
    fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
      @Suppress("UNCHECKED_CAST")
      override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return ChatViewModel(
          chatRepository = container.chatRepository,
          providerRepository = container.providerRepository,
          aiRepository = container.aiRepository,
          attachmentManager = container.attachmentManager,
          settingsStore = container.settingsStore,
        ) as T
      }
    }
  }
}
