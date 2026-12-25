package com.reminder.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import com.reminder.app.utils.NewsNoiseFilter
import com.reminder.app.utils.NewsPrefs
import com.reminder.app.utils.NewsSources
import com.reminder.app.viewmodel.NewsViewModel

/**
 * News setup: choose what kind of news is fetched and shown.
 * Everything saves immediately in SharedPreferences; News refreshes when you return.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsSetupScreen(
    viewModel: NewsViewModel,
    onBack: () -> Unit,
    onHomeClick: () -> Unit
) {
    val context = LocalContext.current
    val initial = remember { NewsPrefs.load(context) }
    val newsItems by viewModel.items.collectAsState()
    val junkItems = remember(newsItems) {
        newsItems.filter { it.bucket == NewsNoiseFilter.BUCKET_JUNK }
    }
    var selectedIds by remember { mutableStateOf(initial.feedIds) }
    var keywords by remember { mutableStateOf(initial.keywordsRaw) }
    var junkEnabled by remember { mutableStateOf(initial.junkEnabled) }
    var junkPhrases by remember { mutableStateOf(initial.junkPhrasesRaw) }
    var smartAdvice by remember { mutableStateOf(initial.smartAdviceFilter) }
    var learnedCount by remember { mutableStateOf(initial.junkSignatures.size) }
    var mlJunkCount by remember { mutableStateOf(initial.mlJunkExamples.size) }
    var mlGoodCount by remember { mutableStateOf(initial.mlGoodExamples.size) }
    var majorOnly by remember { mutableStateOf(initial.majorOnly) }
    var showJunkBucket by remember { mutableStateOf(false) }

    fun saveIds(ids: Set<String>) {
        selectedIds = ids
        NewsPrefs.setSelectedFeedIds(context, ids)
    }

    fun resetToDefault() {
        saveIds(NewsSources.defaultFeedIds)
        keywords = ""
        NewsPrefs.setKeywords(context, "")
        junkEnabled = true
        NewsPrefs.setJunkEnabled(context, true)
        junkPhrases = NewsNoiseFilter.DEFAULT_PHRASES_RAW
        NewsPrefs.setJunkPhrases(context, NewsNoiseFilter.DEFAULT_PHRASES_RAW)
        smartAdvice = true
        NewsPrefs.setSmartAdviceFilter(context, true)
        NewsPrefs.clearLearned(context)
        learnedCount = 0
        mlJunkCount = 0
        mlGoodCount = 0
        majorOnly = true
        NewsPrefs.setMajorOnly(context, true)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("News setup", fontWeight = FontWeight.Bold)
                        Text(
                            "Choose your news",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    Row {
                        IconButton(onClick = onHomeClick, modifier = Modifier.size(40.dp)) {
                            Icon(
                                Icons.Default.Home,
                                contentDescription = "Home",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    TextButton(onClick = onBack) { Text("Done") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Pick the kinds you want. Checked sources are fetched and shown in News; " +
                    "unchecked kinds are hidden. Followed stories always stay visible.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        saveIds(NewsSources.feeds.map { it.id }.toSet())
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("All kinds", fontSize = 12.sp) }
                OutlinedButton(
                    onClick = { resetToDefault() },
                    modifier = Modifier.weight(1f)
                ) { Text("Default", fontSize = 12.sp) }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Earth-shaking news only",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Download only major headlines: wars, disasters, central-bank shocks, " +
                                    "trade/export fights and market extremes",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = majorOnly,
                            onCheckedChange = {
                                majorOnly = it
                                NewsPrefs.setMajorOnly(context, it)
                            }
                        )
                    }
                    if (majorOnly) {
                        Text(
                            "Only the top few percent of headlines are kept. Followed stories and Good/Review " +
                                "buckets stay visible. Turn this off to see all non-junk news.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (viewModel.lastSkippedRoutine > 0) {
                            Text(
                                "Last refresh skipped ${viewModel.lastSkippedRoutine} routine headlines.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        Text(
                            "Off — all non-junk headlines are fetched and shown.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Junk filter",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Skip junk when fetching and remove it from News",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = junkEnabled,
                            onCheckedChange = {
                                junkEnabled = it
                                NewsPrefs.setJunkEnabled(context, it)
                            }
                        )
                    }
                    if (junkEnabled) {
                        OutlinedTextField(
                            value = junkPhrases,
                            onValueChange = {
                                junkPhrases = it
                                NewsPrefs.setJunkPhrases(context, it)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Junk words / phrases", fontSize = 12.sp) },
                            placeholder = { Text("comma or newline separated", fontSize = 11.sp) },
                            textStyle = MaterialTheme.typography.bodySmall,
                            maxLines = 8
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Skip first-person money-advice columns",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "“I’m…”, “My husband…”, “Should I…”, “Moneyist”",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = smartAdvice,
                                onCheckedChange = {
                                    smartAdvice = it
                                    NewsPrefs.setSmartAdviceFilter(context, it)
                                }
                            )
                        }
                        if (viewModel.lastSkippedJunk > 0) {
                            Text(
                                "Last refresh filtered ${viewModel.lastSkippedJunk} junk headlines.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Learned: $learnedCount pattern" +
                                    (if (learnedCount == 1) "" else "s") +
                                    " · ML $mlJunkCount junk / $mlGoodCount real examples",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            if (learnedCount > 0 || mlJunkCount > 0 || mlGoodCount > 0) {
                                TextButton(
                                    onClick = {
                                        NewsPrefs.clearLearned(context)
                                        learnedCount = 0
                                        mlJunkCount = 0
                                        mlGoodCount = 0
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) { Text("Clear learned", fontSize = 11.sp) }
                            }
                        }
                        Text(
                            "The tag icon puts a headline in Good, Review or Junk; the trash icon removes it in one tap. " +
                                "Junk is hidden from News automatically, teaches similar titles, and trains the on-device " +
                                "ML classifier (Good marks train it as real news too). Deleted Junk stays in the Junk bucket.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            "Junk filtering is off — everything fetched is kept.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { showJunkBucket = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Junk bucket (${junkItems.size}) — restore or delete",
                            fontSize = 12.sp
                        )
                    }
                }
            }

            NewsSources.byTopic().forEach { (topic, feeds) ->
                val topicIds = feeds.map { it.id }.toSet()
                val chosenCount = topicIds.count { it in selectedIds }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val allOn = chosenCount == feeds.size
                                    val next = if (allOn) selectedIds - topicIds else selectedIds + topicIds
                                    saveIds(next)
                                }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = chosenCount == feeds.size,
                                onCheckedChange = null
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = topic,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "$chosenCount/${feeds.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        feeds.forEach { feed ->
                            val checked = feed.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        saveIds(
                                            if (checked) selectedIds - feed.id
                                            else selectedIds + feed.id
                                        )
                                    }
                                    .padding(start = 28.dp, end = 10.dp, top = 0.dp, bottom = 0.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = null,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = feed.name,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "Words to keep (optional)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Only show headlines whose title or summary contains any of these words. " +
                            "Separate with commas. Leave empty to keep everything.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = keywords,
                        onValueChange = {
                            keywords = it
                            NewsPrefs.setKeywords(context, it)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("e.g. AI, climate, stocks") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        trailingIcon = {
                            if (keywords.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        keywords = ""
                                        NewsPrefs.setKeywords(context, "")
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear words")
                                }
                            }
                        }
                    )
                }
            }
            Text(
                text = "Changes save as you tap. Older saved headlines are kept on the phone, " +
                    "only hidden when they do not fit.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showJunkBucket) {
        AlertDialog(
            onDismissRequest = { showJunkBucket = false },
            title = { Text("Junk bucket") },
            text = {
                if (junkItems.isEmpty()) {
                    Text(
                        "Junk bucket is empty. Headlines you mark Junk are kept here so you can restore them.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(junkItems, key = { it.id }) { item ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    item.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    item.source,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(
                                        onClick = {
                                            viewModel.setBucket(item, NewsNoiseFilter.BUCKET_GOOD)
                                            Toast.makeText(context, "Restored to Good", Toast.LENGTH_SHORT).show()
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) { Text("Good", fontSize = 11.sp, color = Color(0xFF2E7D32)) }
                                    TextButton(
                                        onClick = {
                                            viewModel.setBucket(item, NewsNoiseFilter.BUCKET_REVIEW)
                                            Toast.makeText(context, "Moved to Review", Toast.LENGTH_SHORT).show()
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) { Text("Review", fontSize = 11.sp, color = Color(0xFF757575)) }
                                    TextButton(
                                        onClick = { viewModel.deleteJunkItem(item) },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Text("Delete", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showJunkBucket = false }) { Text("Close") }
            }
        )
    }
}
