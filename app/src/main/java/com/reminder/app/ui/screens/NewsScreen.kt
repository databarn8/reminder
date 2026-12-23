package com.reminder.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reminder.app.data.NewsItem
import com.reminder.app.viewmodel.NewsViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private enum class NewsFilter { ALL, FOLLOWING }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsScreen(
    viewModel: NewsViewModel,
    onBack: () -> Unit,
    onAddReminder: (NewsItem) -> Unit,
    onOpenCalendar: () -> Unit
) {
    val context = LocalContext.current
    val items by viewModel.items.collectAsState()
    var filter by remember { mutableStateOf(NewsFilter.ALL) }
    var selectedId by remember { mutableStateOf<Int?>(null) }

    val shown = remember(items, filter) {
        when (filter) {
            NewsFilter.ALL -> items
            NewsFilter.FOLLOWING -> items.filter { it.followed }
        }
    }
    val grouped = remember(shown) {
        shown.groupBy { it.publishedDate }.toList().sortedByDescending { it.first }
    }
    val unread = items.count { !it.read }

    // First visit: fill the offline library automatically. No key or setup is
    // needed because the feeds are public RSS.
    LaunchedEffect(Unit) {
        if (items.isEmpty() && !viewModel.refreshing) {
            viewModel.refresh()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("News", fontWeight = FontWeight.Bold)
                        Text(
                            "${items.size} saved · $unread unread",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onOpenCalendar) {
                        Icon(Icons.Default.DateRange, contentDescription = "Calendar")
                    }
                    IconButton(onClick = { viewModel.refresh() }, enabled = !viewModel.refreshing) {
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
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filter == NewsFilter.ALL,
                    onClick = { filter = NewsFilter.ALL },
                    label = { Text("All") }
                )
                FilterChip(
                    selected = filter == NewsFilter.FOLLOWING,
                    onClick = { filter = NewsFilter.FOLLOWING },
                    label = { Text("Following") }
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
                text = if (viewModel.lastRefresh > 0) {
                    "Offline copy · refreshed " + java.time.LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
                } else {
                    "Offline copy · stored on this phone"
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (items.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No headlines yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Fetching BBC World, NPR News and Hacker News now…\n" +
                                    "They stay readable without a connection.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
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
                                onRemind = { onAddReminder(item) }
                            )
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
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
    onRemind: () -> Unit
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
                Text(
                    text = item.source.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = " · " + item.publishedTime.format(DateTimeFormatter.ofPattern("HH:mm")),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (item.storyKey != null) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), CircleShape)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "story",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onFollow, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Default.Star,
                        contentDescription = if (item.followed) "Unfollow story" else "Follow story",
                        tint = if (item.followed) Color(0xFFF2B01E) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    )
                }
                IconButton(onClick = onRemind, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "Create a reminder from this headline",
                        tint = MaterialTheme.colorScheme.primary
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
