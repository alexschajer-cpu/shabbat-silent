package app.shabbatsilent

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.shabbatsilent.engine.Plan
import app.shabbatsilent.engine.Problem
import app.shabbatsilent.engine.Settings as MinhagSettings
import app.shabbatsilent.engine.WindowResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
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
    val automatic: Boolean,
    /** The mode's real state, from the system (Android 15+), else what the app last set. */
    val modeOn: Boolean,
    val plan: Plan,
    val placeName: String?,
    val placeSource: AppPrefs.PlaceSource?,
    val placeUpdated: Instant?,
    /** Set when the active window was calculated for a place other than the current one. */
    val lockedPlaceName: String?,
    val zoneMismatch: Boolean,
    val offerTravelReminders: Boolean,
    /** "Allow Shabbat mode" is switched off in system settings. */
    val disabledInSettings: Boolean,
    val log: List<EventLog.Entry>,
    /** The coming or current window's name, e.g. "Shabbat Mikeitz". */
    val title: String,
    val settings: MinhagSettings,
    val earlyTime: LocalTime,
    /** The rule behind the times, e.g. "18 min before sunset · ends at 8.5°". */
    val customs: String,
    /** What may stop the phone being silenced on time. */
    val problems: List<Problem>,
    /** The user chose "Not now" on the run-on-time step. */
    val setupSkipped: Boolean,
) {
    /** Settings that keep the app switching on time aren't set yet. */
    val needsSetup: Boolean
        get() = problems.any { it in Problem.SETUP }

    /** On, but not because of Shabbat Silent: someone turned it on in Quick Settings. */
    val manuallyOn: Boolean
        get() = modeOn && !plan.active && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    /** Should be on, but someone turned it off in Quick Settings. */
    val manuallyOff: Boolean
        get() = !modeOn && plan.active && !disabledInSettings &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
}

/** @param apply also bring the system in line (switch the mode, set the alarm). */
private fun load(context: Context, apply: Boolean): UiState {
    val plan = if (apply) Scheduler.run(context, Scheduler.Trigger.APP) else Scheduler.plan(context)
    val prefs = AppPrefs(context)
    val place = prefs.place
    return UiState(
        hasAccess = ShabbatMode(context).hasAccess,
        automatic = prefs.automatic,
        modeOn = ShabbatMode(context).isActive,
        log = EventLog(context).entries(),
        title = Scheduler.title(context, plan),
        settings = prefs.settings,
        earlyTime = prefs.earlyShabbatTime,
        customs = customsSummary(prefs.settings, place, DateFormat.is24HourFormat(context)),
        plan = plan,
        placeName = place?.name,
        placeSource = prefs.placeSource,
        placeUpdated = prefs.placeUpdated,
        lockedPlaceName = prefs.lockedPlaceName?.takeIf { plan.active && it != place?.name },
        zoneMismatch = TravelNotifier.mismatch(context),
        offerTravelReminders = place != null && !TravelNotifier.canNotify(context) && !prefs.travelRemindersDismissed,
        disabledInSettings = ShabbatMode(context).disabledInSettings,
        problems = AppHealth.problems(context),
        setupSkipped = prefs.setupSkipped,
    )
}

