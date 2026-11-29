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
import org.junit.Assert.assertTrue
import org.junit.Test

class NovaRouterAndPersonalityTest {

  private val provider = AiProviderEntity(
    id = "provider_gemini_builtin",
    name = "Google Gemini",
    format = "BUILT_IN_GEMINI",
    endpointUrl = "firebase://ai-logic",
    isEnabled = true,
    isBuiltIn = true,
  )

  private val fastModel = ModelConfigEntity(
    id = "gemini-3.5-flash-lite",
    providerId = provider.id,
    modelIdentifier = "gemini-3.5-flash-lite",
    displayName = "Gemini 3.5 Flash-Lite",
    tier = "FAST",
    supportsImageInput = true,
    supportsImageGen = false,
  )

  private val balancedModel = ModelConfigEntity(
    id = "gemini-3.8-flash",
    providerId = provider.id,
    modelIdentifier = "gemini-3.8-flash",
    displayName = "Gemini 3.8 Flash",
    tier = "BALANCED",
    supportsImageInput = true,
    supportsImageGen = false,
  )

  private val reasoningModel = ModelConfigEntity(
    id = "gemini-4-argon",
    providerId = provider.id,
    modelIdentifier = "gemini-4-argon",
    displayName = "Gemini 4 Argon",
    tier = "REASONING",
    supportsImageInput = true,
    supportsImageGen = false,
  )

  private val models = listOf(fastModel, balancedModel, reasoningModel)
  private val providers = listOf(provider)
  private val router = SmartModelRouter()

  @Test
  fun routesSimplePromptToFastModel() {
    val decision = router.selectForChat(
      prompt = "What is the capital of Malaysia?",
      attachments = emptyList(),
      smartRoutingEnabled = true,
      preferredModelId = balancedModel.id,
      models = models,
      providers = providers,
    )
    assertTrue(decision.autoRouted)
    assertEquals(fastModel.id, decision.model.id)
  }

  @Test
  fun routesCodingPromptToReasoningModel() {
    val decision = router.selectForChat(
      prompt = "Fix this Kotlin coroutine bug in my repository function",
      attachments = emptyList(),
      smartRoutingEnabled = true,
      preferredModelId = balancedModel.id,
      models = models,
      providers = providers,
    )
    assertTrue(decision.autoRouted)
    assertEquals(reasoningModel.id, decision.model.id)
  }

  @Test
  fun routesImageAttachmentToVisionCapableModel() {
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
    assertTrue(decision.autoRouted)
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
    assertFalse(decision.autoRouted)
    assertEquals(fastModel.id, decision.model.id)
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
