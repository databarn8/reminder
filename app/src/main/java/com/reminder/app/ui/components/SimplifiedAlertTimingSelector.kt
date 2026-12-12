package com.reminder.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reminder.app.data.TriggerPoint
import com.reminder.app.data.TriggerType

/**
 * Compact alert-timing picker: two rows of three chips instead of the old
 * two-column card grid, so the editor uses less vertical space.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimplifiedAlertTimingSelector(
    selectedTriggerPoint: TriggerPoint?,
    onTriggerPointChange: (TriggerPoint) -> Unit
) {
    val quickOptions = listOf(
        "On time" to TriggerPoint(TriggerType.AT_DUE_TIME),
        "5 min" to TriggerPoint(TriggerType.MINUTES_BEFORE, 5),
        "15 min" to TriggerPoint(TriggerType.MINUTES_BEFORE, 15),
        "30 min" to TriggerPoint(TriggerType.MINUTES_BEFORE, 30),
        "1 hour" to TriggerPoint(TriggerType.HOURS_BEFORE, 1),
        "2 hours" to TriggerPoint(TriggerType.HOURS_BEFORE, 2)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = "⏰ Alert Timing",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 4.dp)
        )

        quickOptions.chunked(3).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowItems.forEach { (label, triggerPoint) ->
                    FilterChip(
                        selected = selectedTriggerPoint == triggerPoint,
                        onClick = { onTriggerPointChange(triggerPoint) },
                        modifier = Modifier.weight(1f),
                        label = {
                            Text(
                                label,
                                fontSize = 10.sp,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    )
                }
                repeat(3 - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
