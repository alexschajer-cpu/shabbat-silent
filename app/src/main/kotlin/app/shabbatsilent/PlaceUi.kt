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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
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
    val showChange = !needed && !changing && error == null && !locating
    AppCard(tone = if (needed) Tone.Accent else Tone.Normal) {
        IconRow(R.drawable.ic_pin, trailing = if (showChange) {
            {
                Box(Modifier.padding(horizontal = 8.dp).width(1.dp).height(36.dp).background(MaterialTheme.colorScheme.outlineVariant))
                TextButton(onClick = { changing = true }) { Text("Change", fontWeight = FontWeight.SemiBold) }
            }
        } else null) {
            if (needed) {
                Text("Where are you?", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text("Shabbat times depend on where you are.", style = MaterialTheme.typography.bodyMedium)
            } else {
                Text("Times for $placeName", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text(
                    when (source) {
                        AppPrefs.PlaceSource.CURRENT_LOCATION -> "Your location, updated ${updated?.let(::ago) ?: "recently"}"
                        AppPrefs.PlaceSource.CITY, null -> "Chosen city"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        when {
            locating -> Text("Finding your location…", Modifier.padding(start = 42.dp))
            error != null -> Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 42.dp))
        }

        when {
            // Location refused or failed: the city list becomes the way forward.
            error != null -> Row(
                Modifier.padding(start = 42.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(onClick = { changing = false; onChooseCity() }) { Text("Choose city") }
                TextButton(onClick = onUseLocation, enabled = !locating) { Text("Try location again") }
            }
            needed || changing -> Column(Modifier.padding(start = 42.dp)) {
                Button(onClick = { changing = false; onUseLocation() }, enabled = !locating) {
                    Text("Use my location")
                }
                TextButton(onClick = { changing = false; onChooseCity() }) { Text("or choose a city") }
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
    PageFrame("Choose a city", onDismiss, action = "Cancel") {
        Column(Modifier.padding(horizontal = 20.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("City or country") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(50),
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
                        Modifier.fillMaxWidth().clickable { onPick(city) }.padding(horizontal = 6.dp, vertical = 12.dp),
                    ) {
                        Text(city.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            city.country, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
    AppCard(tone = Tone.Warning) {
        IconRow(R.drawable.ic_pin, tint = MaterialTheme.colorScheme.error) {
            Text("Have you travelled?", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        }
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

/** Offers the notification permission that warnings and travel reminders need. */
@Composable
fun TravelRemindersCard(onEnable: () -> Unit, onDismiss: () -> Unit) {
    AppCard {
        IconRow(R.drawable.ic_bell) {
            Text("Notifications", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(
                "Get a notification if something would stop Shabbat Silent working, or when your phone " +
                    "changes time zone and the times need updating.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(Modifier.padding(start = 42.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onEnable) { Text("Turn on") }
            TextButton(onClick = onDismiss) { Text("Not now") }
        }
    }
}
