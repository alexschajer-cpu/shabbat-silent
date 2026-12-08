package app.shabbatsilent

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.shabbatsilent.engine.Plan
import app.shabbatsilent.engine.WindowResult
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val scheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = scheme) {
                Surface(Modifier.fillMaxSize()) { MainScreen() }
            }
        }
    }
}

/** Everything the screen shows, read in one go so the screen can't show a stale mix. */
private data class UiState(
    val hasAccess: Boolean,
    val exactAlarms: Boolean,
    val automatic: Boolean,
    /** The mode's real state, from the system (Android 15+), else what the app last set. */
    val modeOn: Boolean,
    val plan: Plan,
    val placeName: String,
)

/** @param apply also bring the system in line (switch the mode, set the alarm). */
private fun load(context: Context, apply: Boolean): UiState {
    val plan = if (apply) Scheduler.run(context) else Scheduler.plan(context)
    val prefs = AppPrefs(context)
    return UiState(
        hasAccess = ShabbatMode(context).hasAccess,
        exactAlarms = context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms(),
        automatic = prefs.automatic,
        modeOn = ShabbatMode(context).isActive,
        plan = plan,
        placeName = prefs.place.name,
    )
}

@Composable
private fun MainScreen() {
    val context = LocalContext.current
    var ui by remember { mutableStateOf(load(context, apply = true)) }
    fun reload() { ui = load(context, apply = true) }

    // Re-plan whenever the app comes to the front (for example after granting a permission),
    // then keep the screen current while it's open, including changes made from Quick Settings.
    LifecycleResumeEffect(Unit) {
        ShabbatMode(context).ensureRule()
        reload()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2_000)
            ui = load(context, apply = false)
        }
    }

    Column(
        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(ShabbatMode.MODE_ICON), contentDescription = null, Modifier.size(36.dp))
            Text("  Shabbat Silent", style = MaterialTheme.typography.headlineMedium)
        }

        if (!ui.hasAccess) {
            AccessCard()
        } else {
            StatusCard(ui)
            if (!ui.exactAlarms) ExactAlarmCard()
            AutomaticCard(ui.automatic) { AppPrefs(context).automatic = it; reload() }
            OutlinedButton(onClick = { ShabbatMode(context).openSettings(context) }) {
                Text("Choose who can reach you")
            }
            TestCard(ui.plan.testing) { start ->
                AppPrefs(context).testUntil = if (start) Instant.now().plus(Duration.ofMinutes(2)) else null
                reload()
            }
        }
    }
}

private val dayTime: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm")
private val clock: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
private fun Instant.fmt(f: DateTimeFormatter) = f.withZone(ZoneId.systemDefault()).format(this)

@Composable
private fun StatusCard(ui: UiState) {
    val plan = ui.plan
    val window = plan.window
    val unavailable = plan.unavailable
    val on = ui.modeOn
    val colors = if (on) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    else CardDefaults.cardColors()
    Card(colors = colors, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val title = when {
                plan.testing && on -> "Test: Shabbat mode is on"
                on -> "Shabbat mode is on"
                else -> "Shabbat mode is off"
            }
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            when {
                plan.testing -> Text(
                    "Turns off by itself at ${plan.wakeAt?.fmt(clock)}. If it does, the alarms work.",
                )
                unavailable != null -> Text(
                    if (unavailable.reason == WindowResult.Reason.NO_SUNSET) {
                        "Shabbat times can't be calculated for ${ui.placeName} right now: " +
                            "the sun doesn't set. Shabbat Silent won't switch automatically."
                    } else {
                        "No upcoming Shabbat found. This shouldn't happen; please report it."
                    },
                )
                window == null -> {}
                plan.active && !on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM ->
                    Text("You turned it off. It stays off until havdalah at ${window.end.fmt(dayTime)}.")
                plan.active -> Text("Until havdalah: ${window.end.fmt(dayTime)}")
                else -> {
                    if (!ui.automatic) Text("Automatic switching is off.")
                    Text("Next Shabbat", fontWeight = FontWeight.Bold)
                    Text("Candle lighting: ${window.start.fmt(dayTime)}")
                    Text("Havdalah: ${window.end.fmt(dayTime)}")
                }
            }
            if (window?.havdalahFallback == true) {
                Text(
                    "It doesn't get fully dark here this time of year, so havdalah is " +
                        "72 minutes after sunset.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text("Times for ${ui.placeName}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun AccessCard() {
    val context = LocalContext.current
    // Android 15+ calls this permission "Modes access"; older versions "Do Not Disturb access".
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        "Modes access"
    } else {
        "Do Not Disturb access"
    }
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
private fun ExactAlarmCard() {
    val context = LocalContext.current
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Allow exact timing", fontWeight = FontWeight.Bold)
            Text(
                "Without the \"Alarms & reminders\" permission, Android can delay the switch. " +
                    "Shabbat Silent then turns on 10 minutes early to be safe, and may turn off late.",
            )
            Button(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri()),
                )
            }) { Text("Allow alarms & reminders") }
        }
    }
}

@Composable
private fun AutomaticCard(automatic: Boolean, onChange: (Boolean) -> Unit) {
    Card {
        Row(Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Switch automatically", fontWeight = FontWeight.Bold)
                Text(
                    "Turn off when you want your phone on over Shabbat, for example when travelling.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.size(12.dp))
            Switch(checked = automatic, onCheckedChange = onChange)
        }
    }
}

@Composable
private fun TestCard(testing: Boolean, onTest: (Boolean) -> Unit) {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Test", fontWeight = FontWeight.Bold)
            Text(
                "Turns the mode on now and off again after 2 minutes using the same alarms as " +
                    "on Friday. You can leave the app; check the status bar.",
                style = MaterialTheme.typography.bodySmall,
            )
            if (testing) {
                OutlinedButton(onClick = { onTest(false) }) { Text("Stop test") }
            } else {
                Button(onClick = { onTest(true) }) { Text("Test for 2 minutes") }
            }
        }
    }
}
