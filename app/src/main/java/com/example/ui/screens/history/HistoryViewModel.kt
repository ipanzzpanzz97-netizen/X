package com.example.ui.screens.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.ConversationEntity
import com.example.data.local.UsageRecordEntity
import com.example.data.repository.ChatRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HistoryTab {
  ALL,
  PINNED,
  USAGE,
}

class HistoryViewModel(
  private val repository: ChatRepository,
) : ViewModel() {

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _activeTab = MutableStateFlow(HistoryTab.ALL)
  val activeTab: StateFlow<HistoryTab> = _activeTab.asStateFlow()

  val conversations: StateFlow<List<ConversationEntity>> = combine(
    _searchQuery.flatMapLatest { repository.searchConversations(it) },
    _activeTab,
  ) { list, tab ->
    when (tab) {
      HistoryTab.PINNED -> list.filter { it.isPinned }
      else -> list
    }
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val usageRecords: StateFlow<List<UsageRecordEntity>> = repository.observeUsageRecords()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  fun setSearchQuery(query: String) {
    _searchQuery.value = query
  }

  fun setTab(tab: HistoryTab) {
    _activeTab.value = tab
  }

  fun togglePin(conv: ConversationEntity) {
    viewModelScope.launch { repository.setPinned(conv.id, !conv.isPinned) }
  }

  fun renameConversation(id: String, title: String) {
    viewModelScope.launch { repository.renameConversation(id, title) }
  }

  fun deleteConversation(id: String) {
    viewModelScope.launch { repository.deleteConversation(id) }
  }

  companion object {
    fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
      @Suppress("UNCHECKED_CAST")
      override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return HistoryViewModel(container.chatRepository) as T
      }
    }
  }
}