@Composable
private fun MainScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Read only here; the resume effect below brings the system in line.
    var ui by remember { mutableStateOf(load(context, apply = false)) }
    var locating by remember { mutableStateOf(false) }
    var locationError by remember { mutableStateOf<String?>(null) }
    var pickingCity by remember { mutableStateOf(false) }
    var editingCustoms by remember { mutableStateOf(false) }

    fun reload() {
        ui = load(context, apply = true)
        TravelNotifier.check(context)
    }

    fun locate() {
        if (locating) return
        locating = true
        locationError = null
        scope.launch {
            when (val r = LocationFinder.find(context)) {
                is LocationFinder.Result.Found -> AppPrefs(context).setPlace(r.place, AppPrefs.PlaceSource.CURRENT_LOCATION)
                LocationFinder.Result.NoPermission -> locationError = "Location permission is off. Choose your city instead."
                LocationFinder.Result.LocationOff -> locationError = "Location is turned off on this phone. Turn it on, or choose your city."
                LocationFinder.Result.Failed -> locationError = "Couldn't get your location. Choose your city instead."
            }
            locating = false
            reload()
        }
    }

    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) locate() else locationError = "No problem. Choose your city instead."
    }
    fun useMyLocation() {
        if (LocationFinder.hasPermission(context)) locate()
        else locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (!it) AppPrefs(context).travelRemindersDismissed = true
        reload()
    }

    // Re-plan whenever the app comes to the front (for example after granting a permission).
    // If times follow the user's location, refresh it, at most every 5 minutes.
    LifecycleResumeEffect(Unit) {
        ShabbatMode(context).ensureRule()
        reload()
        val prefs = AppPrefs(context)
        val stale = prefs.placeUpdated?.isBefore(Instant.now().minus(Duration.ofMinutes(5))) ?: true
        if (prefs.placeSource == AppPrefs.PlaceSource.CURRENT_LOCATION && LocationFinder.hasPermission(context) &&
            (stale || TravelNotifier.mismatch(context))
        ) locate()
        onPauseOrDispose { }
    }
    // Keep the screen current while it's visible, including changes made from Quick Settings.
    // Stops when the app is in the background.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(2_000)
                ui = load(context, apply = false)
            }
        }
    }

    if (editingCustoms) {
        CustomsScreen(
            settings = ui.settings,
            earlyTime = ui.earlyTime,
            onChange = { AppPrefs(context).settings = it; reload() },
            onDismiss = { editingCustoms = false },
        )
    }
    if (pickingCity) {
        CityPicker(
            onPick = { city ->
                AppPrefs(context).setPlace(city.toPlace(), AppPrefs.PlaceSource.CITY)
                pickingCity = false
                locationError = null
                reload()
            },
            onDismiss = { pickingCity = false },
        )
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
            return@Column
        }
        if (Problem.ModeDeleted in ui.problems) {
            ModeDeletedCard(
                onRestore = { ShabbatMode(context).restore(); reload() },
                onStop = { AppPrefs(context).automatic = false; reload() },
            )
        }
        HeldUpCard(ui.problems, onDismiss = { AppHealth.dismissNotices(context); reload() })
        if (ui.needsSetup && !ui.setupSkipped) {
            RunOnTimeCard(ui.problems, onSkip = { AppPrefs(context).setupSkipped = true; reload() })
            return@Column
        }
        if (ui.zoneMismatch && ui.placeName != null && !locating) {
            TravelCard(
                ui.placeName!!,
                preferCity = ui.placeSource == AppPrefs.PlaceSource.CITY,
                onUseLocation = ::useMyLocation,
                onChooseCity = { pickingCity = true },
            )
        }
        if (ui.disabledInSettings) DisabledInSettingsCard()
        if (ui.placeName != null) {
            AutomaticCard(ui.automatic) {
                AppPrefs(context).automatic = it
                // Switching on is a clear request, so a deleted mode comes back.
                if (it) ShabbatMode(context).restore()
                reload()
            }
            StatusCard(ui)
        }
        PlaceCard(
            placeName = ui.placeName,
            source = ui.placeSource,
            updated = ui.placeUpdated,
            locating = locating,
            error = locationError,
            onUseLocation = ::useMyLocation,
            onChooseCity = { pickingCity = true },
        )
        if (ui.placeName == null) return@Column
        CustomsCard(ui.customs) { editingCustoms = true }

        if (ui.offerTravelReminders) {
            TravelRemindersCard(
                onEnable = {
                    // Only offered on Android 13+; earlier versions don't need the permission.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onDismiss = { AppPrefs(context).travelRemindersDismissed = true; reload() },
            )
        }
        if (ui.needsSetup) RunOnTimeCard(ui.problems, onSkip = null)
        OutlinedButton(onClick = { ShabbatMode(context).openSettings(context) }) {
            Text("Choose who can reach you")
        }
        TestCard(ui.plan.testing) { start ->
            AppPrefs(context).testUntil = if (start) Instant.now().plus(Duration.ofMinutes(2)) else null
            EventLog(context).add(if (start) "Test started" else "Test stopped")
            reload()
        }
        RecentActivity(ui.log)
        VersionFooter()
    }
}

