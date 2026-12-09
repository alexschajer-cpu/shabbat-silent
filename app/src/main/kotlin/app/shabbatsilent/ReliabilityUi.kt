package app.shabbatsilent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.shabbatsilent.engine.Problem

/**
 * Optional phone settings that make switching more dependable, with short answers to the
 * questions behind them. Nothing here is needed to get started.
 */
@Composable
fun ReliabilityScreen(problems: List<Problem>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().fillMaxSize()) {
                Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Reliability", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Done") }
                }
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Text(
                        "Shabbat Silent works without these. They help on phones that are strict " +
                            "about apps running in the background, and if anything goes wrong the " +
                            "app tells you.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Item(
                        title = "Alarms & reminders",
                        why = "Lets Shabbat mode turn on at the exact minute of candle lighting. " +
                            "Without it, Shabbat Silent turns on 10 minutes early to be safe and may turn off late.",
                        done = Problem.InexactAlarms !in problems,
                        doneLabel = "Allowed",
                        action = "Allow",
                    ) { AppHealth.openExactAlarms(context) }
                    Item(
                        title = "Pause app activity if unused",
                        why = "If you don't open Shabbat Silent for a few months, Android may pause it, " +
                            "which stops it switching. Turn this off to prevent that, or just open the app now and then.",
                        done = Problem.MayBePaused !in problems,
                        doneLabel = "Off",
                        action = "Turn off",
                    ) { AppHealth.openUnusedAppSettings(context) }
                    Item(
                        title = "Battery: Unrestricted",
                        why = "Some phones (Samsung and Xiaomi especially) put apps to sleep to save " +
                            "battery, which can stop their alarms. In App info, tap Battery (or App battery " +
                            "usage) and choose Unrestricted. It doesn't use more battery: Shabbat Silent " +
                            "does almost nothing in the background.",
                        done = Problem.BatteryOptimised !in problems,
                        doneLabel = "Unrestricted",
                        action = "Open App info",
                    ) { AppHealth.appInfo(context) }

                    Text("Questions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Faq(
                        "Do I need to change these?",
                        "Usually not. Run the 2-minute test: if the mode turns off by itself, the alarms work on your phone.",
                    )
                    Faq(
                        "How will I know if something goes wrong?",
                        "If an alarm is missed or late, or your phone stops the app running in the background, " +
                            "Shabbat Silent shows a red card on the main screen and, if notifications are on, sends one. " +
                            "It never notifies you during Shabbat.",
                    )
                    Faq(
                        "Can it guarantee my phone is silenced?",
                        "No app can if the phone shuts it down completely. These settings make that much less likely.",
                    )
                }
            }
        }
    }
}

@Composable
private fun Item(title: String, why: String, done: Boolean, doneLabel: String, action: String, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold)
        Text(why, style = MaterialTheme.typography.bodySmall)
        if (done) {
            Text("✓ $doneLabel", color = MaterialTheme.colorScheme.primary)
        } else {
            OutlinedButton(onClick = onClick) { Text(action) }
        }
    }
}

@Composable
private fun Faq(question: String, answer: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(question, fontWeight = FontWeight.SemiBold)
        Text(answer, style = MaterialTheme.typography.bodySmall)
    }
}
