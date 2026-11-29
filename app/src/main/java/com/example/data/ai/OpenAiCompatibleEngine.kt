package com.example.data.ai

import android.util.Base64
import com.example.data.local.AiProviderEntity
import com.example.data.local.AttachmentEntity
import com.example.data.local.AttachmentManager
import com.example.data.local.AspectRatioOption
import com.example.data.local.ImageQualityOption
import com.example.data.local.MessageEntity
import com.example.data.local.ModelConfigEntity
import com.example.data.local.SecureKeyStore
import com.example.data.local.UserSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Real OpenAI-compatible REST + SSE streaming engine for user-configured custom providers
 * (e.g. OpenAI, OpenRouter, Groq, Ollama, LM Studio). Never used for hardcoded keys or Gemini.
 */
class OpenAiCompatibleEngine(
  private val keyStore: SecureKeyStore,
  private val attachmentManager: AttachmentManager,
) {
  private val client: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(25, TimeUnit.SECONDS)
    .readTimeout(90, TimeUnit.SECONDS)
    .writeTimeout(60, TimeUnit.SECONDS)
    .build()

  fun streamChat(
    decision: RoutingDecision,
    history: List<MessageEntity>,
    userPrompt: String,
    attachments: List<AttachmentEntity>,
    settings: UserSettings,
  ): Flow<AiStreamEvent> = flow {
    val startMs = System.currentTimeMillis()
    val provider = decision.provider
    val model = decision.model
    val apiKey = keyStore.getApiKey(provider.id).orEmpty()
    val baseUrl = provider.endpointUrl.trim().trimEnd('/')

    if (baseUrl.isBlank()) {
      emit(AiStreamEvent.Failed("Provider '${provider.name}' is missing an API endpoint URL."))
      return@flow
    }

    val messagesArray = JSONArray().apply {
      put(
        JSONObject().apply {
          put("role", "system")
          put(
            "content",
            PromptPersonality.buildSystemPrompt(
              responseMode = settings.responseMode,
              communicationStyle = settings.communicationStyle,
              uiLanguage = settings.language,
              userPrompt = userPrompt,
            )
          )
        }
      )

      // Include up to last 16 messages for long conversation context window discipline
      history.takeLast(16).forEach { msg ->
        if (msg.status != "ERROR" && msg.content.isNotBlank()) {
          put(
            JSONObject().apply {
              put("role", if (msg.role == "USER") "user" else "assistant")
              put("content", msg.content)
            }
          )
        }
      }

      // Build current user turn (multimodal if images are attached and model supports vision)
      val imageAttachments = attachments.filter { it.isImage }
      val docAttachments = attachments.filter { !it.isImage }

      val docContext = if (docAttachments.isNotEmpty()) {
        buildString {
          appendLine("\n\n[Attached Documents]")
          docAttachments.forEach { doc ->
            appendLine("--- ${doc.displayName} ---")
            if (doc.extractedText.isNotBlank()) {
              appendLine(doc.extractedText.take(6000))
            }
          }
        }
      } else {
        ""
      }

      val combinedText = (userPrompt + docContext).trim()

      if (imageAttachments.isNotEmpty() && model.supportsImageInput) {
        val parts = JSONArray().apply {
          put(
            JSONObject().apply {
              put("type", "text")
              put("text", combinedText.ifBlank { "Analyze the attached image(s)." })
            }
          )
          for (img in imageAttachments) {
            val base64 = attachmentManager.encodeImageBase64(img.localPath)
            if (base64 != null) {
              put(
                JSONObject().apply {
                  put("type", "image_url")
                  put(
                    "image_url",
                    JSONObject().apply {
                      put("url", "data:image/jpeg;base64,$base64")
                    }
                  )
                }
              )
            }
          }
        }
        put(
          JSONObject().apply {
            put("role", "user")
            put("content", parts)
          }
        )
      } else {
        put(
          JSONObject().apply {
            put("role", "user")
            put("content", combinedText)
          }
        )
      }
    }

    val bodyJson = JSONObject().apply {
      put("model", model.modelIdentifier)
      put("messages", messagesArray)
      put("max_tokens", model.maxOutputTokens.coerceIn(128, 32768))
      put("temperature", model.temperature.toDouble())
      put("stream", model.supportsStreaming)
    }

    val endpoint = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"
    val requestBuilder = Request.Builder()
      .url(endpoint)
      .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
      .header("Content-Type", "application/json")
    if (apiKey.isNotBlank()) {
      requestBuilder.header("Authorization", "Bearer $apiKey")
    }

    var attempt = 0
    var lastError: String? = null
    while (attempt < 2) {
      attempt++
      try {
        client.newCall(requestBuilder.build()).execute().use { response ->
          if (!response.isSuccessful) {
            val errBody = response.body?.string().orEmpty()
            val readableErr = parseErrorMessage(response.code, errBody)
            if ((response.code == 429 || response.code >= 500) && attempt < 2) {
              lastError = readableErr
              delay(900L)
              return@use
            }
            emit(AiStreamEvent.Failed(readableErr))
            return@flow
          }

          val responseBody = response.body ?: run {
            emit(AiStreamEvent.Failed("Empty response body from provider."))
            return@flow
          }

          val contentType = response.header("Content-Type").orEmpty()
          val useSse = model.supportsStreaming && !contentType.contains("application/json", ignoreCase = true)

          if (useSse) {
            val fullText = StringBuilder()
            val rawLines = StringBuilder()
            BufferedReader(InputStreamReader(responseBody.byteStream())).use { reader ->
              var line: String?
              while (reader.readLine().also { line = it } != null) {
                val trimmed = line?.trim().orEmpty()
                if (trimmed.isEmpty()) continue
                if (!trimmed.startsWith("data:")) {
                  if (fullText.isEmpty()) {
                    rawLines.append(trimmed)
                  }
                  continue
                }
                val payload = trimmed.removePrefix("data:").trim()
                if (payload == "[DONE]") break
                if (payload.isEmpty()) continue
                val chunk = extractDeltaFromSse(payload)
                if (chunk.isNotEmpty()) {
                  fullText.append(chunk)
                  emit(AiStreamEvent.Delta(chunk))
                }
              }
            }
            if (fullText.isBlank() && rawLines.isNotBlank()) {
              val fallbackText = extractMessageContent(rawLines.toString())
              if (fallbackText.isNotBlank()) {
                fullText.append(fallbackText)
                emit(AiStreamEvent.Delta(fallbackText))
              }
            }
            if (fullText.isBlank()) {
              emit(AiStreamEvent.Failed("Provider returned an empty stream."))
            } else {
              emit(
                AiStreamEvent.Completed(
                  fullText = fullText.toString(),
                  isPlaceholder = false,
                  latencyMs = System.currentTimeMillis() - startMs,
                )
              )
            }
            return@flow
          } else {
            val raw = responseBody.string()
            val text = extractMessageContent(raw)
            if (text.isBlank()) {
              emit(AiStreamEvent.Failed("Provider returned an empty message."))
            } else {
              emit(AiStreamEvent.Delta(text))
              emit(
                AiStreamEvent.Completed(
                  fullText = text,
                  isPlaceholder = false,
                  latencyMs = System.currentTimeMillis() - startMs,
                )
              )
            }
            return@flow
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        lastError = e.localizedMessage ?: "Network request failed."
        if (attempt >= 2) {
          emit(AiStreamEvent.Failed(lastError ?: "Request failed."))
          return@flow
        }
        delay(800L)
      }
    }

    if (lastError != null) {
      emit(AiStreamEvent.Failed(lastError!!))
    }
  }.flowOn(Dispatchers.IO)

  suspend fun generateImage(
    decision: RoutingDecision,
    prompt: String,
    aspectRatio: AspectRatioOption,
    quality: ImageQualityOption,
  ): Result<ImageGenerationOutput> = withContext(Dispatchers.IO) {
    try {
      val provider = decision.provider
      val model = decision.model
      val apiKey = keyStore.getApiKey(provider.id).orEmpty()
      val baseUrl = provider.endpointUrl.trim().trimEnd('/')
      if (baseUrl.isBlank()) {
        return@withContext Result.failure(IllegalStateException("Provider endpoint URL is empty."))
      }

      val payload = JSONObject().apply {
        put("model", model.modelIdentifier)
        put("prompt", prompt)
        put("n", 1)
        put("size", aspectRatio.sizeForOpenAi)
        put("quality", if (quality == ImageQualityOption.HIGH) "hd" else "standard")
        put("response_format", "b64_json")
      }

      val endpoint = if (baseUrl.endsWith("/images/generations")) baseUrl else "$baseUrl/images/generations"
      val requestBuilder = Request.Builder()
        .url(endpoint)
        .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
        .header("Content-Type", "application/json")
      if (apiKey.isNotBlank()) {
        requestBuilder.header("Authorization", "Bearer $apiKey")
      }

      client.newCall(requestBuilder.build()).execute().use { response ->
        val raw = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          return@withContext Result.failure(IllegalStateException(parseErrorMessage(response.code, raw)))
        }
        val json = JSONObject(raw)
        val first = json.optJSONArray("data")?.optJSONObject(0)
          ?: return@withContext Result.failure(IllegalStateException("Image response missing data."))

        val b64 = first.optString("b64_json")
        val path = if (b64.isNotBlank()) {
          val bytes = Base64.decode(b64, Base64.DEFAULT)
          attachmentManager.saveGalleryBytes(bytes, "gen")
        } else {
          val url = first.optString("url")
          if (url.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Image response contained neither b64_json nor url."))
          }
          val dlReq = Request.Builder().url(url).get().build()
          client.newCall(dlReq).execute().use { dlResp ->
            val imgBytes = dlResp.body?.bytes()
              ?: return@withContext Result.failure(IllegalStateException("Failed to download generated image."))
            attachmentManager.saveGalleryBytes(imgBytes, "gen")
          }
        }

        Result.success(
          ImageGenerationOutput(
            localImagePath = path,
            modelUsed = model.displayName,
            providerName = provider.name,
            isPlaceholder = false,
          )
        )
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun testConnection(provider: AiProviderEntity, model: ModelConfigEntity): Result<String> =
    withContext(Dispatchers.IO) {
      try {
        val baseUrl = provider.endpointUrl.trim().trimEnd('/')
        if (baseUrl.isBlank()) return@withContext Result.failure(IllegalArgumentException("Endpoint URL is blank."))
        val apiKey = keyStore.getApiKey(provider.id).orEmpty()
        val bodyJson = JSONObject().apply {
          put("model", model.modelIdentifier)
          put(
            "messages",
            JSONArray().put(
              JSONObject().apply {
                put("role", "user")
                put("content", "Reply with OK.")
              }
            )
          )
          put("max_tokens", 10)
          put("stream", false)
        }
        val endpoint = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"
        val reqBuilder = Request.Builder()
          .url(endpoint)
          .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
          .header("Content-Type", "application/json")
        if (apiKey.isNotBlank()) reqBuilder.header("Authorization", "Bearer $apiKey")

        client.newCall(reqBuilder.build()).execute().use { resp ->
          val body = resp.body?.string().orEmpty()
          if (resp.isSuccessful) {
            Result.success("Connected (${resp.code}) — ${model.modelIdentifier}")
          } else {
            Result.failure(IllegalStateException(parseErrorMessage(resp.code, body)))
          }
        }
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  private fun extractDeltaFromSse(jsonStr: String): String {
    return try {
      val json = JSONObject(jsonStr)
      val choice = json.optJSONArray("choices")?.optJSONObject(0) ?: return ""
      val delta = choice.optJSONObject("delta") ?: return ""
      delta.optString("content", "")
    } catch (_: Exception) {
      ""
    }
  }

  private fun extractMessageContent(jsonStr: String): String {
    return try {
      val json = JSONObject(jsonStr)
      val choice = json.optJSONArray("choices")?.optJSONObject(0) ?: return ""
      choice.optJSONObject("message")?.optString("content", "").orEmpty()
    } catch (_: Exception) {
      ""
    }
  }

  private fun parseErrorMessage(code: Int, rawBody: String): String {
    return try {
      val json = JSONObject(rawBody)
      val msg = json.optJSONObject("error")?.optString("message")
        ?: json.optString("message")
      if (!msg.isNullOrBlank()) "HTTP $code: $msg" else "HTTP $code request failed."
    } catch (_: Exception) {
      "HTTP $code request failed."
    }
  }

  companion object {
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
  }
}
