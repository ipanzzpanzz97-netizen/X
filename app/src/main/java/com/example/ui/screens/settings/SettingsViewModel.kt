package com.example.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.ai.AiRepository
import com.example.data.local.AiProviderEntity
import com.example.data.local.AspectRatioOption
import com.example.data.local.CommunicationStyle
import com.example.data.local.ImageQualityOption
import com.example.data.local.ModelConfigEntity
import com.example.data.local.ResponseMode
import com.example.data.local.SettingsStore
import com.example.data.local.UserProfileEntity
import com.example.data.local.UserSettings
import com.example.data.repository.ChatRepository
import com.example.data.repository.ProviderRepository
import com.example.ui.i18n.AppLanguage
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
  private val settingsStore: SettingsStore,
  private val providerRepository: ProviderRepository,
  private val chatRepository: ChatRepository,
  private val aiRepository: AiRepository,
) : ViewModel() {

  val settings: StateFlow<UserSettings> = settingsStore.settingsFlow
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserSettings())

  val providers: StateFlow<List<AiProviderEntity>> = providerRepository.observeProviders()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val models: StateFlow<List<ModelConfigEntity>> = providerRepository.observeModels()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val userProfile: StateFlow<UserProfileEntity?> = providerRepository.observeUser()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

  private val _connectionTestStatus = MutableStateFlow<String?>(null)
  val connectionTestStatus: StateFlow<String?> = _connectionTestStatus.asStateFlow()

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { settingsStore.setThemeMode(mode) }
  }

  fun setLanguage(language: AppLanguage) {
    viewModelScope.launch { settingsStore.setLanguage(language) }
  }

  fun setResponseMode(mode: ResponseMode) {
    viewModelScope.launch { settingsStore.setResponseMode(mode) }
  }

  fun setCommunicationStyle(style: CommunicationStyle) {
    viewModelScope.launch { settingsStore.setCommunicationStyle(style) }
  }

  fun setSmartRoutingEnabled(enabled: Boolean) {
    viewModelScope.launch { settingsStore.setSmartRoutingEnabled(enabled) }
  }

  fun setDefaultTextModel(modelId: String) {
    viewModelScope.launch { settingsStore.setDefaultTextModelId(modelId) }
  }

  fun setDefaultImageModel(modelId: String) {
    viewModelScope.launch { settingsStore.setDefaultImageModelId(modelId) }
  }

  fun setDefaultAspectRatio(ratio: AspectRatioOption) {
    viewModelScope.launch { settingsStore.setDefaultAspectRatio(ratio) }
  }

  fun setDefaultImageQuality(quality: ImageQualityOption) {
    viewModelScope.launch { settingsStore.setDefaultImageQuality(quality) }
  }

  fun updateUserName(name: String) {
    viewModelScope.launch { providerRepository.updateUserName(name) }
  }

  fun clearAllHistory() {
    viewModelScope.launch { chatRepository.clearAllConversations() }
  }

  fun saveCustomProvider(
    existingProviderId: String?,
    providerName: String,
    endpointUrl: String,
    apiKey: String,
    modelIdentifier: String,
    modelDisplayName: String,
    tier: String,
    contextWindow: Int,
    maxOutputTokens: Int,
    temperature: Float,
    supportsStreaming: Boolean,
    supportsImageInput: Boolean,
    supportsImageGen: Boolean,
  ) {
    if (providerName.isBlank() || endpointUrl.isBlank() || modelIdentifier.isBlank()) return
    viewModelScope.launch {
      val createdModel = providerRepository.saveCustomProviderWithModel(
        existingProviderId = existingProviderId,
        providerName = providerName,
        endpointUrl = endpointUrl,
        plainApiKey = apiKey,
        modelIdentifier = modelIdentifier,
        modelDisplayName = modelDisplayName,
        tier = tier,
        contextWindow = contextWindow,
        maxOutputTokens = maxOutputTokens,
        temperature = temperature,
        supportsStreaming = supportsStreaming,
        supportsImageInput = supportsImageInput,
        supportsImageGen = supportsImageGen,
        isEnabled = true,
      )
      val currentDefaultValid = models.value.any { it.id == settings.value.defaultTextModelId && it.isEnabled }
      if (!currentDefaultValid || existingProviderId != null) {
        settingsStore.setDefaultTextModelId(createdModel.id)
      }
      if (supportsImageGen && settings.value.defaultImageModelId.isBlank()) {
        settingsStore.setDefaultImageModelId(createdModel.id)
      }
    }
  }

  fun toggleProvider(provider: AiProviderEntity, enabled: Boolean) {
    viewModelScope.launch { providerRepository.toggleProviderEnabled(provider, enabled) }
  }

  fun deleteCustomProvider(providerId: String) {
    viewModelScope.launch { providerRepository.deleteCustomProvider(providerId) }
  }

  fun testConnection(provider: AiProviderEntity, model: ModelConfigEntity) {
    viewModelScope.launch {
      _connectionTestStatus.value = "Testing ${provider.name}…"
      val res = aiRepository.testProviderConnection(provider, model)
      _connectionTestStatus.value = res.fold(
        onSuccess = { it },
        onFailure = { it.localizedMessage ?: "Connection test failed." },
      )
    }
  }

  fun clearConnectionStatus() {
    _connectionTestStatus.value = null
  }

  companion object {
    fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
      @Suppress("UNCHECKED_CAST")
      override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return SettingsViewModel(
          settingsStore = container.settingsStore,
          providerRepository = container.providerRepository,
          chatRepository = container.chatRepository,
          aiRepository = container.aiRepository,
        ) as T
      }
    }
  }
}
