package app.shabbatsilent

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.shabbatsilent.engine.Cities
import app.shabbatsilent.engine.City
import java.time.Duration
import java.time.Instant

/**
 * Where times are calculated for. Location is the main way to set it; the city list is a
 * fallback, promoted only when location is refused or fails.
 */
@Composable
fun PlaceCard(
    placeName: String?,
    source: AppPrefs.PlaceSource?,
    updated: Instant?,
    locating: Boolean,
    error: String?,
    onUseLocation: () -> Unit,
    onChooseCity: () -> Unit,
) {
    val needed = placeName == null
    var changing by remember { mutableStateOf(false) }
    val colors = if (needed) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    else CardDefaults.cardColors()
    Card(colors = colors, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (needed) {
                Text("Where are you?", fontWeight = FontWeight.Bold)
                Text("Shabbat times depend on where you are.")
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Times for $placeName", fontWeight = FontWeight.Bold)
                        Text(
                            when (source) {
                                AppPrefs.PlaceSource.CURRENT_LOCATION ->
                                    "Your location, updated ${updated?.let(::ago) ?: "recently"}"
                                AppPrefs.PlaceSource.CITY, null -> "Chosen city"
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (!changing && error == null && !locating) {
                        TextButton(onClick = { changing = true }) { Text("Change") }
                    }
                }
            }

            when {
                locating -> Text("Finding your location…")
                error != null -> Text(error, color = MaterialTheme.colorScheme.error)
            }

            when {
                // Location refused or failed: the city list becomes the way forward.
                error != null -> Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(onClick = { changing = false; onChooseCity() }) { Text("Choose city") }
                    TextButton(onClick = onUseLocation, enabled = !locating) { Text("Try location again") }
                }
                needed || changing -> Column {
                    Button(onClick = { changing = false; onUseLocation() }, enabled = !locating) {
                        Text("Use my location")
                    }
                    TextButton(onClick = { changing = false; onChooseCity() }) { Text("or choose a city") }
                }
            }
        }
    }
}

private fun ago(t: Instant): String {
    val d = Duration.between(t, Instant.now())
    return when {
        d.toMinutes() < 1 -> "just now"
        d.toMinutes() < 60 -> "${d.toMinutes()} min ago"
        d.toHours() < 24 -> "${d.toHours()} h ago"
        else -> "${d.toDays()} days ago"
    }
}

/** Full-screen, searchable list of the built-in cities. */
@Composable
fun CityPicker(onPick: (City) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Choose a city", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("City or country") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
                val results = remember(query) { Cities.search(query) }
                if (results.isEmpty()) {
                    Text(
                        "No match. If your city isn't listed, pick the nearest one, or use your location.",
                        Modifier.padding(vertical = 16.dp),
                    )
                }
                LazyColumn(Modifier.weight(1f)) {
                    items(results, key = { it.name }) { city ->
                        Column(
                            Modifier.fillMaxWidth().clickable { onPick(city) }.padding(vertical = 12.dp),
                        ) {
                            Text(city.name, style = MaterialTheme.typography.bodyLarge)
                            Text(city.country, style = MaterialTheme.typography.bodySmall)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

/**
 * The phone's time zone doesn't match the saved place: probably travelled. Whoever chose a
 * city is offered the city list first; everyone else their location.
 */
@Composable
fun TravelCard(placeName: String, preferCity: Boolean, onUseLocation: () -> Unit, onChooseCity: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Have you travelled?", fontWeight = FontWeight.Bold)
            Text("Your phone is in a different time zone, but Shabbat times are still for $placeName.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (preferCity) {
                    Button(onClick = onChooseCity) { Text("Choose city") }
                    TextButton(onClick = onUseLocation) { Text("Use my location") }
                } else {
                    Button(onClick = onUseLocation) { Text("Use my location") }
                    TextButton(onClick = onChooseCity) { Text("Choose city") }
                }
            }
        }
    }
}

/** Offers the notification permission that the travel reminder needs. */
@Composable
fun TravelRemindersCard(onEnable: () -> Unit, onDismiss: () -> Unit) {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Notifications", fontWeight = FontWeight.Bold)
            Text(
                "Get a notification if something would stop Shabbat Silent working, or when your " +
                    "phone changes time zone and the times need updating.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onEnable) { Text("Turn on") }
                TextButton(onClick = onDismiss) { Text("Not now") }
            }
        }
    }
}
