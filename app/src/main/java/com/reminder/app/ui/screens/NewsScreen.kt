package com.reminder.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reminder.app.data.NewsItem
import com.reminder.app.utils.NewsFilterRules
import com.reminder.app.utils.NewsNoiseFilter
import com.reminder.app.viewmodel.NewsViewModel
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class NewsFilter { ALL, GOOD, REVIEW, FOLLOWING }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsScreen(
    viewModel: NewsViewModel,
    onBack: () -> Unit,
    onAddReminder: (NewsItem) -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenSetup: () -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val items by viewModel.items.collectAsState()
    val settings = viewModel.settings
    val searchFocus = remember { FocusRequester() }
    var filter by remember { mutableStateOf(NewsFilter.ALL) }
    var selectedId by remember { mutableStateOf<Int?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var bucketTarget by remember { mutableStateOf<NewsItem?>(null) }

    val setupVisible = remember(items, settings) {
        NewsFilterRules.visibleItems(items, settings)
    }
    val shown = remember(setupVisible, filter, query) {
        setupVisible.filter { item ->
            val fitsBucket = when (filter) {
                NewsFilter.ALL -> true
                NewsFilter.GOOD -> item.bucket == NewsNoiseFilter.BUCKET_GOOD
                NewsFilter.REVIEW -> item.bucket == NewsNoiseFilter.BUCKET_REVIEW
                NewsFilter.FOLLOWING -> item.followed
            }
            fitsBucket && NewsFilterRules.matchesSearch(item, query)
        }
    }
    val grouped = remember(shown) {
        shown.groupBy { it.publishedDate }.toList().sortedByDescending { it.first }
    }
    val unread = setupVisible.count { !it.read }
    val hiddenBySetup = items.size - setupVisible.size

    // First visit: fill the offline library automatically. On return from News
    // setup: reload the chosen kinds/words and refresh when they changed.
    LaunchedEffect(Unit) {
        val previous = viewModel.settings
        viewModel.syncSettings()
        val current = viewModel.settings
        val needsFetch = current.feedIds != previous.feedIds ||
            current.keywordsRaw.trim() != previous.keywordsRaw.trim()
        if ((items.isEmpty() || needsFetch) && !viewModel.refreshing) {
            viewModel.refresh()
        } else {
            viewModel.cleanupJunk()
        }
    }
    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            delay(120)
            runCatching { searchFocus.requestFocus() }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("News", fontWeight = FontWeight.Bold)
                        Text(
                            if (query.isNotBlank()) {
                                "${shown.size} match" + if (shown.size == 1) "" else "es"
                            } else {
                                "$unread unread"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (searchOpen) {
                                searchOpen = false
                                query = ""
                                focusManager.clearFocus()
                            } else {
                                searchOpen = true
                            }
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            if (searchOpen) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = if (searchOpen) "Close news search" else "Search news text"
                        )
                    }
                    IconButton(
                        onClick = onOpenSetup,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = "News setup — what kind of news"
                        )
                    }
                    IconButton(
                        onClick = onOpenCalendar,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Default.DateRange, contentDescription = "Calendar")
                    }
                    IconButton(
                        onClick = { viewModel.refresh() },
                        enabled = !viewModel.refreshing,
                        modifier = Modifier.size(40.dp)
                    ) {
                        if (viewModel.refreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh feeds")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (searchOpen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(searchFocus),
                        placeholder = {
                            Text(
                                "Search news text: title, summary, source",
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        singleLine = true,
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null)
                        },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(
                                    onClick = { query = "" },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        textStyle = MaterialTheme.typography.bodyMedium
                    )
                    TextButton(
                        onClick = {
                            query = ""
                            searchOpen = false
                            focusManager.clearFocus()
                        }
                    ) {
                        Text("Cancel")
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = filter == NewsFilter.ALL,
                    onClick = { filter = NewsFilter.ALL },
                    label = { Text("All", fontSize = 12.sp) }
                )
                FilterChip(
                    selected = filter == NewsFilter.GOOD,
                    onClick = { filter = NewsFilter.GOOD },
                    label = { Text("✓ Good", fontSize = 12.sp, color = Color(0xFF2E7D32)) }
                )
                FilterChip(
                    selected = filter == NewsFilter.REVIEW,
                    onClick = { filter = NewsFilter.REVIEW },
                    label = { Text("◐ Review", fontSize = 12.sp, color = Color(0xFF757575)) }
                )
                FilterChip(
                    selected = filter == NewsFilter.FOLLOWING,
                    onClick = { filter = NewsFilter.FOLLOWING },
                    label = { Text("Following", fontSize = 12.sp) }
                )
            }

            viewModel.message?.let { text ->
                Text(
                    text = text,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = buildString {
                    append("Offline copy · ${items.size} saved")
                    if (viewModel.lastRefresh > 0) {
                        val time = Instant.ofEpochMilli(viewModel.lastRefresh)
                            .atZone(ZoneId.systemDefault()).toLocalTime()
                            .format(DateTimeFormatter.ofPattern("HH:mm"))
                        append(" · refreshed $time")
                    }
                    if (settings.majorOnly) append(" · earth-shaking only")
                    if (!settings.isDefault) append(" · custom setup")
                    if (viewModel.lastSkippedJunk > 0) append(" · ${viewModel.lastSkippedJunk} junk filtered")
                    if (viewModel.lastSkippedRoutine > 0) append(" · ${viewModel.lastSkippedRoutine} routine skipped")
                    if (hiddenBySetup > 0) append(" · $hiddenBySetup hidden")
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            when {
                settings.feeds.isEmpty() -> {
                    EmptyNewsState(
                        title = "No news kinds chosen",
                        detail = "Open News setup and pick the kinds of news you want.",
                        actionLabel = "Open News setup",
                        onAction = onOpenSetup
                    )
                }
                items.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("No headlines yet", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Fetching ${settings.feeds.joinToString(", ") { it.name }} now…\n" +
                                        "They stay readable without a connection.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                shown.isEmpty() -> {
                    when {
                        query.isNotBlank() -> EmptyNewsState(
                            title = "No saved headlines match \"$query\"",
                            detail = "Try a shorter word, or clear the search to see all saved news.",
                            actionLabel = "Clear search",
                            onAction = { query = "" }
                        )
                        filter == NewsFilter.FOLLOWING && setupVisible.any { it.followed } -> EmptyNewsState(
                            title = "No followed stories match",
                            detail = "Clear the search or switch to All to see other headlines.",
                            actionLabel = "Clear search",
                            onAction = {
                                query = ""
                                if (!searchOpen) filter = NewsFilter.ALL
                            }
                        )
                        filter == NewsFilter.FOLLOWING -> EmptyNewsState(
                            title = "No followed stories yet",
                            detail = "Tap the star on a headline to follow its story.",
                            actionLabel = null,
                            onAction = {}
                        )
                        filter == NewsFilter.GOOD -> EmptyNewsState(
                            title = "No Good headlines yet",
                            detail = "Tap the tag icon on a headline and choose Good to keep it here.",
                            actionLabel = null,
                            onAction = {}
                        )
                        filter == NewsFilter.REVIEW -> EmptyNewsState(
                            title = "Nothing to review",
                            detail = "Tap the tag icon on a headline and choose Review to put it here.",
                            actionLabel = null,
                            onAction = {}
                        )
                        settings.majorOnly -> EmptyNewsState(
                            title = "No earth-shaking headlines right now",
                            detail = "Only major headlines are shown. Tap Refresh later, or turn off " +
                                "Earth-shaking news only in News setup.",
                            actionLabel = "Open News setup",
                            onAction = onOpenSetup
                        )
                        hiddenBySetup > 0 -> EmptyNewsState(
                            title = "No headlines match your News setup",
                            detail = "Change the kinds or words to bring saved headlines back.",
                            actionLabel = "Open News setup",
                            onAction = onOpenSetup
                        )
                        else -> EmptyNewsState(
                            title = "No headlines yet",
                            detail = "Tap refresh to fetch news from your selected kinds.",
                            actionLabel = "Refresh",
                            onAction = { viewModel.refresh() }
                        )
                    }
                }
                else -> {
                    LazyColumn(Modifier.fillMaxSize()) {
                        grouped.forEach { (date, dayItems) ->
                            item(key = "day-$date") { DayHeader(date) }
                            items(dayItems, key = { it.id }) { item ->
                                NewsRow(
                                    item = item,
                                    onOpen = {
                                        selectedId = item.id
                                        viewModel.markRead(item)
                                    },
                                    onFollow = { viewModel.toggleFollow(item) },
                                    onRemind = { onAddReminder(item) },
                                    onBucket = { bucketTarget = item },
                                    onRemove = {
                                        viewModel.setBucket(item, NewsNoiseFilter.BUCKET_JUNK)
                                        Toast.makeText(
                                            context,
                                            "Removed — moved to Junk & learned",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            }
                        }
                        item { Spacer(Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }

    val current = selectedId?.let { id -> items.firstOrNull { it.id == id } }
    if (current != null) {
        NewsDetailDialog(
            item = current,
            viewModel = viewModel,
            onClose = { selectedId = null },
            onRemind = {
                selectedId = null
                onAddReminder(current)
            },
            onOpenLink = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(current.link)))
                }
            }
        )
    }

    bucketTarget?.let { item ->
        val currentBucket = item.bucket
        AlertDialog(
            onDismissRequest = { bucketTarget = null },
            title = { Text("Put headline in bucket", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Good / Review keep it and let you filter. Junk removes it from News " +
                            "and teaches the junk filter similar titles.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            viewModel.setBucket(item, NewsNoiseFilter.BUCKET_GOOD)
                            bucketTarget = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF2E7D32),
                            contentColor = Color.White
                        )
                    ) {
                        Text(if (currentBucket == NewsNoiseFilter.BUCKET_GOOD) "✓ Good (current)" else "✓ Good")
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.setBucket(item, NewsNoiseFilter.BUCKET_REVIEW)
                            bucketTarget = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (currentBucket == NewsNoiseFilter.BUCKET_REVIEW) "◐ Review (current)" else "◐ Review",
                            color = Color(0xFF757575)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.setBucket(item, NewsNoiseFilter.BUCKET_JUNK)
                            bucketTarget = null
                            Toast.makeText(
                                context,
                                "Junk — removed from News and learned",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("✕ Junk — remove & learn", color = MaterialTheme.colorScheme.error)
                    }
                    if (currentBucket.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                viewModel.setBucket(item, "")
                                bucketTarget = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Clear bucket") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { bucketTarget = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun EmptyNewsState(
    title: String,
    detail: String,
    actionLabel: String?,
    onAction: () -> Unit
) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            if (actionLabel != null) {
                Spacer(Modifier.height(10.dp))
                Button(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

@Composable
private fun DayHeader(date: LocalDate) {
    val today = LocalDate.now()
    val label = when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> date.format(DateTimeFormatter.ofPattern("EEEE, MMM d"))
    }
    Text(
        text = label,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun NewsRow(
    item: NewsItem,
    onOpen: () -> Unit,
    onFollow: () -> Unit,
    onRemind: () -> Unit,
    onBucket: () -> Unit,
    onRemove: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .clickable(onClick = onOpen),
        colors = CardDefaults.cardColors(
            containerColor = if (item.read) MaterialTheme.colorScheme.surface
            else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(Modifier.padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.source.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = " · " + item.publishedTime.format(DateTimeFormatter.ofPattern("HH:mm")),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    if (item.storyKey != null) {
                        Spacer(Modifier.width(4.dp))
                        Box(
                            Modifier
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), CircleShape)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "story",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                IconButton(onClick = onBucket, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Label,
                        contentDescription = when (item.bucket) {
                            NewsNoiseFilter.BUCKET_GOOD -> "Bucket: Good"
                            NewsNoiseFilter.BUCKET_REVIEW -> "Bucket: Review"
                            NewsNoiseFilter.BUCKET_JUNK -> "Bucket: Junk"
                            else -> "Put in bucket (Good, Review, Junk)"
                        },
                        tint = when (item.bucket) {
                            NewsNoiseFilter.BUCKET_GOOD -> Color(0xFF2E7D32)
                            NewsNoiseFilter.BUCKET_REVIEW -> Color(0xFF757575)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        }
                    )
                }
                IconButton(onClick = onFollow, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Star,
                        contentDescription = if (item.followed) "Unfollow story" else "Follow story",
                        tint = if (item.followed) Color(0xFFF2B01E) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    )
                }
                IconButton(onClick = onRemind, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "Create a reminder from this headline",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onRemove, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Remove from News (move to Junk and learn)",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp)
            )
            if (item.summary.isNotBlank()) {
                Text(
                    text = item.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun NewsDetailDialog(
    item: NewsItem,
    viewModel: NewsViewModel,
    onClose: () -> Unit,
    onRemind: () -> Unit,
    onOpenLink: () -> Unit
) {
    var chain by remember(item.id) { mutableStateOf<List<NewsItem>>(emptyList()) }
    LaunchedEffect(item.id) { chain = viewModel.story(item) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(item.title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = item.source + " · " + item.publishedDate.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy")) +
                        " · " + item.publishedTime.format(DateTimeFormatter.ofPattern("HH:mm")),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (item.summary.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(item.summary, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(12.dp))
                Row {
                    TextButton(onClick = { viewModel.toggleFollow(item) }) {
                        Text(if (item.followed) "★ Following" else "☆ Follow story")
                    }
                    TextButton(onClick = onOpenLink) { Text("Open original") }
                }
                if (chain.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Earlier on this story (${chain.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    chain.forEach { earlier ->
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Text(
                                earlier.publishedDate.format(DateTimeFormatter.ofPattern("MMM d")) + " · " + earlier.title,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                earlier.source,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    text = "Saved on this phone. The link needs a connection.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        },
        confirmButton = { TextButton(onClick = onRemind) { Text("Create reminder") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
}
