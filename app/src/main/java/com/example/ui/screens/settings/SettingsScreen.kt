package com.example.ui.screens.settings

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AiProviderEntity
import com.example.data.local.CommunicationStyle
import com.example.data.local.ModelConfigEntity
import com.example.data.local.ResponseMode
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import com.example.ui.components.ResponseModeSelectorRow
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.NovaStrings
import com.example.ui.screens.auth.authStateFlow
import com.example.ui.screens.auth.isFirebaseInitialized
import com.example.ui.screens.auth.onGoogleSignInClicked
import com.example.ui.screens.auth.resolveWebClientId
import com.example.ui.screens.auth.signOut
import com.example.ui.theme.LocalNovaColors
import com.example.ui.theme.ThemeMode
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.flowOf
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  viewModel: SettingsViewModel,
  strings: NovaStrings,
  modifier: Modifier = Modifier,
) {
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val providers by viewModel.providers.collectAsStateWithLifecycle()
  val models by viewModel.models.collectAsStateWithLifecycle()
  val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
  val connectionStatus by viewModel.connectionTestStatus.collectAsStateWithLifecycle()
  val novaColors = LocalNovaColors.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val firebaseInitialized = remember(context) { isFirebaseInitialized(context) }
  val googleSignInAvailable = remember(context, firebaseInitialized) {
    firebaseInitialized && resolveWebClientId(context) != null
  }
  val authState = remember(firebaseInitialized) {
    if (firebaseInitialized) {
      try {
        Firebase.auth.authStateFlow()
      } catch (_: Exception) {
        flowOf(null)
      }
    } else {
      flowOf(null)
    }
  }
  val initialUser = remember(firebaseInitialized) {
    if (firebaseInitialized) {
      try {
        Firebase.auth.currentUser
      } catch (_: Exception) {
        null
      }
    } else {
      null
    }
  }
  val currentUser by authState.collectAsStateWithLifecycle(initialValue = initialUser)

  var showAddProviderDialog by remember { mutableStateOf(false) }
  var editingProvider by remember { mutableStateOf<AiProviderEntity?>(null) }
  var showClearConfirm by remember { mutableStateOf(false) }
  var authLoading by remember { mutableStateOf(false) }
  var authError by remember { mutableStateOf<String?>(null) }
  var displayNameInput by remember(userProfile?.displayName, currentUser?.displayName) {
    mutableStateOf(userProfile?.displayName ?: currentUser?.displayName ?: "NOVA User")
  }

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
        Text(
          text = strings.settingsTitle,
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      // Personalization Card
      item {
        SettingsCard(title = strings.settingsPersonalization) {
          Text(
            text = strings.responseModeLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          ResponseModeSelectorRow(
            strings = strings,
            selected = settings.responseMode,
            onSelect = { viewModel.setResponseMode(it) },
          )
          Text(
            text = when (settings.responseMode) {
              ResponseMode.QUICK -> strings.modeQuickDesc
              ResponseMode.NORMAL -> strings.modeNormalDesc
              ResponseMode.DEEP -> strings.modeDeepDesc
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          HorizontalDivider(color = novaColors.border)

          Text(
            text = strings.settingsCommStyle,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            listOf(
              CommunicationStyle.NATURAL to strings.styleNatural,
              CommunicationStyle.CONCISE to strings.styleConcise,
              CommunicationStyle.TECHNICAL to strings.styleTechnical,
              CommunicationStyle.WARM to strings.styleWarm,
            ).forEach { (style, label) ->
              SelectChip(
                label = label,
                selected = settings.communicationStyle == style,
                onClick = { viewModel.setCommunicationStyle(style) },
              )
            }
          }

          HorizontalDivider(color = novaColors.border)

          Text(
            text = strings.settingsLanguage,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLanguage.entries.forEach { lang ->
              SelectChip(
                label = lang.displayName,
                selected = settings.language == lang,
                onClick = { viewModel.setLanguage(lang) },
                testTag = "lang_${lang.code}",
              )
            }
          }

          HorizontalDivider(color = novaColors.border)

          Text(
            text = strings.settingsTheme,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
              ThemeMode.DARK to strings.themeDark,
              ThemeMode.LIGHT to strings.themeLight,
              ThemeMode.SYSTEM to strings.themeSystem,
            ).forEach { (mode, label) ->
              SelectChip(
                label = label,
                selected = settings.themeMode == mode,
                onClick = { viewModel.setThemeMode(mode) },
                testTag = "theme_${mode.name.lowercase()}",
              )
            }
          }
        }
      }

      // Smart Model Routing
      item {
        SettingsCard(title = strings.settingsModelsSection) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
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
            Switch(
              checked = settings.smartRoutingEnabled,
              onCheckedChange = { viewModel.setSmartRoutingEnabled(it) },
            )
          }

          HorizontalDivider(color = novaColors.border)

          val enabledTextModels = models.filter { it.isEnabled }.sortedBy { if (it.supportsImageGen) 1 else 0 }
          Text(
            text = strings.settingsDefaultTextModel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (enabledTextModels.isEmpty()) {
            Text(
              text = strings.noCustomAiChip,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              enabledTextModels.forEach { model ->
                SelectChip(
                  label = model.displayName,
                  selected = settings.defaultTextModelId == model.id,
                  onClick = { viewModel.setDefaultTextModel(model.id) },
                )
              }
            }
          }
        }
      }

      // AI Providers & APIs
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = strings.settingsProvidersSection,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Button(
            onClick = {
              editingProvider = null
              showAddProviderDialog = true
            },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.testTag("add_provider_button"),
          ) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.size(6.dp))
            Text(strings.settingsAddProvider)
          }
        }

        if (connectionStatus != null) {
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = connectionStatus!!,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }

      if (providers.isEmpty()) {
        item {
          SettingsCard(title = strings.firebaseNoticeTitle) {
            Text(
              text = strings.firebaseNoticeBody,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      items(providers, key = { it.id }) { provider ->
        val providerModels = models.filter { it.providerId == provider.id }
        val firstModel = providerModels.firstOrNull()
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, novaColors.border, RoundedCornerShape(12.dp))
            .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = provider.name,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "${provider.endpointUrl} • ${if (provider.hasApiKey) provider.apiKeyMask else "No API key"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = provider.isEnabled,
              onCheckedChange = { viewModel.toggleProvider(provider, it) },
            )
          }

          if (providerModels.isNotEmpty()) {
            Text(
              text = providerModels.joinToString(" • ") { it.displayName },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          if (!provider.isBuiltIn && firstModel != null) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedButton(
                onClick = { viewModel.testConnection(provider, firstModel) },
              ) {
                Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text(strings.settingsTestConnection)
              }
              TextButton(
                onClick = {
                  editingProvider = provider
                  showAddProviderDialog = true
                },
              ) {
                Text(strings.editProvider)
              }
              IconButton(onClick = { viewModel.deleteCustomProvider(provider.id) }) {
                Icon(
                  imageVector = Icons.Outlined.DeleteOutline,
                  contentDescription = strings.delete,
                  tint = MaterialTheme.colorScheme.error,
                )
              }
            }
          }
        }
      }

      // Workspace Profile & Data
      item {
        SettingsCard(title = strings.settingsProfileSection) {
          val signedInUser = currentUser
          if (signedInUser != null) {
            Text(
              text = "${strings.signedInAs}: ${signedInUser.email ?: signedInUser.displayName ?: signedInUser.uid}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedTextField(
              value = displayNameInput,
              onValueChange = { displayNameInput = it },
              label = { Text(strings.settingsProfileName) },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            Button(
              onClick = { viewModel.updateUserName(displayNameInput) },
              shape = RoundedCornerShape(10.dp),
            ) {
              Text(strings.save)
            }
          }

          OutlinedButton(
            onClick = { showClearConfirm = true },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(strings.settingsClearHistory, color = MaterialTheme.colorScheme.error)
          }

          if (currentUser != null) {
            OutlinedButton(
              onClick = { signOut(credentialManager = credentialManager, scope = scope) },
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("sign_out_button"),
            ) {
              Text(strings.signOut, color = MaterialTheme.colorScheme.onSurface)
            }
          } else if (googleSignInAvailable) {
            Text(
              text = strings.cloudSyncOptionalHint,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (authError != null) {
              Text(
                text = authError!!,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
              )
            }
            OutlinedButton(
              onClick = {
                authError = null
                authLoading = true
                onGoogleSignInClicked(
                  context = context,
                  credentialManager = credentialManager,
                  onAuthSuccess = { authLoading = false },
                  onAuthError = { msg ->
                    authLoading = false
                    authError = msg
                  },
                  scope = scope,
                  onAuthCancelled = { authLoading = false },
                )
              },
              enabled = !authLoading,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("sign_in_google_settings_button"),
            ) {
              Text(strings.signInGoogle, color = MaterialTheme.colorScheme.primary)
            }
          }
        }
      }
    }
  }

  if (showAddProviderDialog) {
    val existingModel = editingProvider?.let { ep -> models.firstOrNull { it.providerId == ep.id } }
    ProviderEditorDialog(
      strings = strings,
      existingProvider = editingProvider,
      existingModel = existingModel,
      onDismiss = { showAddProviderDialog = false },
      onSave = { name, endpoint, apiKey, modelId, displayName, tier, ctx, maxTok, temp, stream, vision, imgGen ->
        viewModel.saveCustomProvider(
          existingProviderId = editingProvider?.id,
          providerName = name,
          endpointUrl = endpoint,
          apiKey = apiKey,
          modelIdentifier = modelId,
          modelDisplayName = displayName,
          tier = tier,
          contextWindow = ctx,
          maxOutputTokens = maxTok,
          temperature = temp,
          supportsStreaming = stream,
          supportsImageInput = vision,
          supportsImageGen = imgGen,
        )
        showAddProviderDialog = false
      },
    )
  }

  if (showClearConfirm) {
    AlertDialog(
      onDismissRequest = { showClearConfirm = false },
      title = { Text(strings.settingsClearHistory) },
      text = { Text(strings.deleteConfirmBody) },
      confirmButton = {
        TextButton(onClick = {
          viewModel.clearAllHistory()
          showClearConfirm = false
        }) {
          Text(strings.delete, color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearConfirm = false }) {
          Text(strings.cancel)
        }
      },
    )
  }
}

