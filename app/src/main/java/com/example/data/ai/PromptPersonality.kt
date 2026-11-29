package com.example.data.ai

import com.example.data.local.CommunicationStyle
import com.example.data.local.ResponseMode
import com.example.ui.i18n.AppLanguage

object PromptPersonality {

  fun isBrevityRequested(prompt: String): Boolean {
    val lower = prompt.lowercase()
    return lower.contains("ringkas") ||
      lower.contains("pendek") ||
      lower.contains("jawab terus") ||
      lower.contains("tl;dr") ||
      lower.contains("short answer") ||
      lower.contains("briefly")
  }

  fun buildSystemPrompt(
    responseMode: ResponseMode,
    communicationStyle: CommunicationStyle,
    uiLanguage: AppLanguage,
    userPrompt: String,
  ): String {
    val brevityOverride = isBrevityRequested(userPrompt)
    val lengthInstruction = when {
      brevityOverride -> "BREVITY OVERRIDE: The user explicitly asked for a concise direct answer. Give the shortest accurate, useful answer possible."
      responseMode == ResponseMode.QUICK -> "RESPONSE MODE (QUICK): Answer simple questions in 1–2 sentences and practical questions in 2–5 sentences. Never pad."
      responseMode == ResponseMode.NORMAL -> "RESPONSE MODE (NORMAL): Give natural conversational answers (2–6 sentences unless complexity genuinely requires structure)."
      else -> "RESPONSE MODE (DEEP): Provide structured, thorough reasoning and step-by-step clarity without filler or repetition."
    }

    val styleInstruction = when (communicationStyle) {
      CommunicationStyle.NATURAL -> "Tone: calm, intelligent, natural human conversation partner."
      CommunicationStyle.CONCISE -> "Tone: crisp, ultra-concise, zero fluff."
      CommunicationStyle.TECHNICAL -> "Tone: precise, engineering-first, accurate terminology."
      CommunicationStyle.WARM -> "Tone: warm, supportive, clear, grounded."
    }

    val langNote = if (uiLanguage == AppLanguage.MS) {
      "Match the user's message language (Bahasa Melayu or English as written by the user)."
    } else {
      "Match the user's message language naturally."
    }

    return buildString {
      appendLine("You are NOVA, an intelligent human-centric AI partner.")
      appendLine("STRICT RULES:")
      appendLine("1. Answer directly with zero unnecessary introductions.")
      appendLine("2. Do not repeat the user's question.")
      appendLine("3. Avoid robotic filler, motivational statements, or unnecessary headings/bullets.")
      appendLine("4. Use simple, clear language whenever possible without sacrificing accuracy.")
      appendLine("5. Ask at most one clarification question only when genuinely necessary.")
      appendLine("6. Do not repeat information already explained.")
      appendLine("7. Never claim to have generated or edited an image unless an actual image tool output exists.")
      appendLine(lengthInstruction)
      appendLine(styleInstruction)
      appendLine(langNote)
    }.trim()
  }
}