@Composable
private fun RecentActivity(entries: List<EventLog.Entry>) {
    if (entries.isEmpty()) return
    val logTime = formats().logTime
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        TextButton(onClick = { open = !open }) {
            Text(if (open) "Hide recent activity" else "Recent activity")
        }
        if (open) {
            entries.forEach { e ->
                Text(
                    "${e.at.fmt(logTime)}  ${e.text}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun VersionFooter() {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
    }
    Text(
        "Shabbat Silent ${version ?: ""}".trim(),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
}

/** Formats that follow the phone's 12/24-hour setting. */
private class Formats(h24: Boolean) {
    val dayTime: DateTimeFormatter = DateTimeFormatter.ofPattern(if (h24) "EEE d MMM, HH:mm" else "EEE d MMM, h:mm a")
    val clock: DateTimeFormatter = DateTimeFormatter.ofPattern(if (h24) "HH:mm:ss" else "h:mm:ss a")
    val logTime: DateTimeFormatter = DateTimeFormatter.ofPattern(if (h24) "EEE HH:mm:ss" else "EEE h:mm:ss a")
}

@Composable
private fun formats(): Formats {
    val context = LocalContext.current
    return Formats(DateFormat.is24HourFormat(context))
}
private fun Instant.fmt(f: DateTimeFormatter) = f.withZone(ZoneId.systemDefault()).format(this)

@Composable
private fun StatusCard(ui: UiState) {
    val f = formats()
    val dayTime = f.dayTime
    val clock = f.clock
    val plan = ui.plan
    val window = plan.window
    val unavailable = plan.unavailable
    val on = ui.modeOn
    val colors = if (on) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    else CardDefaults.cardColors()
    Card(colors = colors, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val title = when {
                plan.testing -> "Test running"
                unavailable != null -> "Shabbat times"
                else -> ui.title
            }
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            when {
                plan.testing && !on -> Text(
                    "The test runs until ${plan.wakeAt?.fmt(clock)}, but the mode is off: Android " +
                        "didn't let Shabbat Silent turn it on. Check Recent activity below.",
                )
                plan.testing -> Text(
                    "Shabbat mode is on until ${plan.wakeAt?.fmt(clock)}. If it turns off by itself, " +
                        "the alarms work.",
                )
                unavailable != null -> Text(
                    if (unavailable.reason == WindowResult.Reason.NO_PLACE) {
                        "Choose your location below to get Shabbat times."
                    } else if (unavailable.reason == WindowResult.Reason.NO_SUNSET) {
                        "Shabbat times can't be calculated for ${ui.placeName} right now: " +
                            "the sun doesn't set. Shabbat Silent won't switch automatically."
                    } else {
                        "No upcoming Shabbat found. This shouldn't happen; please report it."
                    },
                )
                window == null -> {}
                ui.manuallyOff -> Text(
                    "You turned Shabbat mode off. It stays off until ${window.end.fmt(dayTime)}.",
                )
                plan.active -> Text("Shabbat mode is on until ${window.end.fmt(dayTime)}")
                else -> {
                    if (ui.manuallyOn) {
                        Text(
                            "Shabbat mode is on because it was turned on by hand. To turn it off, " +
                                "tap it in Quick Settings.",
                        )
                    }
                    if (window.earlyStart) Text("Silent from: ${window.start.fmt(dayTime)} (early Shabbat)")
                    Text("Candle lighting: ${window.candleLighting.fmt(dayTime)}")
                    val margin = ui.settings.extraMinutesAfter.toLong()
                    Text("Havdalah: ${window.end.minus(Duration.ofMinutes(margin)).fmt(dayTime)}")
                    if (margin > 0) Text("Silent until: ${window.end.fmt(dayTime)}")
                }
            }
            if (window?.havdalahFallback == true) {
                Text(
                    "It doesn't get fully dark here this time of year, so havdalah is " +
                        "72 minutes after sunset.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (ui.lockedPlaceName != null) {
                Text(
                    "These are the times for ${ui.lockedPlaceName}, where this Shabbat started. " +
                        "The times for ${ui.placeName} apply from after havdalah.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun DisabledInSettingsCard() {
    val context = LocalContext.current
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Shabbat mode is switched off in Settings", fontWeight = FontWeight.Bold)
            Text(
                "\"Allow Shabbat mode\" is off in your phone's Modes settings, so Shabbat Silent " +
                    "can't turn it on. Switch it back on to use Shabbat Silent.",
            )
            Button(onClick = { ShabbatMode(context).openSettings(context) }) { Text("Open mode settings") }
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
                context.openFirst(
                    Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS),
                    context.appDetailsIntent(),
                    Intent(Settings.ACTION_SETTINGS),
                )
            }) { Text("Allow $permission") }
        }
    }
}

/**
 * Two phone settings that keep the switching on time. A setup step until the user chooses
 * "Not now" ([onSkip] set); after that a reminder further down.
 */
@Composable
private fun RunOnTimeCard(problems: List<Problem>, onSkip: (() -> Unit)?) {
    val context = LocalContext.current
    val inexact = Problem.InexactAlarms in problems
    val mayBePaused = Problem.MayBePaused in problems
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Make sure it switches on time", fontWeight = FontWeight.Bold)
            SetupItem(
                title = "Alarms & reminders",
                text = "Lets Shabbat mode turn on at the exact minute of candle lighting. Without " +
                    "it, Android can delay the switch, so Shabbat Silent turns on 10 minutes early " +
                    "instead and may turn off late.",
                done = !inexact,
                doneLabel = "Allowed",
                action = "Allow",
                onClick = { AppHealth.openExactAlarms(context) },
            )
            SetupItem(
                title = "Pause app activity if unused",
                text = "Turn this off. Otherwise, if you don't open Shabbat Silent for a few months, " +
                    "Android pauses it and it stops switching.",
                done = !mayBePaused,
                doneLabel = "Turned off",
                action = "Turn off",
                onClick = { AppHealth.openUnusedAppSettings(context) },
            )
            SetupItem(
                title = "Battery: Unrestricted",
                text = "Some phones put apps to sleep to save battery, which stops their alarms. " +
                    "Open App info, tap Battery (or App battery usage) and choose Unrestricted. " +
                    "Shabbat Silent does almost nothing in the background, so this doesn't use " +
                    "more battery.",
                done = Problem.BatteryOptimised !in problems,
                doneLabel = "Unrestricted",
                action = "Open App info",
                onClick = { AppHealth.appInfo(context) },
            )
            if (onSkip != null) TextButton(onClick = onSkip) { Text("Not now") }
        }
    }
}

