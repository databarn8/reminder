package com.reminder.app.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.reminder.app.data.NewsItem
import com.reminder.app.repository.NewsRepository
import com.reminder.app.repository.RefreshReport
import com.reminder.app.utils.NewsSources
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class NewsViewModel(private val repository: NewsRepository) : ViewModel() {

    val items: StateFlow<List<NewsItem>> = repository.items
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var refreshing by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var lastRefresh by mutableStateOf(0L)
        private set

    private var clearJob: Job? = null

    fun refresh() {
        if (refreshing) return
        refreshing = true
        viewModelScope.launch {
            val report: RefreshReport = runCatching { repository.refresh() }
                .getOrElse { RefreshReport(0, NewsSources.feeds.map { feed -> feed.name }) }
            lastRefresh = System.currentTimeMillis()
            refreshing = false
            val added = report.added
            val failed = report.failedFeeds.size
            val total = NewsSources.feeds.size
            message = when {
                added > 0 && failed == 0 ->
                    if (added == 1) "1 new headline" else "$added new headlines"
                added > 0 -> "$added new · $failed of $total feeds offline"
                failed >= total -> "Offline — showing the saved library"
                failed > 0 -> "No new headlines · $failed of $total feeds offline"
                else -> "No new headlines"
            }
            clearJob?.cancel()
            clearJob = launch {
                delay(3_500)
                message = null
            }
        }
    }

    fun toggleFollow(item: NewsItem) {
        viewModelScope.launch { repository.toggleFollow(item) }
    }

    fun markRead(item: NewsItem) {
        viewModelScope.launch { repository.markRead(item) }
    }

    suspend fun story(item: NewsItem): List<NewsItem> = repository.story(item)

    suspend fun item(id: Int): NewsItem? = repository.item(id)
}

class NewsViewModelFactory(private val repository: NewsRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = NewsViewModel(repository) as T
}
