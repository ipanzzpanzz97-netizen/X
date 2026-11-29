package com.example.data.ai

import com.example.data.local.AiProviderEntity
import com.example.data.local.AttachmentEntity
import com.example.data.local.ModelConfigEntity

data class RoutingDecision(
  val model: ModelConfigEntity,
  val provider: AiProviderEntity,
  val reason: String,
  val autoRouted: Boolean,
)

class SmartModelRouter {

  fun selectForChat(
    prompt: String,
    attachments: List<AttachmentEntity>,
    smartRoutingEnabled: Boolean,
    preferredModelId: String,
    models: List<ModelConfigEntity>,
    providers: List<AiProviderEntity>,
  ): RoutingDecision {
    val providerById = providers.associateBy { it.id }
    val chatModels = models.filter {
      it.isEnabled && !it.supportsImageGen && providerById[it.providerId]?.isEnabled == true
    }

    val fallbackModel = chatModels.firstOrNull { it.id == preferredModelId }
      ?: chatModels.firstOrNull()
      ?: models.first()
    val fallbackProvider = providerById[fallbackModel.providerId] ?: providers.first()

    if (!smartRoutingEnabled) {
      return RoutingDecision(
        model = fallbackModel,
        provider = fallbackProvider,
        reason = "Manual selection",
        autoRouted = false,
      )
    }

    // Prefer configured custom OpenAI-compatible models if user explicitly added & enabled one,
    // or route intelligently across available models by capability/tier.
    val hasImages = attachments.any { it.isImage }
    val lower = prompt.lowercase()
    val codingRegex = Regex("\\b(kotlin|python|javascript|typescript|sql|bug|error|compile|function|api|regex|kod)\\b")
    val isCoding = lower.contains("```") || codingRegex.containsMatchIn(lower)
    val complexRegex = Regex("\\b(compare|analyze|architecture|explain in detail|tradeoff|prove|bandingan|analisis|terangkan)\\b")
    val isComplex = prompt.length > 260 ||
      attachments.any { !it.isImage } ||
      complexRegex.containsMatchIn(lower)

    // Prefer custom configured providers first if any are enabled and capable, otherwise built-in tiers
    val orderedCandidates = chatModels.sortedByDescending {
      val p = providerById[it.providerId]
      if (p?.format == "OPENAI_COMPATIBLE" && p.hasApiKey) 1 else 0
    }

    if (hasImages) {
      val vision = orderedCandidates.firstOrNull { it.supportsImageInput } ?: fallbackModel
      return RoutingDecision(
        model = vision,
        provider = providerById[vision.providerId] ?: fallbackProvider,
        reason = "Vision input detected",
        autoRouted = true,
      )
    }

    if (isCoding) {
      val coding = orderedCandidates.firstOrNull { it.tier == "CODING" }
        ?: orderedCandidates.firstOrNull { it.tier == "REASONING" }
        ?: orderedCandidates.firstOrNull { it.tier == "BALANCED" }
        ?: fallbackModel
      return RoutingDecision(
        model = coding,
        provider = providerById[coding.providerId] ?: fallbackProvider,
        reason = "Coding & technical task",
        autoRouted = true,
      )
    }

    if (isComplex) {
      val reasoning = orderedCandidates.firstOrNull { it.tier == "REASONING" }
        ?: orderedCandidates.firstOrNull { it.tier == "BALANCED" }
        ?: fallbackModel
      return RoutingDecision(
        model = reasoning,
        provider = providerById[reasoning.providerId] ?: fallbackProvider,
        reason = "Complex reasoning / document task",
        autoRouted = true,
      )
    }

    val fastOrDefault = if (prompt.length < 90) {
      orderedCandidates.firstOrNull { it.tier == "FAST" } ?: orderedCandidates.firstOrNull() ?: fallbackModel
    } else {
      orderedCandidates.firstOrNull { it.tier == "BALANCED" } ?: orderedCandidates.firstOrNull() ?: fallbackModel
    }

    return RoutingDecision(
      model = fastOrDefault,
      provider = providerById[fastOrDefault.providerId] ?: fallbackProvider,
      reason = if (fastOrDefault.tier == "FAST") "Quick conversation" else "Balanced conversation",
      autoRouted = true,
    )
  }

  fun selectForImage(
    preferredModelId: String,
    models: List<ModelConfigEntity>,
    providers: List<AiProviderEntity>,
  ): RoutingDecision {
    val providerById = providers.associateBy { it.id }
    val imageModels = models.filter {
      it.isEnabled && it.supportsImageGen && providerById[it.providerId]?.isEnabled == true
    }
    val ordered = imageModels.sortedByDescending {
      val p = providerById[it.providerId]
      if (p?.format == "OPENAI_COMPATIBLE" && p.hasApiKey) 1 else 0
    }
    val selected = ordered.firstOrNull { it.id == preferredModelId }
      ?: ordered.firstOrNull()
      ?: models.first()
    val provider = providerById[selected.providerId] ?: providers.first()
    return RoutingDecision(
      model = selected,
      provider = provider,
      reason = "Image generation engine",
      autoRouted = false,
    )
  }
}
