package app.shabbatsilent

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.shabbatsilent.engine.Havdalah
import app.shabbatsilent.engine.Place
import app.shabbatsilent.engine.Settings
import app.shabbatsilent.engine.ShabbatWindows
import app.shabbatsilent.engine.Spelling
import app.shabbatsilent.engine.YomTovDays
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** "18 min before sunset · ends at 8.5° · early Shabbat 19:00", the rule behind the times. */
fun customsSummary(settings: Settings, place: Place?, h24: Boolean): String = buildList {
    val minutes = place?.let { ShabbatWindows.candleLightingMinutes(it, settings) } ?: settings.candleLightingMinutes ?: 18
    add("$minutes min before sunset")
    add("ends " + havdalahShort(settings.havdalah))
    if (settings.extraMinutesAfter > 0) add("+${settings.extraMinutesAfter} min")
    settings.earlyShabbat?.let { add("early Shabbat ${timeText(it, h24)}") }
    if (!settings.includeYomTov) add("not on Yom Tov")
    when (settings.yomTovDays) {
        YomTovDays.ONE -> add("one day Yom Tov")
        YomTovDays.TWO -> add("two days Yom Tov")
        YomTovDays.AUTOMATIC -> {}
    }
}.joinToString(" · ")

private fun havdalahShort(h: Havdalah) = when (h) {
    is Havdalah.Degrees -> "at ${degreesText(h.degrees)}"
    is Havdalah.Minutes -> "${h.minutes} min after sunset"
}

private fun degreesText(d: Double) = if (d == 7.083) "7.08°" else "${d.toString().removeSuffix(".0")}°"

private fun timeText(t: LocalTime, h24: Boolean): String =
    t.format(DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "h:mm a"))

@Composable
fun CustomsCard(summary: String, onOpen: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Times and customs", fontWeight = FontWeight.Bold)
                Text(summary, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onOpen) { Text("Change") }
        }
    }
}

private val CANDLE_CHOICES = listOf(15, 18, 20, 22, 24, 30, 40)
private val MARGIN_CHOICES = listOf(0, 5, 10, 15)
private val EARLY_CHOICES = listOf(LocalTime.of(19, 0), LocalTime.of(19, 15), LocalTime.of(19, 30), LocalTime.of(20, 0))

