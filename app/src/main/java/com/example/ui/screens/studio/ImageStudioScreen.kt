package com.example.ui.screens.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.AspectRatioOption
import com.example.data.local.ImageQualityOption
import com.example.ui.components.ModelSelectorSheet
import com.example.ui.i18n.NovaStrings
import com.example.ui.theme.LocalNovaColors
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImageStudioScreen(
  viewModel: ImageStudioViewModel,
  strings: NovaStrings,
  onOpenSettings: () -> Unit,
  onAnalyzeInChat: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val providers by viewModel.providers.collectAsStateWithLifecycle()
  val models by viewModel.models.collectAsStateWithLifecycle()
  val novaColors = LocalNovaColors.current

  var showModelSheet by remember { mutableStateOf(false) }

  val imagePicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
    onResult = { uri -> if (uri != null) viewModel.importReferenceImage(uri) },
  )

  val enabledProviderIds = providers.filter { !it.isBuiltIn && it.isEnabled }.map { it.id }.toSet()
  val activeImageModel = models.firstOrNull {
    it.id == (uiState.selectedModelId ?: settings.defaultImageModelId) &&
      it.supportsImageGen && it.isEnabled && it.providerId in enabledProviderIds
  } ?: models.firstOrNull { it.supportsImageGen && it.isEnabled && it.providerId in enabledProviderIds }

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
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = strings.studioTitle,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(10.dp))
              .background(novaColors.surfaceElevated)
              .border(1.dp, novaColors.border, RoundedCornerShape(10.dp))
              .clickable {
                if (activeImageModel == null) onOpenSettings() else showModelSheet = true
              }
              .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = activeImageModel?.displayName ?: strings.openCustomAiAction,
              style = MaterialTheme.typography.labelMedium,
              color = if (activeImageModel == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            Icon(
              imageVector = Icons.Outlined.KeyboardArrowDown,
              contentDescription = strings.modelSelectorTitle,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }

      // Generate / Edit Segmented Switch
      item {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(novaColors.surfaceElevated)
            .border(1.dp, novaColors.border, RoundedCornerShape(12.dp))
            .padding(4.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          val tabs = listOf(false to strings.studioGenerateTab, true to strings.studioEditTab)
          tabs.forEach { (editFlag, label) ->
            val selected = uiState.isEditMode == editFlag
            Box(
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(9.dp))
                .background(if (selected) MaterialTheme.colorScheme.surface else novaColors.surfaceElevated)
                .clickable { viewModel.setEditMode(editFlag) }
                .padding(vertical = 10.dp)
                .testTag(if (editFlag) "studio_tab_edit" else "studio_tab_generate"),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      // Reference Image Picker (Edit Mode or optional reference)
      if (uiState.isEditMode) {
        item {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(MaterialTheme.colorScheme.surface)
              .border(1.dp, novaColors.border, RoundedCornerShape(12.dp))
              .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (uiState.referenceImagePath != null) {
              Box(modifier = Modifier.fillMaxWidth()) {
                AsyncImage(
                  model = File(uiState.referenceImagePath!!),
                  contentDescription = "Reference image",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(10.dp)),
                )
                IconButton(
                  onClick = { viewModel.clearReferenceImage() },
                  modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = strings.studioClearRef,
                  )
                }
              }
            }
            OutlinedButton(
              onClick = {
                imagePicker.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("upload_reference_image_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.PhotoLibrary,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.size(8.dp))
              Text(
                if (uiState.referenceImagePath == null) strings.studioUploadRef else strings.studioChangeRef
              )
            }

            // Quick Edit Presets
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              val presets = listOf(
                strings.presetBgReplace to "Replace background with a clean sunlit minimalist architectural room, keep subject untouched",
                strings.presetObjectRemove to "Remove distracting background objects cleanly while preserving the main subject",
                strings.presetEnhance to "Enhance clarity, natural lighting, and balanced color tone without altering the subject",
                strings.presetImg2Img to "Transform into a refined editorial studio photograph keeping exact composition",
              )
              presets.forEach { (chipLabel, template) ->
                Text(
                  text = chipLabel,
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(novaColors.surfaceElevated)
                    .border(1.dp, novaColors.border, RoundedCornerShape(8.dp))
                    .clickable { viewModel.setPrompt(template) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                )
              }
            }
          }
        }
      }

      // Prompt Input
      item {
        OutlinedTextField(
          value = uiState.prompt,
          onValueChange = { viewModel.setPrompt(it) },
          placeholder = {
            Text(
              if (uiState.isEditMode) strings.studioEditPlaceholder else strings.studioPromptPlaceholder
            )
          },
          minLines = 3,
          maxLines = 5,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("studio_prompt_input"),
        )
      }

      // Aspect Ratio & Quality
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = strings.studioAspectRatio,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AspectRatioOption.entries.forEach { ratio ->
              val selected = uiState.aspectRatio == ratio
              Box(
                modifier = Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .background(if (selected) novaColors.accentMuted else novaColors.surfaceElevated)
                  .border(
                    1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else novaColors.border,
                    RoundedCornerShape(8.dp),
                  )
                  .clickable { viewModel.setAspectRatio(ratio) }
                  .padding(horizontal = 12.dp, vertical = 8.dp)
                  .testTag("aspect_ratio_${ratio.label}"),
              ) {
                Text(
                  text = ratio.label,
                  style = MaterialTheme.typography.labelMedium,
                  color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }

          Text(
            text = strings.studioQuality,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
              ImageQualityOption.STANDARD to strings.qualityStandard,
              ImageQualityOption.HIGH to strings.qualityHigh,
            ).forEach { (q, label) ->
              val selected = uiState.quality == q
              Box(
                modifier = Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .background(if (selected) novaColors.accentMuted else novaColors.surfaceElevated)
                  .border(
                    1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else novaColors.border,
                    RoundedCornerShape(8.dp),
                  )
                  .clickable { viewModel.setQuality(q) }
                  .padding(horizontal = 14.dp, vertical = 8.dp),
              ) {
                Text(
                  text = label,
                  style = MaterialTheme.typography.labelMedium,
                  color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }
      }

      // Primary Generate / Edit Button
      item {
        Button(
          onClick = { viewModel.generateOrEdit() },
          enabled = uiState.prompt.isNotBlank() && uiState.resultState !is StudioResultState.Loading,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("studio_generate_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.AutoAwesome,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = if (uiState.isEditMode) strings.studioApplyEditBtn else strings.studioGenerateBtn,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
          )
        }
      }

      // Result Canvas
      item {
        when (val state = uiState.resultState) {
          is StudioResultState.Idle -> Unit
          is StudioResultState.Loading -> {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, novaColors.border, RoundedCornerShape(14.dp)),
              contentAlignment = Alignment.Center,
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                  text = strings.studioGeneratingMsg,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
          is StudioResultState.RequiresConfiguration -> {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, novaColors.border, RoundedCornerShape(14.dp))
                .padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Info,
                  contentDescription = null,
                  tint = novaColors.warning,
                )
                Text(
                  text = strings.studioPlaceholderTitle,
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
              Text(
                text = strings.studioPlaceholderBody,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              TextButton(onClick = onOpenSettings) {
                Text(strings.firebaseNoticeAction)
              }
            }
          }
          is StudioResultState.Error -> {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
                .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                .padding(16.dp),
            ) {
              Text(
                text = state.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
          is StudioResultState.Success -> {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, novaColors.border, RoundedCornerShape(14.dp))
                .padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              val ratioFloat = when (uiState.aspectRatio) {
                AspectRatioOption.RATIO_1_1 -> 1f
                AspectRatioOption.RATIO_16_9 -> 16f / 9f
                AspectRatioOption.RATIO_9_16 -> 9f / 16f
                AspectRatioOption.RATIO_4_3 -> 4f / 3f
                AspectRatioOption.RATIO_3_4 -> 3f / 4f
              }
              AsyncImage(
                model = File(state.localImagePath),
                contentDescription = "Generated output image",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                  .fillMaxWidth()
                  .aspectRatio(ratioFloat)
                  .clip(RoundedCornerShape(10.dp)),
              )
              Text(
                text = "${state.modelUsed} • ${state.providerName}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = { viewModel.saveCurrentToGallery(strings.studioSavedToGallery) },
                  enabled = !state.savedToGallery,
                ) {
                  Icon(
                    imageVector = if (state.savedToGallery) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkBorder,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.size(6.dp))
                  Text(if (state.savedToGallery) strings.studioSavedToGallery else strings.studioSaveGallery)
                }
                OutlinedButton(
                  onClick = { viewModel.exportCurrentImage(strings.studioDownloaded) },
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Download,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.size(6.dp))
                  Text(strings.studioDownload)
                }
                OutlinedButton(onClick = { viewModel.generateOrEdit() }) {
                  Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.size(6.dp))
                  Text(strings.studioRegenerate)
                }
                OutlinedButton(onClick = { onAnalyzeInChat(state.localImagePath) }) {
                  Icon(
                    imageVector = Icons.Outlined.Forum,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.size(6.dp))
                  Text(strings.studioAnalyzeInChat)
                }
              }

              if (uiState.statusToast != null) {
                Text(
                  text = uiState.statusToast!!,
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      }
    }
  }

  if (showModelSheet) {
    ModelSelectorSheet(
      strings = strings,
      providers = providers,
      models = models,
      activeModelId = activeImageModel?.id.orEmpty(),
      smartRoutingEnabled = false,
      includeImageModels = true,
      onToggleSmartRouting = {},
      onSelectModel = { viewModel.selectModel(it) },
      onDismiss = { showModelSheet = false },
    )
  }
}
