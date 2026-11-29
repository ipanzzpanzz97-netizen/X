package com.example.ui.screens.explore

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AiProviderEntity
import com.example.data.local.ModelConfigEntity
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.NovaStrings
import com.example.ui.theme.LocalNovaColors

private data class CapabilityCardData(
  val id: String,
  val titleEn: String,
  val titleMs: String,
  val descEn: String,
  val descMs: String,
  val starterPromptEn: String,
  val starterPromptMs: String,
  val icon: ImageVector,
  val opensImageStudio: Boolean = false,
)

private val ExploreCapabilities = listOf(
  CapabilityCardData(
    id = "direct_chat",
    titleEn = "Direct Conversation",
    titleMs = "Perbualan Terus",
    descEn = "Concise, human answers calibrated to Quick, Normal, or Deep mode.",
    descMs = "Jawapan ringkas dan semula jadi mengikut mod Pantas, Normal atau Mendalam.",
    starterPromptEn = "Summarize the key differences between REST and gRPC in 3 sentences.",
    starterPromptMs = "Ringkaskan perbezaan utama antara REST dan gRPC dalam 3 ayat.",
    icon = Icons.Outlined.Forum,
  ),
  CapabilityCardData(
    id = "vision_ocr",
    titleEn = "Vision & Text Extraction",
    titleMs = "Analisis Imej & Teks",
    descEn = "Analyze screenshots, extract text from photos, and answer visual questions.",
    descMs = "Analisis tangkapan skrin, ekstrak teks daripada gambar dan jawab soalan visual.",
    starterPromptEn = "Extract all readable text and summarize key details from the attached image.",
    starterPromptMs = "Ekstrak semua teks yang boleh dibaca dan ringkaskan butiran utama daripada imej ini.",
    icon = Icons.Outlined.ImageSearch,
  ),
  CapabilityCardData(
    id = "compare_images",
    titleEn = "Multi-Image Comparison",
    titleMs = "Perbandingan Pelbagai Imej",
    descEn = "Attach multiple photos to compare differences in layout, design, or items.",
    descMs = "Lampirkan beberapa gambar untuk membandingkan perbezaan reka bentuk atau objek.",
    starterPromptEn = "Compare the attached images and highlight the three clearest differences.",
    starterPromptMs = "Bandingkan imej yang dilampirkan dan nyatakan tiga perbezaan paling jelas.",
    icon = Icons.Outlined.Compare,
  ),
  CapabilityCardData(
    id = "doc_analysis",
    titleEn = "Document Understanding",
    titleMs = "Pemahaman Dokumen",
    descEn = "Attach JSON, Markdown, CSV, or code files for structured inspection.",
    descMs = "Lampirkan fail JSON, Markdown, CSV atau kod untuk semakan berstruktur.",
    starterPromptEn = "Review the attached document and list the main action items.",
    starterPromptMs = "Semak dokumen yang dilampirkan dan senaraikan tindakan utama.",
    icon = Icons.Outlined.Description,
  ),
  CapabilityCardData(
    id = "coding_partner",
    titleEn = "Code & Architecture",
    titleMs = "Kod & Senibina",
    descEn = "Syntax-highlighted code snippets with one-tap copy and clear explanations.",
    descMs = "Kod dengan pewarnaan sintaks, salinan satu ketikan dan penjelasan tepat.",
    starterPromptEn = "Write a concise Kotlin coroutine retry helper with exponential backoff.",
    starterPromptMs = "Tulis fungsi pembantu retry coroutine Kotlin yang ringkas dengan exponential backoff.",
    icon = Icons.Outlined.Code,
  ),
  CapabilityCardData(
    id = "image_studio",
    titleEn = "Image Studio",
    titleMs = "Studio Imej",
    descEn = "Create original visuals, replace backgrounds, remove objects, and upscale clarity.",
    descMs = "Cipta visual baharu, tukar latar belakang, buang objek dan tingkatkan kejelasan.",
    starterPromptEn = "Minimalist studio product shot of a matte ceramic coffee cup on slate stone",
    starterPromptMs = "Foto studio minimalis cawan kopi seramik matte di atas batu slate",
    icon = Icons.Outlined.AutoAwesome,
    opensImageStudio = true,
  ),
)

@Composable
fun ExploreScreen(
  strings: NovaStrings,
  language: AppLanguage,
  providers: List<AiProviderEntity>,
  models: List<ModelConfigEntity>,
  onLaunchChatPrompt: (String) -> Unit,
  onOpenImageStudio: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val novaColors = LocalNovaColors.current
  val providerMap = providers.associateBy { it.id }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .widthIn(max = 760.dp)
        .fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Text(
          text = strings.exploreTitle,
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = strings.exploreSubtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Image(
          painter = painterResource(id = R.drawable.img_nova_studio_banner_1795950218299),
          contentDescription = "NOVA AI Studio architectural banner",
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, novaColors.border, RoundedCornerShape(14.dp)),
        )
      }

      item {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = strings.capabilitiesSection,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      items(ExploreCapabilities, key = { it.id }) { cap ->
        val isMs = language == AppLanguage.MS
        val title = if (isMs) cap.titleMs else cap.titleEn
        val desc = if (isMs) cap.descMs else cap.descEn
        val prompt = if (isMs) cap.starterPromptMs else cap.starterPromptEn

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, novaColors.border, RoundedCornerShape(12.dp))
            .clickable {
              if (cap.opensImageStudio) onOpenImageStudio(prompt) else onLaunchChatPrompt(prompt)
            }
            .padding(14.dp)
            .testTag("explore_card_${cap.id}"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier = Modifier
              .size(40.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(novaColors.accentMuted),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = cap.icon,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = title,
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = desc,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
            contentDescription = if (cap.opensImageStudio) strings.openStudio else strings.tryInChat,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      item {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = strings.activeModelsSection,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      if (models.isEmpty()) {
        item {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(MaterialTheme.colorScheme.surface)
              .border(1.dp, novaColors.border, RoundedCornerShape(12.dp))
              .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = strings.firebaseNoticeTitle,
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = strings.firebaseNoticeBody,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        items(models, key = { it.id }) { model ->
          val provider = providerMap[model.providerId]
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(MaterialTheme.colorScheme.surface)
              .border(1.dp, novaColors.border, RoundedCornerShape(12.dp))
              .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = model.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "${provider?.name ?: "Custom AI"} • ${model.tier} • ${model.contextWindow / 1000}k",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = novaColors.surfaceElevated,
            ) {
              Text(
                text = strings.statusConfigured,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }
        }
      }
    }
  }
}
