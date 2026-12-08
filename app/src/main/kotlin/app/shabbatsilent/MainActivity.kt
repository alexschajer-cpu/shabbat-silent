package app.shabbatsilent

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.shabbatsilent.engine.Place
import app.shabbatsilent.engine.Settings as EngineSettings
import app.shabbatsilent.engine.ShabbatWindows
import app.shabbatsilent.engine.WindowResult
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val mode = ShabbatMode(applicationContext)
        setContent {
            val scheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = scheme) {
                Surface(Modifier.fillMaxSize()) { MainScreen(mode) }
            }
        }
    }
}

/** Until location arrives (milestone 4), preview times for a fixed place. */
private val PREVIEW_PLACE = Place("London", 51.5074, -0.1278, ZoneId.of("Europe/London"), inIsrael = false)

@Composable
private fun MainScreen(mode: ShabbatMode) {
    // Bumped on resume and after actions so the screen re-reads system state.
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        mode.ensureRule() // Creates the mode as soon as access has been granted.
        refresh++
        onPauseOrDispose { }
    }
    @Suppress("UNUSED_EXPRESSION") refresh

    Column(
        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(ShabbatMode.MODE_ICON), contentDescription = null, Modifier.size(36.dp))
            Text("  Shabbat Silent", style = MaterialTheme.typography.headlineMedium)
        }

        if (!mode.hasAccess) AccessCard() else ModeCard(mode, onChanged = { refresh++ })

        NextWindowCard()
    }
}

@Composable
private fun AccessCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Android 15+ calls this permission "Modes access"; older versions "Do Not Disturb access".
            val permission = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                "Modes access"
            } else {
                "Do Not Disturb access"
            }
            Text("One permission needed", fontWeight = FontWeight.Bold)
            Text(
                "To turn on a Shabbat mode at candle lighting and off at havdalah, " +
                    "Shabbat Silent needs $permission. Turn on \"Allow ${permission.lowercase()}\" " +
                    "on the next screen.",
            )
            Button(onClick = {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            }) { Text("Allow $permission") }
        }
    }
}

@Composable
private fun ModeCard(mode: ShabbatMode, onChanged: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val active = mode.isActive
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (active) "Shabbat mode is ON" else "Shabbat mode is off", fontWeight = FontWeight.Bold)
            Text(
                "Choose who and what can get through (contacts, alarms, apps) in the " +
                    "mode's system settings.",
            )
            OutlinedButton(onClick = { mode.openSettings(context) }) {
                Text("Mode settings")
            }
            // Development only: lets you check the mode and its icon before scheduling exists.
            Text("Testing", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { mode.setActive(true); onChanged() }, enabled = !active) { Text("Turn on") }
                OutlinedButton(onClick = { mode.setActive(false); onChanged() }, enabled = active) { Text("Turn off") }
            }
        }
    }
}

@Composable
private fun NextWindowCard() {
    val result = remember { ShabbatWindows.next(Instant.now(), PREVIEW_PLACE, EngineSettings()) }
    val fmt = remember { DateTimeFormatter.ofPattern("EEE d MMM, HH:mm").withZone(PREVIEW_PLACE.zoneId) }
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Next Shabbat (preview: ${PREVIEW_PLACE.name})", fontWeight = FontWeight.Bold)
            when (result) {
                is WindowResult.Found -> {
                    Text("Starts: ${fmt.format(result.window.start)}")
                    Text("Ends: ${fmt.format(result.window.end)}")
                }
                is WindowResult.Unavailable -> Text("Times unavailable here (${result.reason}).")
            }
        }
    }
}
