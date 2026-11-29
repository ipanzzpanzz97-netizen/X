package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.example.data.local.AspectRatioOption
import com.example.data.local.AttachmentEntity
import com.example.data.local.AttachmentManager
import com.example.data.local.ImageQualityOption
import com.example.data.local.MessageEntity
import com.example.data.local.UserSettings
import com.example.ui.screens.auth.isFirebaseInitialized
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File

private const val TAG = "FirebaseAiLogicEngine"

class FirebaseAiLogicEngine(
  private val context: Context,
  private val attachmentManager: AttachmentManager,
) {

  fun streamChat(
    decision: RoutingDecision,
    history: List<MessageEntity>,
    userPrompt: String,
    attachments: List<AttachmentEntity>,
    settings: UserSettings,
  ): Flow<AiStreamEvent> = flow {
    if (!isFirebaseInitialized(context)) {
      emit(
        AiStreamEvent.Failed(
          "Firebase is not configured in this APK build (google-services.json missing). Add GOOGLE_SERVICES_JSON in GitHub Secrets or add a custom API provider in Settings."
        )
      )
      return@flow
    }
    val startMs = System.currentTimeMillis()
    val modelConfig = decision.model
    val systemPrompt = PromptPersonality.buildSystemPrompt(
      responseMode = settings.responseMode,
      communicationStyle = settings.communicationStyle,
      uiLanguage = settings.language,
      userPrompt = userPrompt,
    )

    val config = generationConfig {
      temperature = modelConfig.temperature
      maxOutputTokens = modelConfig.maxOutputTokens.coerceIn(256, 32768)
    }

    val model by lazy {
      Firebase.ai.generativeModel(
        modelName = modelConfig.modelIdentifier,
        generationConfig = config,
        systemInstruction = content { text(systemPrompt) },
      )
    }

    val sdkHistory: List<Content> = history.takeLast(16)
      .filter { it.status != "ERROR" && it.content.isNotBlank() }
      .map { msg ->
        content(if (msg.role == "USER") "user" else "model") {
          text(msg.content)
        }
      }

    val imageAttachments = attachments.filter { it.isImage }
    val docAttachments = attachments.filter { !it.isImage }
    val docContext = if (docAttachments.isNotEmpty()) {
      buildString {
        appendLine("\n\n[Attached Documents]")
        docAttachments.forEach { doc ->
          appendLine("--- ${doc.displayName} ---")
          if (doc.extractedText.isNotBlank()) {
            appendLine(doc.extractedText.take(12000))
          }
        }
      }
    } else {
      ""
    }

    val bitmaps = mutableListOf<Bitmap>()
    for (imgAtt in imageAttachments) {
      decodeScaledBitmap(imgAtt.localPath, 1536)?.let { bitmaps.add(it) }
    }

    val userContent = content("user") {
      bitmaps.forEach { bmp -> image(bmp) }
      val combinedText = (userPrompt + docContext).trim()
      if (combinedText.isNotBlank()) {
        text(combinedText)
      } else if (bitmaps.isNotEmpty()) {
        text("Analyze the attached image(s).")
      }
    }

    val accumulated = StringBuilder()
    try {
      withTimeout(60_000L) {
        val chat = model.startChat(history = sdkHistory)
        chat.sendMessageStream(userContent).collect { chunk ->
          val chunkText = chunk.text.orEmpty()
          if (chunkText.isNotEmpty()) {
            accumulated.append(chunkText)
            emit(AiStreamEvent.Delta(chunkText))
          }
        }
      }

      if (accumulated.isNotBlank()) {
        emit(
          AiStreamEvent.Completed(
            fullText = accumulated.toString(),
            isPlaceholder = false,
            latencyMs = System.currentTimeMillis() - startMs,
          )
        )
      } else {
        emit(AiStreamEvent.Failed("Model returned an empty response."))
      }
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Gemini streaming timed out", e)
      emit(AiStreamEvent.Failed("Generation timed out after 60 seconds. Please try again."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Firebase AI generation failed", e)
      emit(AiStreamEvent.Failed(e.localizedMessage ?: "Firebase AI generation failed."))
    } finally {
      bitmaps.forEach { it.recycle() }
    }
  }.flowOn(Dispatchers.IO)

  suspend fun generateOrEditImage(
    decision: RoutingDecision,
    prompt: String,
    referenceImagePath: String?,
    aspectRatio: AspectRatioOption,
    quality: ImageQualityOption,
  ): Result<ImageGenerationOutput> = withContext(Dispatchers.IO) {
    if (!isFirebaseInitialized(context)) {
      return@withContext Result.failure(
        IllegalStateException(
          "Firebase is not configured in this APK build (google-services.json missing). Add GOOGLE_SERVICES_JSON in GitHub Secrets or add a custom image provider in Settings."
        )
      )
    }
    var inputBitmap: Bitmap? = null
    try {
      val imageConfigBuilder = ImageConfig.builder()
        .setAspectRatio(mapAspectRatio(aspectRatio))
        .setImageSize(
          if (quality == ImageQualityOption.HIGH) ImageSize.SIZE_2K else ImageSize.SIZE_1K
        )

      val config = generationConfig {
        responseModalities = listOf(ResponseModality.IMAGE)
        imageConfig = imageConfigBuilder.build()
      }

      val model by lazy {
        Firebase.ai.generativeModel(
          modelName = decision.model.modelIdentifier,
          generationConfig = config,
        )
      }

      if (!referenceImagePath.isNullOrBlank()) {
        inputBitmap = decodeScaledBitmap(referenceImagePath, 1536)
          ?: return@withContext Result.failure(IllegalStateException("Unable to load reference image."))
      }

      val outputBitmap = withTimeout(60_000L) {
        val response = if (inputBitmap != null) {
          model.generateContent(
            content {
              image(inputBitmap)
              text(
                "Edit this image precisely as instructed, preserving original subject and composition unless asked otherwise: $prompt"
              )
            }
          )
        } else {
          model.generateContent(prompt)
        }

        response.candidates.firstOrNull()
          ?.content?.parts?.filterIsInstance<ImagePart>()
          ?.firstOrNull()?.image
      }

      if (outputBitmap == null) {
        return@withContext Result.failure(
          IllegalStateException("No image was returned by ${decision.model.displayName}.")
        )
      }

      val savedPath = attachmentManager.saveGalleryBitmap(
        outputBitmap,
        prefix = if (inputBitmap != null) "edit" else "gen",
      )
      Result.success(
        ImageGenerationOutput(
          localImagePath = savedPath,
          modelUsed = decision.model.displayName,
          providerName = decision.provider.name,
          isPlaceholder = false,
        )
      )
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Image generation timed out", e)
      Result.failure(IllegalStateException("Image generation timed out after 60 seconds."))
    } catch (e: QuotaExceededException) {
      Log.e(TAG, "Image generation quota exceeded", e)
      Result.failure(IllegalStateException("Rate limit or quota exceeded. Please try again later."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Firebase AI image generation failed", e)
      Result.failure(IllegalStateException(e.localizedMessage ?: "Image generation failed."))
    } finally {
      inputBitmap?.recycle()
    }
  }

  private fun mapAspectRatio(option: AspectRatioOption): AspectRatio = when (option) {
    AspectRatioOption.RATIO_1_1 -> AspectRatio.SQUARE_1x1
    AspectRatioOption.RATIO_16_9 -> AspectRatio.LANDSCAPE_16x9
    AspectRatioOption.RATIO_9_16 -> AspectRatio.PORTRAIT_9x16
    AspectRatioOption.RATIO_4_3 -> AspectRatio.LANDSCAPE_4x3
    AspectRatioOption.RATIO_3_4 -> AspectRatio.PORTRAIT_3x4
  }

  private fun decodeScaledBitmap(path: String, maxDim: Int): Bitmap? {
    val file = File(path)
    if (!file.exists()) return null
    val original = BitmapFactory.decodeFile(file.absolutePath) ?: return null
    val w = original.width
    val h = original.height
    if (w <= maxDim && h <= maxDim) return original
    val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
    val scaled = Bitmap.createScaledBitmap(
      original,
      (w * ratio).toInt().coerceAtLeast(1),
      (h * ratio).toInt().coerceAtLeast(1),
      true,
    )
    if (scaled !== original) original.recycle()
    return scaled
  }
}