@Composable
private fun SettingsCard(
  title: String,
  content: @Composable () -> Unit,
) {
  val novaColors = LocalNovaColors.current
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(MaterialTheme.colorScheme.surface)
      .border(1.dp, novaColors.border, RoundedCornerShape(14.dp))
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface,
    )
    content()
  }
}

@Composable
private fun SelectChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String? = null,
) {
  val novaColors = LocalNovaColors.current
  Box(
    modifier = Modifier
      .clip(RoundedCornerShape(8.dp))
      .background(if (selected) novaColors.accentMuted else novaColors.surfaceElevated)
      .border(
        1.dp,
        if (selected) MaterialTheme.colorScheme.primary else novaColors.border,
        RoundedCornerShape(8.dp),
      )
      .clickable { onClick() }
      .padding(horizontal = 12.dp, vertical = 8.dp)
      .let { if (testTag != null) it.testTag(testTag) else it },
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
private fun ProviderEditorDialog(
  strings: NovaStrings,
  existingProvider: AiProviderEntity?,
  existingModel: ModelConfigEntity?,
  onDismiss: () -> Unit,
  onSave: (
    name: String,
    endpoint: String,
    apiKey: String,
    modelId: String,
    displayName: String,
    tier: String,
    ctx: Int,
    maxTok: Int,
    temp: Float,
    stream: Boolean,
    vision: Boolean,
    imgGen: Boolean,
  ) -> Unit,
) {
  var name by remember { mutableStateOf(existingProvider?.name ?: "") }
  var endpoint by remember { mutableStateOf(existingProvider?.endpointUrl ?: "https://api.openai.com/v1") }
  var apiKey by remember { mutableStateOf("") }
  var modelId by remember { mutableStateOf(existingModel?.modelIdentifier ?: "gpt-4o-mini") }
  var displayName by remember { mutableStateOf(existingModel?.displayName ?: "") }
  var tier by remember { mutableStateOf(existingModel?.tier ?: "BALANCED") }
  var ctxStr by remember { mutableStateOf((existingModel?.contextWindow ?: 128000).toString()) }
  var maxTokStr by remember { mutableStateOf((existingModel?.maxOutputTokens ?: 4096).toString()) }
  var temperature by remember { mutableFloatStateOf(existingModel?.temperature ?: 0.6f) }
  var streaming by remember { mutableStateOf(existingModel?.supportsStreaming ?: true) }
  var vision by remember { mutableStateOf(existingModel?.supportsImageInput ?: true) }
  var imageGen by remember { mutableStateOf(existingModel?.supportsImageGen ?: false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(strings.settingsAddProvider) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text(strings.providerName) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = endpoint,
          onValueChange = { endpoint = it },
          label = { Text(strings.providerEndpoint) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = apiKey,
          onValueChange = { apiKey = it },
          label = {
            Text(
              if (existingProvider?.hasApiKey == true) {
                "${strings.providerApiKey} (${existingProvider.apiKeyMask})"
              } else {
                strings.providerApiKey
              }
            )
          },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = modelId,
          onValueChange = { modelId = it },
          label = { Text(strings.providerModelId) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = displayName,
          onValueChange = { displayName = it },
          label = { Text("Display Name (optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = ctxStr,
            onValueChange = { ctxStr = it.filter { ch -> ch.isDigit() } },
            label = { Text(strings.providerContextWindow) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = maxTokStr,
            onValueChange = { maxTokStr = it.filter { ch -> ch.isDigit() } },
            label = { Text(strings.providerMaxTokens) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Text(
          text = "${strings.providerTemperature}: ${(temperature * 10).roundToInt() / 10f}",
          style = MaterialTheme.typography.labelMedium,
        )
        Slider(
          value = temperature,
          onValueChange = { temperature = it },
          valueRange = 0f..1.5f,
        )
        ToggleRow(label = strings.providerStreaming, checked = streaming, onCheckedChange = { streaming = it })
        ToggleRow(label = strings.providerVision, checked = vision, onCheckedChange = { vision = it })
        ToggleRow(label = strings.providerImageGen, checked = imageGen, onCheckedChange = { imageGen = it })
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            name,
            endpoint,
            apiKey,
            modelId,
            displayName.ifBlank { modelId },
            if (imageGen) "IMAGE" else tier,
            ctxStr.toIntOrNull() ?: 128000,
            maxTokStr.toIntOrNull() ?: 4096,
            temperature,
            streaming,
            vision,
            imageGen,
          )
        },
        enabled = name.isNotBlank() && endpoint.isNotBlank() && modelId.isNotBlank(),
      ) {
        Text(strings.save)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(strings.cancel)
      }
    },
  )
}

@Composable
private fun ToggleRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodyMedium)
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