/** Full-screen settings. Every change is saved straight away through [onChange]. */
@Composable
fun CustomsScreen(settings: Settings, earlyTime: LocalTime, onChange: (Settings) -> Unit, onDismiss: () -> Unit) {
    val h24 = DateFormat.is24HourFormat(LocalContext.current)
    var askMinutes by remember { mutableStateOf<MinutesQuestion?>(null) }
    var askTime by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().fillMaxSize()) {
                Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Times and customs", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Done") }
                }
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        "Follow your community's times. Changes made during Shabbat never end it early: " +
                            "anything shorter applies from next week.",
                        style = MaterialTheme.typography.bodySmall,
                    )

                    // 1. Candle lighting
                    Section("Candle lighting")
                    Choice("Automatic: 18 minutes before sunset, 40 in Jerusalem", settings.candleLightingMinutes == null) {
                        onChange(settings.copy(candleLightingMinutes = null))
                    }
                    CANDLE_CHOICES.forEach { m ->
                        Choice("$m minutes before sunset", settings.candleLightingMinutes == m) {
                            onChange(settings.copy(candleLightingMinutes = m))
                        }
                    }
                    val customCandles = settings.candleLightingMinutes?.takeIf { it !in CANDLE_CHOICES }
                    Choice(customCandles?.let { "Other: $it minutes" } ?: "Other…", customCandles != null) {
                        askMinutes = MinutesQuestion("Minutes before sunset", customCandles ?: 18, 0..120) {
                            onChange(settings.copy(candleLightingMinutes = it))
                        }
                    }

                    // 2. End of Shabbat
                    Section("End of Shabbat")
                    Havdalah.CHOICES.forEach { h ->
                        Choice(havdalahLabel(h), settings.havdalah == h) { onChange(settings.copy(havdalah = h)) }
                    }
                    val customEnd = (settings.havdalah as? Havdalah.Minutes)?.takeIf { it !in Havdalah.CHOICES }
                    Choice(customEnd?.let { "Other: ${it.minutes} minutes after sunset" } ?: "Other…", customEnd != null) {
                        askMinutes = MinutesQuestion("Minutes after sunset", customEnd?.minutes ?: 60, 20..180) {
                            onChange(settings.copy(havdalah = Havdalah.Minutes(it)))
                        }
                    }

                    // 3. Safety margin
                    Section("Extra quiet time after Shabbat ends")
                    MARGIN_CHOICES.forEach { m ->
                        Choice(if (m == 0) "None" else "$m minutes", settings.extraMinutesAfter == m) {
                            onChange(settings.copy(extraMinutesAfter = m))
                        }
                    }
                    val customMargin = settings.extraMinutesAfter.takeIf { it !in MARGIN_CHOICES }
                    Choice(customMargin?.let { "Other: $it minutes" } ?: "Other…", customMargin != null) {
                        askMinutes = MinutesQuestion("Extra minutes", customMargin ?: 20, 0..120) {
                            onChange(settings.copy(extraMinutesAfter = it))
                        }
                    }

                    // 4. Early Shabbat
                    Section("Early Shabbat")
                    Toggle(
                        "Start Shabbat early on Friday",
                        "If candle lighting is later than this time, silence starts at this time instead. " +
                            "Fridays only, not before Yom Tov. Stays on until you switch it off.",
                        settings.earlyShabbat != null,
                    ) { on -> onChange(settings.copy(earlyShabbat = if (on) earlyTime else null)) }
                    if (settings.earlyShabbat != null) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EARLY_CHOICES.forEach { t ->
                                FilterChip(
                                    selected = settings.earlyShabbat == t,
                                    onClick = { onChange(settings.copy(earlyShabbat = t)) },
                                    label = { Text(timeText(t, h24)) },
                                )
                            }
                            val other = settings.earlyShabbat.takeIf { it !in EARLY_CHOICES }
                            FilterChip(
                                selected = other != null,
                                onClick = { askTime = true },
                                label = { Text(other?.let { timeText(it, h24) } ?: "Other…") },
                            )
                        }
                    }

                    // 5. Yom Tov
                    Section("Yom Tov")
                    Toggle("Silence on Yom Tov", null, settings.includeYomTov) { onChange(settings.copy(includeYomTov = it)) }
                    Choice("Days of Yom Tov: automatic (one in Israel, two elsewhere)", settings.yomTovDays == YomTovDays.AUTOMATIC) {
                        onChange(settings.copy(yomTovDays = YomTovDays.AUTOMATIC))
                    }
                    Choice("Always one day", settings.yomTovDays == YomTovDays.ONE) {
                        onChange(settings.copy(yomTovDays = YomTovDays.ONE))
                    }
                    Choice("Always two days (for example, visiting Israel)", settings.yomTovDays == YomTovDays.TWO) {
                        onChange(settings.copy(yomTovDays = YomTovDays.TWO))
                    }

                    // 6. Names
                    Section("Names")
                    Choice("Shabbat Mikeitz, Sukkot", settings.spelling == Spelling.MODERN) {
                        onChange(settings.copy(spelling = Spelling.MODERN))
                    }
                    Choice("Shabbos Mikeitz, Succos", settings.spelling == Spelling.ASHKENAZI) {
                        onChange(settings.copy(spelling = Spelling.ASHKENAZI))
                    }
                    Toggle("Show special Shabbatot", "For example (Chanukah), (Shekalim), (Hagadol).", settings.specialShabbatTags) {
                        onChange(settings.copy(specialShabbatTags = it))
                    }
                    Spacer(Modifier.size(24.dp))
                }
            }
        }
    }

    askMinutes?.let { q -> MinutesDialog(q, onDone = { askMinutes = null }) }
    if (askTime) {
        TimeDialog(settings.earlyShabbat ?: earlyTime, h24, onPick = { onChange(settings.copy(earlyShabbat = it)) }, onDone = { askTime = false })
    }
}

private fun havdalahLabel(h: Havdalah): String = when (h) {
    Havdalah.Degrees(8.5) -> "Sun 8.5° below the horizon (common)"
    Havdalah.Degrees(7.083) -> "Sun 7.08° below the horizon (three small stars, earlier)"
    Havdalah.Degrees(16.1) -> "Sun 16.1° below the horizon (Rabbeinu Tam by the sun)"
    Havdalah.Minutes(72) -> "72 minutes after sunset (Rabbeinu Tam)"
    is Havdalah.Minutes -> "${h.minutes} minutes after sunset"
    is Havdalah.Degrees -> "Sun ${degreesText(h.degrees)} below the horizon"
}

@Composable
private fun Section(title: String) {
    HorizontalDivider(Modifier.padding(top = 12.dp, bottom = 4.dp))
    Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onClick).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun Toggle(label: String, description: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label)
            if (description != null) Text(description, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.size(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

private class MinutesQuestion(val title: String, val initial: Int, val range: IntRange, val onAnswer: (Int) -> Unit)

@Composable
private fun MinutesDialog(q: MinutesQuestion, onDone: () -> Unit) {
    var text by remember { mutableStateOf(q.initial.toString()) }
    val value = text.toIntOrNull()?.takeIf { it in q.range }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(q.title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(3) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                supportingText = { Text("${q.range.first} to ${q.range.last} minutes") },
                isError = value == null,
            )
        },
        confirmButton = { TextButton(onClick = { value?.let(q.onAnswer); onDone() }, enabled = value != null) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

@Composable
private fun TimeDialog(initial: LocalTime, h24: Boolean, onPick: (LocalTime) -> Unit, onDone: () -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, h24)
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Start Shabbat at") },
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)); onDone() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}
