package com.reminder.app.viewmodel

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.reminder.app.data.NewsItem
import com.reminder.app.repository.NewsRepository
import com.reminder.app.repository.RefreshReport
import com.reminder.app.utils.NewsFilterRules
import com.reminder.app.utils.NewsNoiseFilter
import com.reminder.app.utils.NewsPrefs
import com.reminder.app.utils.NewsSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class NewsViewModel(
    private val repository: NewsRepository,
    private val appContext: Context
) : ViewModel() {

    val items: StateFlow<List<NewsItem>> = repository.items
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var settings by mutableStateOf(NewsPrefs.load(appContext))
        private set

    var refreshing by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var lastRefresh by mutableStateOf(0L)
        private set
    var lastSkippedJunk by mutableStateOf(0)
        private set
    var lastSkippedRoutine by mutableStateOf(0)
        private set

    private var clearJob: Job? = null

    /** Re-reads News setup; returns true when it differs from what was loaded before. */
    fun syncSettings(): Boolean {
        val fresh = NewsPrefs.load(appContext)
        val changed = fresh != settings
        settings = fresh
        return changed
    }

    fun refresh() {
        if (refreshing) return
        val current = NewsPrefs.load(appContext)
        settings = current
        val feeds = current.feeds
        if (feeds.isEmpty()) {
            message = "No news kinds chosen — open News setup"
            clearJob?.cancel()
            clearJob = viewModelScope.launch {
                delay(3_500)
                message = null
            }
            return
        }
        refreshing = true
        viewModelScope.launch {
            val report: RefreshReport = runCatching {
                repository.refresh(feeds, current.keywordsRaw, current)
            }.getOrElse { RefreshReport(0, feeds.map { it.name }) }
            lastRefresh = System.currentTimeMillis()
            refreshing = false
            lastSkippedJunk = report.skippedJunk
            lastSkippedRoutine = report.skippedRoutine
            val added = report.added
            val failed = report.failedFeeds.size
            val total = feeds.size
            val skipped = report.skippedJunk
            val routine = report.skippedRoutine
            val words = NewsFilterRules.parseKeywords(current.keywordsRaw)
            val junkNote = if (skipped > 0) " · $skipped junk skipped" else ""
            val routineNote = if (routine > 0) " · $routine routine skipped" else ""
            message = when {
                added > 0 && failed == 0 ->
                    (if (added == 1) "1 new headline" else "$added new headlines") + junkNote + routineNote
                added > 0 -> "$added new · $failed of $total feeds offline"
                failed >= total -> "Offline — showing the saved library"
                failed > 0 -> "No new headlines · $failed of $total feeds offline"
                routine > 0 && skipped > 0 ->
                    "No earth-shaking headlines · $routine routine + $skipped junk skipped"
                routine > 0 -> "No earth-shaking headlines · $routine routine skipped"
                skipped > 0 -> "No new real headlines · $skipped junk skipped"
                words.isNotEmpty() -> "No new headlines matching your words"
                else -> "No new headlines"
            }
            clearJob?.cancel()
            clearJob = launch {
                delay(3_500)
                message = null
            }
        }
    }

    /** Removes already-saved auto-detected junk (user buckets and followed stay). */
    fun cleanupJunk() {
        val current = NewsPrefs.load(appContext)
        settings = current
        viewModelScope.launch {
            val removed = runCatching { repository.purgeAutoJunk(current) }.getOrDefault(0)
            if (removed > 0) lastSkippedJunk = lastSkippedJunk + removed
        }
    }

    /**
     * Moves a headline into a bucket. Junk is hidden from News and teaches the
     * junk filter a new pattern; moving out of Junk unlearns it.
     */
    fun setBucket(item: NewsItem, bucket: String) {
        viewModelScope.launch {
            val wasJunk = item.bucket == NewsNoiseFilter.BUCKET_JUNK
            when (bucket) {
                NewsNoiseFilter.BUCKET_JUNK -> {
                    NewsPrefs.addJunkSignature(appContext, item.title)
                    NewsPrefs.addMlJunkExample(appContext, item.title)
                }
                NewsNoiseFilter.BUCKET_GOOD -> {
                    if (wasJunk) NewsPrefs.removeJunkSignature(appContext, item.title)
                    NewsPrefs.removeMlJunkExample(appContext, item.title)
                    NewsPrefs.addMlGoodExample(appContext, item.title)
                }
                NewsNoiseFilter.BUCKET_REVIEW -> {
                    if (wasJunk) NewsPrefs.removeJunkSignature(appContext, item.title)
                    NewsPrefs.removeMlJunkExample(appContext, item.title)
                    NewsPrefs.removeMlGoodExample(appContext, item.title)
                }
                else -> {
                    if (wasJunk) NewsPrefs.removeJunkSignature(appContext, item.title)
                    NewsPrefs.removeMlJunkExample(appContext, item.title)
                    NewsPrefs.removeMlGoodExample(appContext, item.title)
                }
            }
            repository.setBucket(item, bucket)
            settings = NewsPrefs.load(appContext)
        }
    }

    fun deleteJunkItem(item: NewsItem) {
        viewModelScope.launch {
            repository.deleteItem(item)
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

class NewsViewModelFactory(
    private val repository: NewsRepository,
    private val appContext: Context
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        NewsViewModel(repository, appContext) as T
}
