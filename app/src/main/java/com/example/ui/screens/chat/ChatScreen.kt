package com.example.ui.screens.chat

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.AttachmentEntity
import com.example.ui.components.FirebaseNoticeBanner
import com.example.ui.components.MarkdownText
import com.example.ui.components.ModelSelectorSheet
import com.example.ui.components.ResponseModeSelectorRow
import com.example.ui.i18n.NovaStrings
import com.example.ui.theme.LocalNovaColors
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ChatScreen(
  viewModel: ChatViewModel,
  strings: NovaStrings,
  onOpenSettings: () -> Unit,
  onOpenImageStudio: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val providers by viewModel.providers.collectAsStateWithLifecycle()
  val models by viewModel.models.collectAsStateWithLifecycle()
  val novaColors = LocalNovaColors.current

  var showModelSheet by remember { mutableStateOf(false) }
  var showMenu by remember { mutableStateOf(false) }
  var showRenameDialog by remember { mutableStateOf(false) }
  var showDeleteDialog by remember { mutableStateOf(false) }
  var renameText by remember { mutableStateOf("") }

  val imagePicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 4),
    onResult = { uris -> viewModel.importAttachments(uris, forceImage = true) },
  )

  val filePicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenMultipleDocuments(),
    onResult = { uris -> viewModel.importAttachments(uris, forceImage = false) },
  )

  val listState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()
  val showScrollToBottom by remember {
    derivedStateOf {
      (uiState.messages.isNotEmpty() || uiState.isStreaming) && listState.canScrollForward
    }
  }

  LaunchedEffect(uiState.conversation?.id, uiState.messages.size) {
    val total = listState.layoutInfo.totalItemsCount
    if (total > 0) {
      listState.animateScrollToItem(total - 1)
    }
  }

  LaunchedEffect(uiState.streamingText.length) {
    if (uiState.isStreaming && !listState.isScrollInProgress && !listState.canScrollForward) {
      val total = listState.layoutInfo.totalItemsCount
      if (total > 0) {
        listState.scrollToItem(total - 1)
      }
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .imePadding(),
  ) {
    // Top Header Bar
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = uiState.conversation?.title ?: strings.untitledChat,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val activeLabel = uiState.routingReason.ifBlank {
          val modelTitle = uiState.activeModel?.displayName ?: strings.noCustomAiChip
          val modePrefix = if (uiState.activeModel != null && settings.smartRoutingEnabled && !uiState.isManualModelOverride) {
            "${strings.smartRouterActive}: "
          } else {
            ""
          }
          "$modePrefix$modelTitle"
        }
        Text(
          text = activeLabel,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = { viewModel.startNewChat() },
          modifier = Modifier.testTag("new_chat_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.AddComment,
            contentDescription = strings.newChat,
            tint = MaterialTheme.colorScheme.onBackground,
          )
        }

        if (uiState.conversation != null) {
          Box {
            IconButton(
              onClick = { showMenu = true },
              modifier = Modifier.testTag("chat_more_menu_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = "Conversation actions",
                tint = MaterialTheme.colorScheme.onBackground,
              )
            }
            DropdownMenu(
              expanded = showMenu,
              onDismissRequest = { showMenu = false },
            ) {
              DropdownMenuItem(
                text = { Text(strings.renameConversation) },
                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                onClick = {
                  showMenu = false
                  renameText = uiState.conversation?.title.orEmpty()
                  showRenameDialog = true
                },
              )
              DropdownMenuItem(
                text = { Text(strings.deleteConversation) },
                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                onClick = {
                  showMenu = false
                  showDeleteDialog = true
                },
              )
            }
          }
        }
      }
    }

    HorizontalDivider(color = novaColors.border)

    // Message Area
    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
      contentAlignment = Alignment.TopCenter,
    ) {
      Box(
        modifier = Modifier
          .widthIn(max = 760.dp)
          .fillMaxSize(),
      ) {
        Column(modifier = Modifier.fillMaxSize()) {
          val hasActiveCustomChatModel = models.any { model ->
            model.isEnabled && !model.supportsImageGen && providers.any { it.id == model.providerId && it.isEnabled }
          }
          if (!hasActiveCustomChatModel) {
            FirebaseNoticeBanner(
              strings = strings,
              onOpenSettings = onOpenSettings,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
          }
          if (uiState.errorMessage != null) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f))
                .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = uiState.errorMessage!!,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
              )
              IconButton(
                onClick = { viewModel.dismissError() },
                modifier = Modifier.size(32.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Close,
                  contentDescription = strings.cancel,
                  tint = MaterialTheme.colorScheme.error,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }

          if (uiState.messages.isEmpty() && !uiState.isStreaming) {
            Column(
              modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
              verticalArrangement = Arrangement.Center,
              horizontalAlignment = Alignment.Start,
            ) {
              Text(
                text = strings.chatWelcomeTitle,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
              )
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = strings.chatWelcomeSubtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(modifier = Modifier.height(18.dp))
              ResponseModeSelectorRow(
                strings = strings,
                selected = settings.responseMode,
                onSelect = { viewModel.setResponseMode(it) },
              )
            }
          } else {
            LazyColumn(
              state = listState,
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              items(uiState.messages, key = { it.entity.id }) { msgUi ->
                MessageItemCard(
                  messageUi = msgUi,
                  strings = strings,
                  onEdit = { viewModel.beginEditMessage(msgUi.entity) },
                  onRegenerate = { viewModel.regenerateLastResponse(msgUi.entity) },
                )
              }

              if (uiState.isStreaming) {
                item(key = "streaming_bubble") {
                  StreamingAssistantCard(
                    text = uiState.streamingText,
                    modelName = uiState.streamingModelName,
                    generatingLabel = strings.generating,
                  )
                }
              }

              item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(24.dp))
              }
            }
          }
        }

        androidx.compose.animation.AnimatedVisibility(
          visible = showScrollToBottom,
          enter = fadeIn() + scaleIn(),
          exit = fadeOut() + scaleOut(),
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 16.dp, bottom = 14.dp),
        ) {
          SmallFloatingActionButton(
            onClick = {
              coroutineScope.launch {
                val total = listState.layoutInfo.totalItemsCount
                if (total > 0) {
                  listState.animateScrollToItem(total - 1)
                }
              }
            },
            shape = CircleShape,
            containerColor = novaColors.surfaceElevated,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
              .size(48.dp)
              .border(1.dp, novaColors.border, CircleShape)
              .testTag("scroll_to_bottom_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.ArrowDownward,
              contentDescription = strings.scrollToBottom,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }

    // Bottom Composer
    Surface(
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 0.dp,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .border(1.dp, novaColors.border, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
          .padding(horizontal = 14.dp, vertical = 10.dp),
      ) {
        if (uiState.editingMessageId != null) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = strings.editMessage,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
            TextButton(onClick = { viewModel.cancelEditMessage() }) {
              Text(strings.cancel)
            }
          }
        }

        if (uiState.pendingAttachments.isNotEmpty()) {
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 8.dp),
          ) {
            items(uiState.pendingAttachments, key = { it.id }) { att ->
              PendingAttachmentChip(
                attachment = att,
                onRemove = { viewModel.removePendingAttachment(att.id) },
              )
            }
          }
        }

        // Input Field
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(novaColors.surfaceElevated)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
          if (uiState.inputText.isEmpty()) {
            Text(
              text = strings.messagePlaceholder,
              style = MaterialTheme.typography.bodyLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          BasicTextField(
            value = uiState.inputText,
            onValueChange = { viewModel.updateInput(it) },
            textStyle = MaterialTheme.typography.bodyLarge.copy(
              color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            maxLines = 6,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("chat_input_field"),
          )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Action Row: Attachments, Imagine shortcut, Model selector, Send/Stop
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            IconButton(
              onClick = {
                imagePicker.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              },
              modifier = Modifier.testTag("attach_image_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Image,
                contentDescription = strings.attachImage,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(
              onClick = { filePicker.launch(arrayOf("text/*", "application/json", "application/pdf")) },
              modifier = Modifier.testTag("attach_file_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.AttachFile,
                contentDescription = strings.attachFile,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(
              onClick = { onOpenImageStudio(uiState.inputText) },
              modifier = Modifier.testTag("imagine_shortcut_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = strings.imagineShortcut,
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            // Model Selector / + Custom AI Chip
            Row(
              modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(novaColors.surfaceElevated)
                .border(1.dp, novaColors.border, RoundedCornerShape(10.dp))
                .clickable {
                  if (uiState.activeModel == null) onOpenSettings() else showModelSheet = true
                }
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .testTag("model_selector_chip"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = uiState.activeModel?.displayName ?: strings.openCustomAiAction,
                style = MaterialTheme.typography.labelMedium,
                color = if (uiState.activeModel == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = strings.modelSelectorTitle,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
              )
            }

            if (uiState.isStreaming) {
              IconButton(
                onClick = { viewModel.stopGeneration() },
                modifier = Modifier
                  .size(44.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(MaterialTheme.colorScheme.error.copy(alpha = 0.16f))
                  .testTag("stop_generation_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.StopCircle,
                  contentDescription = strings.stop,
                  tint = MaterialTheme.colorScheme.error,
                )
              }
            } else {
              val canSend = uiState.inputText.isNotBlank() || uiState.pendingAttachments.isNotEmpty()
              IconButton(
                onClick = { viewModel.sendMessage() },
                enabled = canSend,
                modifier = Modifier
                  .size(44.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(
                    if (canSend) MaterialTheme.colorScheme.primary else novaColors.surfaceElevated
                  )
                  .testTag("send_message_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Outlined.Send,
                  contentDescription = if (uiState.editingMessageId != null) strings.editAndResend else strings.send,
                  tint = if (canSend) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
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
      activeModelId = uiState.activeModel?.id.orEmpty(),
      smartRoutingEnabled = settings.smartRoutingEnabled && !uiState.isManualModelOverride,
      onToggleSmartRouting = { viewModel.toggleSmartRouting(it) },
      onSelectModel = { viewModel.selectModel(it) },
      onDismiss = { showModelSheet = false },
    )
  }

  if (showRenameDialog) {
    AlertDialog(
      onDismissRequest = { showRenameDialog = false },
      title = { Text(strings.renameConversation) },
      text = {
        OutlinedTextField(
          value = renameText,
          onValueChange = { renameText = it },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        TextButton(onClick = {
          viewModel.renameActiveConversation(renameText)
          showRenameDialog = false
        }) {
          Text(strings.save)
        }
      },
      dismissButton = {
        TextButton(onClick = { showRenameDialog = false }) {
          Text(strings.cancel)
        }
      },
    )
  }

  if (showDeleteDialog) {
    AlertDialog(
      onDismissRequest = { showDeleteDialog = false },
      title = { Text(strings.deleteConfirmTitle) },
      text = { Text(strings.deleteConfirmBody) },
      confirmButton = {
        TextButton(onClick = {
          viewModel.deleteActiveConversation()
          showDeleteDialog = false
        }) {
          Text(strings.delete, color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteDialog = false }) {
          Text(strings.cancel)
        }
      },
    )
  }
}

@Composable
private fun MessageItemCard(
  messageUi: ChatMessageUi,
  strings: NovaStrings,
  onEdit: () -> Unit,
  onRegenerate: () -> Unit,
) {
  val novaColors = LocalNovaColors.current
  val clipboard = LocalClipboardManager.current
  val msg = messageUi.entity
  val isUser = msg.role == "USER"

  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
  ) {
    if (messageUi.attachments.isNotEmpty()) {
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(bottom = 6.dp),
      ) {
        items(messageUi.attachments, key = { it.id }) { att ->
          if (att.isImage) {
            AsyncImage(
              model = File(att.localPath),
              contentDescription = att.displayName,
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .size(110.dp)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, novaColors.border, RoundedCornerShape(10.dp)),
            )
          } else {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = novaColors.surfaceElevated,
            ) {
              Text(
                text = att.displayName,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              )
            }
          }
        }
      }
    }

    if (msg.content.isNotBlank() || !isUser) {
      Box(
        modifier = Modifier
          .widthIn(max = 620.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(
            when {
              msg.status == "ERROR" -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
              isUser -> novaColors.surfaceElevated
              else -> MaterialTheme.colorScheme.surface
            }
          )
          .border(
            1.dp,
            if (msg.status == "ERROR") MaterialTheme.colorScheme.error.copy(alpha = 0.5f) else novaColors.border,
            RoundedCornerShape(14.dp),
          )
          .padding(horizontal = 14.dp, vertical = 12.dp),
      ) {
        Column {
          if (!isUser && msg.modelId.isNotBlank()) {
            Text(
              text = buildString {
                append(msg.modelId)
                if (msg.routingReason.isNotBlank()) append(" • ${msg.routingReason}")
                if (msg.status == "STOPPED") append(" • ${strings.stoppedByUser}")
              },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(bottom = 6.dp),
            )
          }
          if (isUser) {
            Text(
              text = msg.content,
              style = MaterialTheme.typography.bodyLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
          } else {
            MarkdownText(
              markdown = msg.content,
              textColor = if (msg.status == "ERROR") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }

    Row(
      horizontalArrangement = Arrangement.spacedBy(2.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = { clipboard.setText(AnnotatedString(msg.content)) },
        modifier = Modifier.size(36.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.ContentCopy,
          contentDescription = strings.copy,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(16.dp),
        )
      }
      if (isUser) {
        IconButton(
          onClick = onEdit,
          modifier = Modifier.size(36.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Edit,
            contentDescription = strings.editMessage,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
          )
        }
      } else {
        IconButton(
          onClick = onRegenerate,
          modifier = Modifier.size(36.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Refresh,
            contentDescription = strings.regenerate,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun StreamingAssistantCard(
  text: String,
  modelName: String,
  generatingLabel: String,
) {
  val novaColors = LocalNovaColors.current
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(MaterialTheme.colorScheme.surface)
      .border(1.dp, novaColors.border, RoundedCornerShape(14.dp))
      .padding(horizontal = 14.dp, vertical = 12.dp),
  ) {
    Text(
      text = if (modelName.isNotBlank()) "$modelName • $generatingLabel" else generatingLabel,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
      color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.padding(bottom = 6.dp),
    )
    if (text.isBlank()) {
      Text(
        text = "…",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      MarkdownText(markdown = text)
    }
  }
}

@Composable
private fun PendingAttachmentChip(
  attachment: AttachmentEntity,
  onRemove: () -> Unit,
) {
  val novaColors = LocalNovaColors.current
  Row(
    modifier = Modifier
      .clip(RoundedCornerShape(10.dp))
      .background(novaColors.surfaceElevated)
      .border(1.dp, novaColors.border, RoundedCornerShape(10.dp))
      .padding(horizontal = 8.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (attachment.isImage) {
      AsyncImage(
        model = File(attachment.localPath),
        contentDescription = attachment.displayName,
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .size(28.dp)
          .clip(RoundedCornerShape(6.dp)),
      )
    } else {
      Icon(
        imageVector = Icons.Outlined.AttachFile,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(16.dp),
      )
    }
    Text(
      text = attachment.displayName,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.widthIn(max = 120.dp),
    )
    Icon(
      imageVector = Icons.Outlined.Close,
      contentDescription = "Remove attachment",
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier
        .size(18.dp)
        .clickable { onRemove() },
    )
  }
}
