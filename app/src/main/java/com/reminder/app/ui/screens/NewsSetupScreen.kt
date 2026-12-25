package com.reminder.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reminder.app.utils.NewsPrefs
import com.reminder.app.utils.NewsSources

/**
 * News setup: choose what kind of news is fetched and shown.
 * Everything saves immediately in SharedPreferences; News refreshes when you return.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsSetupScreen(
    onBack: () -> Unit,
    onHomeClick: () -> Unit
) {
    val context = LocalContext.current
    val initial = remember { NewsPrefs.load(context) }
    var selectedIds by remember { mutableStateOf(initial.feedIds) }
    var keywords by remember { mutableStateOf(initial.keywordsRaw) }

    fun saveIds(ids: Set<String>) {
        selectedIds = ids
        NewsPrefs.setSelectedFeedIds(context, ids)
    }

    fun resetToDefault() {
        saveIds(NewsSources.defaultFeedIds)
        keywords = ""
        NewsPrefs.setKeywords(context, "")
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
}
