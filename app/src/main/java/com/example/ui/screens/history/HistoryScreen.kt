package com.example.ui.screens.history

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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ConversationEntity
import com.example.ui.i18n.NovaStrings
import com.example.ui.theme.LocalNovaColors
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoryScreen(
  viewModel: HistoryViewModel,
  strings: NovaStrings,
  onOpenConversation: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val conversations by viewModel.conversations.collectAsStateWithLifecycle()
  val usageRecords by viewModel.usageRecords.collectAsStateWithLifecycle()
  val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
  val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
  val novaColors = LocalNovaColors.current

  var renamingConv by remember { mutableStateOf<ConversationEntity?>(null) }
  var renameValue by remember { mutableStateOf("") }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 760.dp)
        .fillMaxSize()
        .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
      Text(
        text = strings.historyTitle,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Spacer(modifier = Modifier.height(10.dp))

      if (activeTab != HistoryTab.USAGE) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { viewModel.setSearchQuery(it) },
          placeholder = { Text(strings.historySearchPlaceholder) },
          leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("history_search_field"),
        )
        Spacer(modifier = Modifier.height(10.dp))
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val tabs = listOf(
          HistoryTab.ALL to strings.historyAll,
          HistoryTab.PINNED to strings.historyPinned,
          HistoryTab.USAGE to strings.historyUsageTab,
        )
        tabs.forEach { (tab, label) ->
          val active = activeTab == tab
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(if (active) novaColors.accentMuted else novaColors.surfaceElevated)
              .border(
                1.dp,
                if (active) MaterialTheme.colorScheme.primary else novaColors.border,
                RoundedCornerShape(8.dp),
              )
              .clickable { viewModel.setTab(tab) }
              .padding(horizontal = 12.dp, vertical = 7.dp),
          ) {
            Text(
              text = label,
              style = MaterialTheme.typography.labelMedium,
              color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      if (activeTab == HistoryTab.USAGE) {
        if (usageRecords.isEmpty()) {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
              text = strings.usageEmpty,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else {
          LazyColumn(
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(usageRecords, key = { it.id }) { rec ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(MaterialTheme.colorScheme.surface)
                  .border(1.dp, novaColors.border, RoundedCornerShape(12.dp))
                  .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "${rec.modelId} • ${rec.taskType}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = "${rec.providerName} • ${rec.latencyMs}ms",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  if (rec.errorMessage.isNotBlank()) {
                    Text(
                      text = rec.errorMessage,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.error,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                Text(
                  text = if (rec.succeeded) "OK" else "ERR",
                  style = MaterialTheme.typography.labelMedium,
                  color = if (rec.succeeded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
              }
            }
          }
        }
      } else {
        if (conversations.isEmpty()) {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(24.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp),
              )
              Text(
                text = strings.historyEmptyTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
              )
              Text(
                text = strings.historyEmptyBody,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        } else {
          LazyColumn(
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(conversations, key = { it.id }) { conv ->
              val dateLabel = remember(conv.updatedAt) {
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(conv.updatedAt))
              }
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(MaterialTheme.colorScheme.surface)
                  .border(1.dp, novaColors.border, RoundedCornerShape(12.dp))
                  .clickable { onOpenConversation(conv.id) }
                  .padding(horizontal = 14.dp, vertical = 12.dp)
                  .testTag("history_item_${conv.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = conv.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (conv.lastMessagePreview.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                      text = conv.lastMessagePreview,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = "${conv.activeModelId} • $dateLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                  IconButton(onClick = { viewModel.togglePin(conv) }) {
                    Icon(
                      imageVector = Icons.Outlined.PushPin,
                      contentDescription = if (conv.isPinned) strings.unpin else strings.pin,
                      tint = if (conv.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                  IconButton(onClick = {
                    renamingConv = conv
                    renameValue = conv.title
                  }) {
                    Icon(
                      imageVector = Icons.Outlined.Edit,
                      contentDescription = strings.rename,
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                  IconButton(onClick = { viewModel.deleteConversation(conv.id) }) {
                    Icon(
                      imageVector = Icons.Outlined.DeleteOutline,
                      contentDescription = strings.delete,
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  renamingConv?.let { conv ->
    AlertDialog(
      onDismissRequest = { renamingConv = null },
      title = { Text(strings.renameConversation) },
      text = {
        OutlinedTextField(
          value = renameValue,
          onValueChange = { renameValue = it },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        TextButton(onClick = {
          viewModel.renameConversation(conv.id, renameValue)
          renamingConv = null
        }) {
          Text(strings.save)
        }
      },
      dismissButton = {
        TextButton(onClick = { renamingConv = null }) {
          Text(strings.cancel)
        }
      },
    )
  }
}
