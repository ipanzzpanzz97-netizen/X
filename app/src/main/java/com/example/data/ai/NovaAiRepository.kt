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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import java.util.UUID

class NovaAiRepository(
  private val context: Context,
  private val dao: NovaDao,
  private val router: SmartModelRouter,
  private val placeholderGeminiEngine: PlaceholderGeminiEngine,
  private val openAiCompatibleEngine: OpenAiCompatibleEngine,
) : AiRepository {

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

  override fun streamChat(
    conversationHistory: List<MessageEntity>,
    userPrompt: String,
    attachments: List<AttachmentEntity>,
    settings: UserSettings,
    manualModelId: String?,
  ): Flow<AiStreamEvent> = channelFlow {
    if (userPrompt.isBlank() && attachments.isEmpty()) {
      send(AiStreamEvent.Failed("Please enter a message or attach a file."))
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
    val userId = dao.getUser()?.id ?: "local_admin"

    if (decision.provider.format == "BUILT_IN_GEMINI") {
      try {
        placeholderGeminiEngine.streamSampleResponse(
          decision = decision,
          userPrompt = userPrompt,
          attachments = attachments,
          settings = settings,
        ).collect { event ->
          send(event)
          if (event is AiStreamEvent.Completed) {
            dao.insertUsageRecord(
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
        }
      } catch (e: CancellationException) {
        throw e
      }
      return@channelFlow
    }

    if (!isNetworkAvailable()) {
      val offlineMsg = "No internet connection available for '${decision.provider.name}'."
      dao.insertUsageRecord(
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

    try {
      openAiCompatibleEngine.streamChat(
        decision = decision,
        history = conversationHistory,
        userPrompt = userPrompt,
        attachments = attachments,
        settings = settings,
      ).collect { event ->
        send(event)
        when (event) {
          is AiStreamEvent.Completed -> {
            dao.insertUsageRecord(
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
            dao.insertUsageRecord(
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

    NovaDatabase.ensureSeeded(dao)
    val providers = dao.getProviders()
    val models = dao.getEnabledModels()
    val decision = router.selectForImage(
      preferredModelId = modelId ?: NovaDatabase.DEFAULT_IMAGE_MODEL_ID,
      models = models,
      providers = providers,
    )
    val userId = dao.getUser()?.id ?: "local_admin"
    val taskType = if (referenceImagePath != null) "IMAGE_EDIT" else "IMAGE_GEN"
    val startMs = System.currentTimeMillis()

    if (decision.provider.format == "BUILT_IN_GEMINI") {
      dao.insertUsageRecord(
        UsageRecordEntity(
          id = UUID.randomUUID().toString(),
          userId = userId,
          providerName = decision.provider.name,
          modelId = decision.model.modelIdentifier,
          taskType = taskType,
          promptChars = prompt.length,
          responseChars = 0,
          latencyMs = 0,
          succeeded = false,
          errorMessage = "Firebase required for built-in Gemini image generation",
        )
      )
      // Never fake a generated image when Firebase is not enabled
      return Result.success(
        ImageGenerationOutput(
          localImagePath = null,
          modelUsed = decision.model.displayName,
          providerName = decision.provider.name,
          isPlaceholder = true,
          noticeMessage = "Built-in Gemini image generation requires Firebase to be enabled. You can also configure an OpenAI-compatible image provider in Settings.",
        )
      )
    }

    if (!isNetworkAvailable()) {
      return Result.failure(IllegalStateException("No internet connection available."))
    }

    val effectivePrompt = if (!referenceImagePath.isNullOrBlank()) {
      "Edit instruction preserving original subject and composition: $prompt"
    } else {
      prompt
    }

    val result = openAiCompatibleEngine.generateImage(
      decision = decision,
      prompt = effectivePrompt,
      aspectRatio = aspectRatio,
      quality = quality,
    )

    dao.insertUsageRecord(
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
    if (provider.format == "BUILT_IN_GEMINI") {
      return Result.failure(
        IllegalStateException("Built-in Gemini requires Firebase AI Logic to be enabled.")
      )
    }
    if (!isNetworkAvailable()) {
      return Result.failure(IllegalStateException("No internet connection."))
    }
    return openAiCompatibleEngine.testConnection(provider, model)
  }
}
