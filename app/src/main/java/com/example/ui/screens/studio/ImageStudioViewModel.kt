package com.example.ui.screens.studio

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.ai.AiRepository
import com.example.data.local.AiProviderEntity
import com.example.data.local.AspectRatioOption
import com.example.data.local.AttachmentManager
import com.example.data.local.ImageQualityOption
import com.example.data.local.ModelConfigEntity
import com.example.data.local.SettingsStore
import com.example.data.local.UserSettings
import com.example.data.repository.ImageStudioRepository
import com.example.data.repository.ProviderRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface StudioResultState {
  data object Idle : StudioResultState
  data object Loading : StudioResultState
  data class Success(
    val localImagePath: String,
    val modelUsed: String,
    val providerName: String,
    val savedToGallery: Boolean = false,
  ) : StudioResultState

  data class RequiresConfiguration(
    val modelUsed: String,
    val message: String,
  ) : StudioResultState

  data class Error(val message: String) : StudioResultState
}

data class ImageStudioUiState(
  val isEditMode: Boolean = false,
  val prompt: String = "",
  val referenceImagePath: String? = null,
  val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_1_1,
  val quality: ImageQualityOption = ImageQualityOption.STANDARD,
  val selectedModelId: String? = null,
  val resultState: StudioResultState = StudioResultState.Idle,
  val statusToast: String? = null,
)

class ImageStudioViewModel(
  private val aiRepository: AiRepository,
  private val imageStudioRepository: ImageStudioRepository,
  private val providerRepository: ProviderRepository,
  private val attachmentManager: AttachmentManager,
  private val settingsStore: SettingsStore,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ImageStudioUiState())
  val uiState: StateFlow<ImageStudioUiState> = _uiState.asStateFlow()

  val settings: StateFlow<UserSettings> = settingsStore.settingsFlow
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserSettings())

  val providers: StateFlow<List<AiProviderEntity>> = providerRepository.observeProviders()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val models: StateFlow<List<ModelConfigEntity>> = providerRepository.observeModels()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  fun setEditMode(editMode: Boolean) {
    _uiState.update { it.copy(isEditMode = editMode, statusToast = null) }
  }

  fun setPrompt(prompt: String) {
    _uiState.update { it.copy(prompt = prompt, statusToast = null) }
  }

  fun prefillFromNavigation(prompt: String?, referencePath: String? = null) {
    _uiState.update {
      it.copy(
        prompt = prompt ?: it.prompt,
        referenceImagePath = referencePath ?: it.referenceImagePath,
        isEditMode = referencePath != null || it.isEditMode,
      )
    }
  }

  fun setAspectRatio(ratio: AspectRatioOption) {
    _uiState.update { it.copy(aspectRatio = ratio) }
    viewModelScope.launch { settingsStore.setDefaultAspectRatio(ratio) }
  }

  fun setQuality(quality: ImageQualityOption) {
    _uiState.update { it.copy(quality = quality) }
    viewModelScope.launch { settingsStore.setDefaultImageQuality(quality) }
  }

  fun selectModel(model: ModelConfigEntity) {
    _uiState.update { it.copy(selectedModelId = model.id) }
    viewModelScope.launch { settingsStore.setDefaultImageModelId(model.id) }
  }

  fun importReferenceImage(uri: Uri) {
    viewModelScope.launch {
      val result = attachmentManager.importUri(uri, userId = "local_admin", forceImage = true)
      result.onSuccess { att ->
        _uiState.update {
          it.copy(
            referenceImagePath = att.localPath,
            isEditMode = true,
            statusToast = null,
          )
        }
      }.onFailure { err ->
        _uiState.update {
          it.copy(resultState = StudioResultState.Error(err.localizedMessage ?: "Failed to load reference image."))
        }
      }
    }
  }

  fun clearReferenceImage() {
    _uiState.update { it.copy(referenceImagePath = null) }
  }

  fun clearStatusToast() {
    _uiState.update { it.copy(statusToast = null) }
  }

  fun generateOrEdit() {
    val state = _uiState.value
    val cleanPrompt = state.prompt.trim()
    if (cleanPrompt.isBlank()) return

    val refPath = if (state.isEditMode) state.referenceImagePath else null
    if (state.isEditMode && refPath == null) {
      _uiState.update {
        it.copy(resultState = StudioResultState.Error("Please upload a reference image to edit."))
      }
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(resultState = StudioResultState.Loading, statusToast = null) }
      try {
        val result = aiRepository.generateOrEditImage(
          prompt = cleanPrompt,
          referenceImagePath = refPath,
          aspectRatio = state.aspectRatio,
          quality = state.quality,
          modelId = state.selectedModelId ?: settings.value.defaultImageModelId,
        )
        result.onSuccess { output ->
          if (output.isPlaceholder || output.localImagePath == null) {
            _uiState.update {
              it.copy(
                resultState = StudioResultState.RequiresConfiguration(
                  modelUsed = output.modelUsed,
                  message = output.noticeMessage ?: "Image generation requires configuration.",
                )
              )
            }
          } else {
            _uiState.update {
              it.copy(
                resultState = StudioResultState.Success(
                  localImagePath = output.localImagePath,
                  modelUsed = output.modelUsed,
                  providerName = output.providerName,
                  savedToGallery = false,
                )
              )
            }
          }
        }.onFailure { err ->
          _uiState.update {
            it.copy(resultState = StudioResultState.Error(err.localizedMessage ?: "Image generation failed."))
          }
        }
      } catch (e: CancellationException) {
        throw e
      }
    }
  }

  fun saveCurrentToGallery(savedLabel: String) {
    val state = _uiState.value
    val success = state.resultState as? StudioResultState.Success ?: return
    if (success.savedToGallery) return
    viewModelScope.launch {
      imageStudioRepository.saveToGallery(
        prompt = state.prompt,
        editInstruction = if (state.isEditMode) state.prompt else "",
        sourceImagePath = state.referenceImagePath.orEmpty(),
        outputImagePath = success.localImagePath,
        aspectRatio = state.aspectRatio.label,
        quality = state.quality.name,
        modelId = success.modelUsed,
        providerName = success.providerName,
        isEdited = state.isEditMode,
      )
      _uiState.update {
        it.copy(
          resultState = success.copy(savedToGallery = true),
          statusToast = savedLabel,
        )
      }
    }
  }

  fun exportCurrentImage(exportedLabel: String) {
    val success = _uiState.value.resultState as? StudioResultState.Success ?: return
    viewModelScope.launch {
      val res = imageStudioRepository.exportToPictures(success.localImagePath, _uiState.value.prompt)
      res.onSuccess {
        _uiState.update { it.copy(statusToast = exportedLabel) }
      }.onFailure { err ->
        _uiState.update { it.copy(statusToast = err.localizedMessage) }
      }
    }
  }

  companion object {
    fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
      @Suppress("UNCHECKED_CAST")
      override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return ImageStudioViewModel(
          aiRepository = container.aiRepository,
          imageStudioRepository = container.imageStudioRepository,
          providerRepository = container.providerRepository,
          attachmentManager = container.attachmentManager,
          settingsStore = container.settingsStore,
        ) as T
      }
    }
  }
}
