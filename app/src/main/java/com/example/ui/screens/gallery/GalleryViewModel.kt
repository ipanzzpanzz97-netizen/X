package com.example.ui.screens.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.GeneratedImageEntity
import com.example.data.repository.ImageStudioRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class GalleryFilter {
  ALL,
  GENERATED,
  EDITED,
}

class GalleryViewModel(
  private val repository: ImageStudioRepository,
) : ViewModel() {

  private val _filter = MutableStateFlow(GalleryFilter.ALL)
  val filter: StateFlow<GalleryFilter> = _filter.asStateFlow()

  private val _exportMessage = MutableStateFlow<String?>(null)
  val exportMessage: StateFlow<String?> = _exportMessage.asStateFlow()

  val images: StateFlow<List<GeneratedImageEntity>> = combine(
    repository.observeGallery(),
    _filter,
  ) { list, filter ->
    when (filter) {
      GalleryFilter.ALL -> list
      GalleryFilter.GENERATED -> list.filter { !it.isEdited }
      GalleryFilter.EDITED -> list.filter { it.isEdited }
    }
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  fun setFilter(filter: GalleryFilter) {
    _filter.value = filter
  }

  fun deleteImage(id: String) {
    viewModelScope.launch { repository.deleteGalleryImage(id) }
  }

  fun exportImage(image: GeneratedImageEntity, successMsg: String) {
    viewModelScope.launch {
      repository.exportToPictures(image.outputImagePath, image.prompt)
        .onSuccess { _exportMessage.value = successMsg }
        .onFailure { _exportMessage.value = it.localizedMessage }
    }
  }

  fun clearExportMessage() {
    _exportMessage.value = null
  }

  companion object {
    fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
      @Suppress("UNCHECKED_CAST")
      override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return GalleryViewModel(container.imageStudioRepository) as T
      }
    }
  }
}
