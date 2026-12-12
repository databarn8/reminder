package com.reminder.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import java.util.Locale

/**
 * Small static map (OpenStreetMap, no API key) with a pin at the saved place.
 * Falls back to the coordinates if the tile service is unreachable.
 */
@Composable
fun LocationMapPreview(
    latitude: Double,
    longitude: Double,
    modifier: Modifier = Modifier
) {
    val url = "https://staticmap.openstreetmap.de/staticmap.php" +
        "?center=$latitude,$longitude&zoom=15&size=600x300&maptype=mapnik" +
        "&markers=$latitude,$longitude,red-pushpin"

    Column(modifier = modifier.fillMaxWidth()) {
        SubcomposeAsyncImage(
            model = url,
            contentDescription = "Map of the saved location",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(10.dp)),
            loading = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp
                    )
                }
            },
            error = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = String.format(
                            Locale.US,
                            "Map preview unavailable\n%.5f, %.5f",
                            latitude,
                            longitude
                        ),
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )
        Text(
            text = "Map data © OpenStreetMap contributors",
            fontSize = 9.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}
