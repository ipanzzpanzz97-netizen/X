package com.example.data.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.AiProviderEntity
import com.example.data.local.AttachmentEntity
import com.example.data.local.AspectRatioOption
import com.example.data.local.ImageQualityOption
import com.example.data.local.MessageEntity
import com.example.data.local.ModelConfigEntity
import com.example.data.local.NovaDao
import com.example.data.local.NovaDatabase
import com.example.data.local.UsageRecordEntity
import com.example.data.local.UserSettings
import com.example.data.remote.FirestoreSyncRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import java.util.UUID

class NovaAiRepository(
  private val context: Context,
  private val dao: NovaDao,
  private val router: SmartModelRouter,
  private val firebaseAiLogicEngine: FirebaseAiLogicEngine,
  private val openAiCompatibleEngine: OpenAiCompatibleEngine,
  private val firestoreSyncRepository: FirestoreSyncRepository? = null,
) : AiRepository {

  private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val recentRequestTimestamps = ArrayDeque<Long>()

  @Synchronized
  private fun checkRateLimit(): Boolean {
    val now = System.currentTimeMillis()
    while (recentRequestTimestamps.isNotEmpty() && now - recentRequestTimestamps.first() > 60_000L) {
      recentRequestTimestamps.removeFirst()
    }
    if (recentRequestTimestamps.size >= 20) return false
    recentRequestTimestamps.addLast(now)
    return true
  }

  private fun isNetworkAvailable(): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
  }

  private fun currentAuthUidOrNull(): String? = try {
    Firebase.auth.currentUser?.uid
  } catch (_: Exception) {
    null
  }

  private suspend fun resolveUserId(): String {
    return currentAuthUidOrNull() ?: dao.getUser()?.id ?: "local_admin"
  }

  private suspend fun recordUsage(record: UsageRecordEntity) {
    dao.insertUsageRecord(record)
    if (currentAuthUidOrNull() != null) {
      syncScope.launch {
        firestoreSyncRepository?.syncUsageRecord(record)
      }
    }
  }

  override fun streamChat(
    conversationHistory: List<MessageEntity>,
    userPrompt: String,
    attachments: List<AttachmentEntity>,
    settings: UserSettings,
    manualModelId: String?,
  ): Flow<AiStreamEvent> = channelFlow {
    if (userPrompt.isBlank() && attachments.isEmpty()) {
      send(AiStreamEvent.Failed("Please enter a message or attach an image or file."))
      return@channelFlow
    }

    if (!checkRateLimit()) {
      send(AiStreamEvent.Failed("Rate limit reached (20 requests/min). Please wait a moment."))
      return@channelFlow
    }

    NovaDatabase.ensureSeeded(dao)
    val providers = dao.getProviders()
    val models = dao.getEnabledModels()
    val preferred = manualModelId ?: settings.defaultTextModelId
    val decision = router.selectForChat(
      prompt = userPrompt,
      attachments = attachments,
      smartRoutingEnabled = settings.smartRoutingEnabled && manualModelId == null,
      preferredModelId = preferred,
      models = models,
      providers = providers,
    )

    send(AiStreamEvent.RoutingResolved(decision))

    val taskType = if (attachments.any { it.isImage }) "VISION" else "CHAT"
    val startMs = System.currentTimeMillis()
    val userId = resolveUserId()

    if (!isNetworkAvailable()) {
      val offlineMsg = "No internet connection available for '${decision.provider.name}'."
      recordUsage(
        UsageRecordEntity(
          id = UUID.randomUUID().toString(),
          userId = userId,
          providerName = decision.provider.name,
          modelId = decision.model.modelIdentifier,
          taskType = taskType,
          promptChars = userPrompt.length,
          responseChars = 0,
          latencyMs = 0,
          succeeded = false,
          errorMessage = offlineMsg,
        )
      )
      send(AiStreamEvent.Failed(offlineMsg))
      return@channelFlow
    }

    val engineFlow = if (decision.provider.format == "BUILT_IN_GEMINI") {
      firebaseAiLogicEngine.streamChat(
        decision = decision,
        history = conversationHistory,
        userPrompt = userPrompt,
        attachments = attachments,
        settings = settings,
      )
    } else {
      openAiCompatibleEngine.streamChat(
        decision = decision,
        history = conversationHistory,
        userPrompt = userPrompt,
        attachments = attachments,
        settings = settings,
      )
    }

    try {
      engineFlow.collect { event ->
        send(event)
        when (event) {
          is AiStreamEvent.Completed -> {
            recordUsage(
              UsageRecordEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                providerName = decision.provider.name,
                modelId = decision.model.modelIdentifier,
                taskType = taskType,
                promptChars = userPrompt.length,
                responseChars = event.fullText.length,
                latencyMs = event.latencyMs,
                succeeded = true,
              )
            )
          }
          is AiStreamEvent.Failed -> {
            recordUsage(
              UsageRecordEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                providerName = decision.provider.name,
                modelId = decision.model.modelIdentifier,
                taskType = taskType,
                promptChars = userPrompt.length,
                responseChars = 0,
                latencyMs = System.currentTimeMillis() - startMs,
                succeeded = false,
                errorMessage = event.message,
              )
            )
          }
          else -> Unit
        }
      }
    } catch (e: CancellationException) {
      throw e
    }
  }

  override suspend fun generateOrEditImage(
    prompt: String,
    referenceImagePath: String?,
    aspectRatio: AspectRatioOption,
    quality: ImageQualityOption,
    modelId: String?,
  ): Result<ImageGenerationOutput> {
    if (prompt.isBlank()) {
      return Result.failure(IllegalArgumentException("Please enter an image prompt."))
    }
    if (!checkRateLimit()) {
      return Result.failure(IllegalStateException("Rate limit reached. Please wait a moment."))
    }
    if (!isNetworkAvailable()) {
      return Result.failure(IllegalStateException("No internet connection available."))
    }

    NovaDatabase.ensureSeeded(dao)
    val providers = dao.getProviders()
    val models = dao.getEnabledModels()
    val decision = router.selectForImage(
      preferredModelId = modelId ?: NovaDatabase.DEFAULT_IMAGE_MODEL_ID,
      models = models,
      providers = providers,
    )
    val userId = resolveUserId()
    val taskType = if (!referenceImagePath.isNullOrBlank()) "IMAGE_EDIT" else "IMAGE_GEN"
    val startMs = System.currentTimeMillis()

    val result = if (decision.provider.format == "BUILT_IN_GEMINI") {
      firebaseAiLogicEngine.generateOrEditImage(
        decision = decision,
        prompt = prompt,
        referenceImagePath = referenceImagePath,
        aspectRatio = aspectRatio,
        quality = quality,
      )
    } else {
      val effectivePrompt = if (!referenceImagePath.isNullOrBlank()) {
        "Edit instruction preserving original subject and composition: $prompt"
      } else {
        prompt
      }
      openAiCompatibleEngine.generateImage(
        decision = decision,
        prompt = effectivePrompt,
        aspectRatio = aspectRatio,
        quality = quality,
      )
    }

    recordUsage(
      UsageRecordEntity(
        id = UUID.randomUUID().toString(),
        userId = userId,
        providerName = decision.provider.name,
        modelId = decision.model.modelIdentifier,
        taskType = taskType,
        promptChars = prompt.length,
        responseChars = if (result.isSuccess) 1 else 0,
        latencyMs = System.currentTimeMillis() - startMs,
        succeeded = result.isSuccess,
        errorMessage = result.exceptionOrNull()?.localizedMessage.orEmpty(),
      )
    )
    return result
  }

  override suspend fun testProviderConnection(
    provider: AiProviderEntity,
    model: ModelConfigEntity,
  ): Result<String> {
    if (!isNetworkAvailable()) {
      return Result.failure(IllegalStateException("No internet connection."))
    }
    if (provider.format == "BUILT_IN_GEMINI") {
      return Result.success("Firebase AI Logic (${model.displayName}) ready.")
    }
    return openAiCompatibleEngine.testConnection(provider, model)
  }
}
