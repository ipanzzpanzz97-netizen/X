package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AiProviderEntity
import com.example.data.local.ModelConfigEntity
import com.example.data.local.ResponseMode
import com.example.ui.i18n.NovaStrings
import com.example.ui.theme.LocalNovaColors

@Composable
fun FirebaseNoticeBanner(
  strings: NovaStrings,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val novaColors = LocalNovaColors.current
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .background(novaColors.surfaceElevated)
      .border(1.dp, novaColors.border, RoundedCornerShape(12.dp))
      .padding(horizontal = 12.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = Icons.Outlined.Info,
      contentDescription = null,
      tint = novaColors.warning,
      modifier = Modifier.size(18.dp),
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = strings.firebaseNoticeTitle,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = strings.firebaseNoticeBody,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    TextButton(
      onClick = onOpenSettings,
      modifier = Modifier.testTag("firebase_notice_settings_button"),
    ) {
      Text(
        text = strings.firebaseNoticeAction,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelSelectorSheet(
  strings: NovaStrings,
  providers: List<AiProviderEntity>,
  models: List<ModelConfigEntity>,
  activeModelId: String,
  smartRoutingEnabled: Boolean,
  includeImageModels: Boolean = false,
  onToggleSmartRouting: (Boolean) -> Unit,
  onSelectModel: (ModelConfigEntity) -> Unit,
  onDismiss: () -> Unit,
) {
  val novaColors = LocalNovaColors.current
  val providerMap = providers.associateBy { it.id }
  val filteredModels = models.filter { model ->
    val p = providerMap[model.providerId]
    model.isEnabled && (p?.isEnabled == true) && !p.isBuiltIn && (!includeImageModels || model.supportsImageGen)
  }.sortedBy { if (it.supportsImageGen) 1 else 0 }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 24.dp),
    ) {
      Text(
        text = strings.modelSelectorTitle,
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(12.dp))

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(novaColors.surfaceElevated)
          .border(1.dp, novaColors.border, RoundedCornerShape(12.dp))
          .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Outlined.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
          Column {
            Text(
              text = strings.smartRoutingToggle,
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = strings.smartRoutingDesc,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Switch(
          checked = smartRoutingEnabled,
          onCheckedChange = onToggleSmartRouting,
          modifier = Modifier.testTag("smart_routing_switch"),
        )
      }

      Spacer(modifier = Modifier.height(14.dp))
      HorizontalDivider(color = novaColors.border)
      Spacer(modifier = Modifier.height(10.dp))

      if (filteredModels.isEmpty()) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(novaColors.surfaceElevated)
            .border(1.dp, novaColors.border, RoundedCornerShape(12.dp))
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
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
      } else {
        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(filteredModels, key = { it.id }) { model ->
            val provider = providerMap[model.providerId]
            val isSelected = model.id == activeModelId
            val statusBadge = strings.statusConfigured

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(
                  if (isSelected) novaColors.accentMuted else novaColors.surfaceElevated
                )
                .border(
                  width = 1.dp,
                  color = if (isSelected) MaterialTheme.colorScheme.primary else novaColors.border,
                  shape = RoundedCornerShape(12.dp),
                )
                .clickable {
                  onSelectModel(model)
                  onDismiss()
                }
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("model_option_${model.id}"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = model.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface,
                  ) {
                    Text(
                      text = statusBadge,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                  }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = "${provider?.name ?: "Custom AI"} • ${model.tier} • ${model.contextWindow / 1000}k ctx",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              if (isSelected) {
                Icon(
                  imageVector = Icons.Outlined.Check,
                  contentDescription = "Selected",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun ResponseModeSelectorRow(
  strings: NovaStrings,
  selected: ResponseMode,
  onSelect: (ResponseMode) -> Unit,
  modifier: Modifier = Modifier,
) {
  val novaColors = LocalNovaColors.current
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    val items = listOf(
      ResponseMode.QUICK to strings.modeQuick,
      ResponseMode.NORMAL to strings.modeNormal,
      ResponseMode.DEEP to strings.modeDeep,
    )
    items.forEach { (mode, label) ->
      val active = selected == mode
      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .background(if (active) novaColors.accentMuted else novaColors.surfaceElevated)
          .border(
            1.dp,
            if (active) MaterialTheme.colorScheme.primary else novaColors.border,
            RoundedCornerShape(8.dp),
          )
          .clickable { onSelect(mode) }
          .padding(horizontal = 10.dp, vertical = 6.dp)
          .testTag("response_mode_${mode.name.lowercase()}"),
        contentAlignment = Alignment.Center,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (active) {
            Icon(
              imageVector = Icons.Outlined.Tune,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(13.dp),
            )
          }
          Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
