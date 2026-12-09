package app.shabbatsilent

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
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

/**
 * Full-screen settings, laid out like system Settings: one row per setting showing its
 * current value; tapping opens a short list. Every change is saved straight away.
 */
@Composable
fun CustomsScreen(settings: Settings, earlyTime: LocalTime, onChange: (Settings) -> Unit, onDismiss: () -> Unit) {
    val h24 = DateFormat.is24HourFormat(LocalContext.current)
    var picking by remember { mutableStateOf<Picker?>(null) }
    var askMinutes by remember { mutableStateOf<MinutesQuestion?>(null) }
    var askTime by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().fillMaxSize()) {
                Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Times and customs", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Done") }
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(
                        "Follow your community's times. Changes made during Shabbat never end it early: " +
                            "anything shorter applies from next week.",
                        style = MaterialTheme.typography.bodySmall,
                    )

                    Section("Times")
                    val customCandles = settings.candleLightingMinutes?.takeIf { it !in CANDLE_CHOICES }
                    SettingRow("Candle lighting", candleLabel(settings.candleLightingMinutes)) {
                        val values = listOf<Int?>(null) + CANDLE_CHOICES
                        picking = Picker(
                            "Candle lighting",
                            values.map(::candleLabel) + (customCandles?.let { "Other: $it minutes" } ?: "Other…"),
                            selected = if (customCandles != null) values.size else values.indexOf(settings.candleLightingMinutes),
                        ) { i ->
                            if (i < values.size) {
                                onChange(settings.copy(candleLightingMinutes = values[i]))
                            } else {
                                askMinutes = MinutesQuestion("Minutes before sunset", customCandles ?: 18, 0..120) {
                                    onChange(settings.copy(candleLightingMinutes = it))
                                }
                            }
                        }
                    }
                    val customEnd = (settings.havdalah as? Havdalah.Minutes)?.takeIf { it !in Havdalah.CHOICES }
                    SettingRow("End of Shabbat", havdalahLabel(settings.havdalah)) {
                        val values = Havdalah.CHOICES
                        picking = Picker(
                            "End of Shabbat",
                            values.map(::havdalahLabel) + (customEnd?.let { "Other: ${it.minutes} minutes after sunset" } ?: "Other…"),
                            selected = if (customEnd != null) values.size else values.indexOf(settings.havdalah),
                        ) { i ->
                            if (i < values.size) {
                                onChange(settings.copy(havdalah = values[i]))
                            } else {
                                askMinutes = MinutesQuestion("Minutes after sunset", customEnd?.minutes ?: 60, 20..180) {
                                    onChange(settings.copy(havdalah = Havdalah.Minutes(it)))
                                }
                            }
                        }
                    }
                    val customMargin = settings.extraMinutesAfter.takeIf { it !in MARGIN_CHOICES }
                    SettingRow("Extra quiet time after Shabbat ends", marginLabel(settings.extraMinutesAfter)) {
                        picking = Picker(
                            "Extra quiet time",
                            MARGIN_CHOICES.map(::marginLabel) + (customMargin?.let { "Other: $it minutes" } ?: "Other…"),
                            selected = if (customMargin != null) MARGIN_CHOICES.size else MARGIN_CHOICES.indexOf(settings.extraMinutesAfter),
                        ) { i ->
                            if (i < MARGIN_CHOICES.size) {
                                onChange(settings.copy(extraMinutesAfter = MARGIN_CHOICES[i]))
                            } else {
                                askMinutes = MinutesQuestion("Extra minutes", customMargin ?: 20, 0..120) {
                                    onChange(settings.copy(extraMinutesAfter = it))
                                }
                            }
                        }
                    }

                    Section("Early Shabbat")
                    Toggle(
                        "Start Shabbat early on Friday",
                        "If candle lighting is later than your time, silence starts at your time. " +
                            "Fridays only, not before Yom Tov. Stays on until you switch it off.",
                        settings.earlyShabbat != null,
                    ) { on -> onChange(settings.copy(earlyShabbat = if (on) earlyTime else null)) }
                    settings.earlyShabbat?.let { early ->
                        val other = early.takeIf { it !in EARLY_CHOICES }
                        SettingRow("Start at", timeText(early, h24)) {
                            picking = Picker(
                                "Start Shabbat at",
                                EARLY_CHOICES.map { timeText(it, h24) } + (other?.let { "Other: ${timeText(it, h24)}" } ?: "Other…"),
                                selected = if (other != null) EARLY_CHOICES.size else EARLY_CHOICES.indexOf(early),
                            ) { i ->
                                if (i < EARLY_CHOICES.size) onChange(settings.copy(earlyShabbat = EARLY_CHOICES[i])) else askTime = true
                            }
                        }
                    }

                    Section("Yom Tov")
                    Toggle("Silence on Yom Tov", null, settings.includeYomTov) { onChange(settings.copy(includeYomTov = it)) }
                    SettingRow("Days of Yom Tov", yomTovLabel(settings.yomTovDays)) {
                        val values = YomTovDays.entries
                        picking = Picker("Days of Yom Tov", values.map(::yomTovLabel), values.indexOf(settings.yomTovDays)) { i ->
                            onChange(settings.copy(yomTovDays = values[i]))
                        }
                    }

                    Section("Names")
                    SettingRow("Spelling", spellingLabel(settings.spelling)) {
                        val values = Spelling.entries
                        picking = Picker("Spelling", values.map(::spellingLabel), values.indexOf(settings.spelling)) { i ->
                            onChange(settings.copy(spelling = values[i]))
                        }
                    }
                    Toggle("Show special Shabbatot", "For example (Chanukah), (Shekalim), (Hagadol).", settings.specialShabbatTags) {
                        onChange(settings.copy(specialShabbatTags = it))
                    }
                    Spacer(Modifier.size(24.dp))
                }
            }
        }
    }

    picking?.let { p -> PickerDialog(p, onDone = { picking = null }) }
    askMinutes?.let { q -> MinutesDialog(q, onDone = { askMinutes = null }) }
    if (askTime) {
        TimeDialog(settings.earlyShabbat ?: earlyTime, h24, onPick = { onChange(settings.copy(earlyShabbat = it)) }, onDone = { askTime = false })
    }
}

private fun candleLabel(minutes: Int?) =
    if (minutes == null) "Automatic: 18 minutes before sunset, 40 in Jerusalem" else "$minutes minutes before sunset"

private fun marginLabel(minutes: Int) = if (minutes == 0) "None" else "$minutes minutes"

private fun yomTovLabel(d: YomTovDays) = when (d) {
    YomTovDays.AUTOMATIC -> "Automatic: one in Israel, two elsewhere"
    YomTovDays.ONE -> "Always one day"
    YomTovDays.TWO -> "Always two days (for example, visiting Israel)"
}

private fun spellingLabel(s: Spelling) = when (s) {
    Spelling.MODERN -> "Shabbat Mikeitz, Sukkot"
    Spelling.ASHKENAZI -> "Shabbos Mikeitz, Succos"
}

/** A list to choose one from; choosing closes it. */
private class Picker(val title: String, val labels: List<String>, val selected: Int, val onPick: (Int) -> Unit)

@Composable
private fun PickerDialog(p: Picker, onDone: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(p.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                p.labels.forEachIndexed { i, label ->
                    Choice(label, i == p.selected) { onDone(); p.onPick(i) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

@Composable
private fun SettingRow(title: String, value: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp)) {
        Text(title)
        Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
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