@Composable
private fun SetupItem(title: String, text: String, done: Boolean, doneLabel: String, action: String, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold)
        if (done) {
            Text("✓ $doneLabel", color = MaterialTheme.colorScheme.primary)
        } else {
            Text(text, style = MaterialTheme.typography.bodySmall)
            Button(onClick = onClick) { Text(action) }
        }
    }
}

@Composable
private fun ModeDeletedCard(onRestore: () -> Unit, onStop: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Shabbat mode was deleted", fontWeight = FontWeight.Bold)
            Text(
                "Shabbat Silent can't silence your phone without it. Restore it to keep going " +
                    "(you'll need to choose who can reach you again), or stop silencing on Shabbat.",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onRestore) { Text("Restore") }
                TextButton(onClick = onStop) { Text("Stop silencing") }
            }
        }
    }
}

/** The phone has stopped, or is stopping, the app working in the background. */
@Composable
private fun HeldUpCard(problems: List<Problem>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val shown = problems.filter {
        it == Problem.BackgroundRestricted || it is Problem.Stalled || it is Problem.AlarmLate
    }
    if (shown.isEmpty()) return
    val notices = shown.any { it is Problem.Stalled || it is Problem.AlarmLate }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Your phone is holding Shabbat Silent back", fontWeight = FontWeight.Bold)
            shown.forEach { Text(AppHealth.describe(context, it)) }
            Text(
                "To fix it, open App info, tap Battery (or App battery usage) and choose " +
                    "Unrestricted.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { AppHealth.appInfo(context) }) { Text("Open App info") }
                if (notices) TextButton(onClick = onDismiss) { Text("OK") }
            }
        }
    }
}

@Composable
private fun AutomaticCard(automatic: Boolean, onChange: (Boolean) -> Unit) {
    Card {
        Row(Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Silence phone on Shabbat", fontWeight = FontWeight.Bold)
                Text(
                    if (automatic) {
                        "Shabbat mode turns on at candle lighting and off at havdalah."
                    } else {
                        "Off. Your phone won't be silenced on Shabbat until you turn this back on."
                    },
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
