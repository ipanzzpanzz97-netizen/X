package com.example.data.ai

import com.example.data.local.AttachmentEntity
import com.example.data.local.ResponseMode
import com.example.data.local.UserSettings
import com.example.ui.i18n.AppLanguage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Placeholder engine used when Firebase setup was declined by the user.
 * Returns clearly labeled sample responses without calling any Gemini REST endpoint or embedding API keys.
 */
class PlaceholderGeminiEngine {

  fun streamSampleResponse(
    decision: RoutingDecision,
    userPrompt: String,
    attachments: List<AttachmentEntity>,
    settings: UserSettings,
  ): Flow<AiStreamEvent> = flow {
    val startMs = System.currentTimeMillis()
    val sampleText = buildLabeledSample(
      prompt = userPrompt,
      attachments = attachments,
      settings = settings,
      decision = decision,
    )

    // Stream word-by-word to demonstrate responsive streaming UI and Stop control
    val tokens = sampleText.split(Regex("(?<=\\s)"))
    val accumulated = StringBuilder()
    for (token in tokens) {
      accumulated.append(token)
      emit(AiStreamEvent.Delta(token))
      delay(28L)
    }

    emit(
      AiStreamEvent.Completed(
        fullText = accumulated.toString(),
        isPlaceholder = true,
        latencyMs = System.currentTimeMillis() - startMs,
      )
    )
  }

  private fun buildLabeledSample(
    prompt: String,
    attachments: List<AttachmentEntity>,
    settings: UserSettings,
    decision: RoutingDecision,
  ): String {
    val isMalay = settings.language == AppLanguage.MS ||
      listOf("apa", "bagaimana", "tolong", "ringkas", "pendek", "jawab", "terima", "saya").any {
        prompt.lowercase().contains(it)
      }

    val imageCount = attachments.count { it.isImage }
    val docCount = attachments.count { !it.isImage }
    val attachmentSummary = buildString {
      if (imageCount > 0) {
        append(if (isMalay) "$imageCount imej dilampirkan" else "$imageCount image(s) attached")
      }
      if (docCount > 0) {
        if (isNotEmpty()) append(", ")
        append(if (isMalay) "$docCount fail dilampirkan" else "$docCount file(s) attached")
      }
    }

    val header = if (isMalay) {
      "[Respons Sampel — Firebase Diperlukan]"
    } else {
      "[Sample Response — Firebase Required]"
    }

    val body = when {
      attachmentSummary.isNotEmpty() && isMalay ->
        "Input multimodal anda ($attachmentSummary) sedia untuk dihantar ke ${decision.model.displayName}. Aktifkan Firebase untuk analisis visual & dokumen sebenar, atau tambah penyedia serasi OpenAI di Tetapan."
      attachmentSummary.isNotEmpty() ->
        "Your multimodal input ($attachmentSummary) is staged for ${decision.model.displayName}. Enable Firebase to run live vision/document analysis, or configure an OpenAI-compatible provider in Settings."
      PromptPersonality.isBrevityRequested(prompt) || settings.responseMode == ResponseMode.QUICK -> {
        if (isMalay) {
          "Gemini terbina dalam memerlukan Firebase AI Logic. Tambah penyedia serasi OpenAI di Tetapan untuk jawapan API langsung."
        } else {
          "Built-in Gemini requires Firebase AI Logic. Add an OpenAI-compatible provider in Settings for live API responses."
        }
      }
      settings.responseMode == ResponseMode.NORMAL -> {
        if (isMalay) {
          "Model aktif ialah ${decision.model.displayName} (${decision.reason}). Kerana tetapan Firebase tidak diaktifkan, NOVA memaparkan respons sampel berlabel ini. Anda boleh menukar ke penyedia tersuai di Tetapan bila-bila masa."
        } else {
          "Active model: ${decision.model.displayName} (${decision.reason}). Because Firebase setup was declined, NOVA is returning this labeled sample response. You can configure a custom OpenAI-compatible provider in Settings anytime."
        }
      }
      else -> {
        if (isMalay) {
          "Ringkasan Penghalaan: ${decision.model.displayName} dipilih (${decision.reason}).\n\nNota Konfigurasi: Enjin Gemini terbina dalam menggunakan Firebase AI Logic tanpa kunci API klien. Untuk mengaktifkan respons AI sebenar tanpa Firebase, buka Tetapan > Penyedia AI & API dan tambah titik akhir serasi OpenAI anda."
        } else {
          "Routing Summary: ${decision.model.displayName} selected (${decision.reason}).\n\nConfiguration Note: Built-in Gemini models run via Firebase AI Logic. To get live responses right now without Firebase, open Settings > AI Providers & APIs and add your own OpenAI-compatible endpoint."
        }
      }
    }

    return "$header\n$body"
  }
}
