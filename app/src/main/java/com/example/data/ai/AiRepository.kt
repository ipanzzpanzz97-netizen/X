package com.example.data.ai

import com.example.data.local.AiProviderEntity
import com.example.data.local.AttachmentEntity
import com.example.data.local.AspectRatioOption
import com.example.data.local.ImageQualityOption
import com.example.data.local.MessageEntity
import com.example.data.local.ModelConfigEntity
import com.example.data.local.UserSettings
import kotlinx.coroutines.flow.Flow

sealed interface AiStreamEvent {
  data class RoutingResolved(val decision: RoutingDecision) : AiStreamEvent
  data class Delta(val textChunk: String) : AiStreamEvent
  data class Completed(
    val fullText: String,
    val isPlaceholder: Boolean,
    val latencyMs: Long,
  ) : AiStreamEvent

  data class Failed(val message: String) : AiStreamEvent
}

data class ImageGenerationOutput(
  val localImagePath: String?,
  val modelUsed: String,
  val providerName: String,
  val isPlaceholder: Boolean,
  val noticeMessage: String? = null,
)

interface AiRepository {
  fun streamChat(
    conversationHistory: List<MessageEntity>,
    userPrompt: String,
    attachments: List<AttachmentEntity>,
    settings: UserSettings,
    manualModelId: String?,
  ): Flow<AiStreamEvent>

  suspend fun generateOrEditImage(
    prompt: String,
    referenceImagePath: String?,
    aspectRatio: AspectRatioOption,
    quality: ImageQualityOption,
    modelId: String?,
  ): Result<ImageGenerationOutput>

  suspend fun testProviderConnection(
    provider: AiProviderEntity,
    model: ModelConfigEntity,
  ): Result<String>
}
