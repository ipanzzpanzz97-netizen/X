package com.example

import com.example.data.ai.PromptPersonality
import com.example.data.ai.SmartModelRouter
import com.example.data.local.AiProviderEntity
import com.example.data.local.AttachmentEntity
import com.example.data.local.CommunicationStyle
import com.example.data.local.ModelConfigEntity
import com.example.data.local.ResponseMode
import com.example.ui.i18n.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NovaRouterAndPersonalityTest {

  private val provider = AiProviderEntity(
    id = "provider_custom_1",
    name = "Custom OpenAI",
    format = "OPENAI_COMPATIBLE",
    endpointUrl = "https://api.openai.com/v1",
    hasApiKey = true,
    isEnabled = true,
    isBuiltIn = false,
  )

  private val fastModel = ModelConfigEntity(
    id = "custom-fast",
    providerId = provider.id,
    modelIdentifier = "gpt-4o-mini",
    displayName = "GPT-4o Mini",
    tier = "FAST",
    supportsImageInput = true,
    supportsImageGen = false,
  )

  private val balancedModel = ModelConfigEntity(
    id = "custom-balanced",
    providerId = provider.id,
    modelIdentifier = "gpt-4o",
    displayName = "GPT-4o",
    tier = "BALANCED",
    supportsImageInput = true,
    supportsImageGen = false,
  )

  private val reasoningModel = ModelConfigEntity(
    id = "custom-reasoning",
    providerId = provider.id,
    modelIdentifier = "o3-mini",
    displayName = "o3-mini",
    tier = "REASONING",
    supportsImageInput = true,
    supportsImageGen = false,
  )

  private val models = listOf(fastModel, balancedModel, reasoningModel)
  private val providers = listOf(provider)
  private val router = SmartModelRouter()

  @Test
  fun returnsNullWhenNoCustomAiConfigured() {
    val decision = router.selectForChat(
      prompt = "Hello",
      attachments = emptyList(),
      smartRoutingEnabled = true,
      preferredModelId = "",
      models = emptyList(),
      providers = emptyList(),
    )
    assertNull(decision)
  }

  @Test
  fun routesSimplePromptToFastCustomModel() {
    val decision = router.selectForChat(
      prompt = "What is the capital of Malaysia?",
      attachments = emptyList(),
      smartRoutingEnabled = true,
      preferredModelId = balancedModel.id,
      models = models,
      providers = providers,
    )
    assertNotNull(decision)
    assertTrue(decision!!.autoRouted)
    assertEquals(fastModel.id, decision.model.id)
  }

  @Test
  fun routesCodingPromptToReasoningCustomModel() {
    val decision = router.selectForChat(
      prompt = "Fix this Kotlin coroutine bug in my repository function",
      attachments = emptyList(),
      smartRoutingEnabled = true,
      preferredModelId = balancedModel.id,
      models = models,
      providers = providers,
    )
    assertNotNull(decision)
    assertTrue(decision!!.autoRouted)
    assertEquals(reasoningModel.id, decision.model.id)
  }

  @Test
  fun routesImageAttachmentToVisionCapableCustomModel() {
    val imageAtt = AttachmentEntity(
      id = "att1",
      userId = "u1",
      displayName = "screen.png",
      mimeType = "image/png",
      localPath = "/tmp/screen.png",
      sizeBytes = 1024,
      isImage = true,
    )
    val decision = router.selectForChat(
      prompt = "Describe this screenshot",
      attachments = listOf(imageAtt),
      smartRoutingEnabled = true,
      preferredModelId = fastModel.id,
      models = models,
      providers = providers,
    )
    assertNotNull(decision)
    assertTrue(decision!!.autoRouted)
    assertTrue(decision.model.supportsImageInput)
    assertEquals("Vision input detected", decision.reason)
  }

  @Test
  fun respectsManualSelectionWhenSmartRoutingDisabled() {
    val decision = router.selectForChat(
      prompt = "Fix this Kotlin bug",
      attachments = emptyList(),
      smartRoutingEnabled = false,
      preferredModelId = fastModel.id,
      models = models,
      providers = providers,
    )
    assertNotNull(decision)
    assertFalse(decision!!.autoRouted)
    assertEquals(fastModel.id, decision.model.id)
  }

  @Test
  fun selectsCustomModelEvenWhenImageGenToggleEnabled() {
    val customWithAllToggles = ModelConfigEntity(
      id = "custom-all",
      providerId = provider.id,
      modelIdentifier = "DeepSeek-V4-Flash-0731-UNCENSORED",
      displayName = "DeepSeek-V4-Flash-0731-UNCENSORED",
      tier = "BALANCED",
      supportsStreaming = true,
      supportsImageInput = true,
      supportsImageGen = true,
      isEnabled = true,
    )
    val decision = router.selectForChat(
      prompt = "Hi",
      attachments = emptyList(),
      smartRoutingEnabled = false,
      preferredModelId = "",
      models = listOf(customWithAllToggles),
      providers = providers,
    )
    assertNotNull(decision)
    assertEquals(customWithAllToggles.id, decision!!.model.id)
  }

  @Test
  fun promptPersonalityDetectsMalayBrevityOverride() {
    assertTrue(PromptPersonality.isBrevityRequested("Tolong jawab terus dengan ringkas"))
    val sys = PromptPersonality.buildSystemPrompt(
      responseMode = ResponseMode.DEEP,
      communicationStyle = CommunicationStyle.NATURAL,
      uiLanguage = AppLanguage.MS,
      userPrompt = "Terangkan secara ringkas",
    )
    assertTrue(sys.contains("BREVITY OVERRIDE"))
  }
}
