package app.shabbatsilent

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
            ShabbatTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { MainScreen() }
            }
        }
    }
}

/** Everything the screen shows, read in one go so the screen can't show a stale mix. */
internal data class UiState(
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
) {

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
    var showReliability by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
    }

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
    if (showLog) RecentActivityScreen(ui.log) { showLog = false }
    if (showAbout) AboutScreen(version) { showAbout = false }
    if (showReliability) ReliabilityScreen(ui.problems, onDismiss = { showReliability = false })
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
        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Header()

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
            HeroCard(ui)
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

        if (Problem.InexactAlarms in ui.problems) ExactAlarmCard()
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
        AppCard(padding = false) {
            NavRow(
                R.drawable.ic_people, "Choose who can reach you",
                "People, apps and alarms that still get through",
            ) { ShabbatMode(context).openSettings(context) }
        }
        TestCard(ui.plan.testing) { start ->
            AppPrefs(context).testUntil = if (start) Instant.now().plus(Duration.ofMinutes(2)) else null
            EventLog(context).add(if (start) "Test started" else "Test stopped")
            reload()
        }
        RowGroup(
            listOf(
                { NavRow(R.drawable.ic_shield, "Reliability", "Phone settings and common questions") { showReliability = true } },
                { NavRow(R.drawable.ic_history, "Recent activity", "What the app did, and when") { showLog = true } },
                { NavRow(R.drawable.ic_info, "About", "Privacy, contact and licences") { showAbout = true } },
            ),
        )
        Text(
            "Shabbat Silent ${version ?: ""}".trim(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun Header() {
    Row(Modifier.padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(ShabbatMode.MODE_ICON), contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(36.dp),
        )
        Spacer(Modifier.size(12.dp))
        Text("Shabbat Silent", style = MaterialTheme.typography.headlineMedium)
    }
}

/** The app's log, newest first. */
@Composable
internal fun RecentActivityScreen(entries: List<EventLog.Entry>, onDismiss: () -> Unit) {
    val logTime = formats().logTime
    Page("Recent activity", onDismiss) {
        Text(
            "What Shabbat Silent did and what Android reported, newest first. Kept on your phone only.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AppCard {
            if (entries.isEmpty()) Text("Nothing yet.")
            entries.forEach { e ->
                Row {
                    Text(
                        e.at.fmt(logTime),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(112.dp),
                    )
                    Text(e.text, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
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

/** The card at the heart of the screen: this week's name and times, or what's happening now. */
@Composable
internal fun HeroCard(ui: UiState) {
    val f = formats()
    val brand = LocalBrand.current
    val plan = ui.plan
    val window = plan.window
    val unavailable = plan.unavailable
    val on = ui.modeOn
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape).background(heroBrush()).border(1.dp, brand.heroBorder, shape),
    ) {
        CompositionLocalProvider(LocalContentColor provides brand.onHero) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CandleGlow(lit = on)
                    Spacer(Modifier.size(14.dp))
                    Column(Modifier.weight(1f)) {
                        val label = when {
                            plan.testing -> null
                            on && plan.active -> "Shabbat mode is on"
                            on -> "On, turned on by hand"
                            else -> null
                        }
                        if (label != null) Text(label.uppercase(), style = SectionLabelStyle, color = brand.gold)
                        Text(
                            when {
                                plan.testing -> "Test running"
                                unavailable != null -> "Shabbat times"
                                else -> ui.title
                            },
                            style = MaterialTheme.typography.headlineMedium,
                        )
                    }
                }

                when {
                    plan.testing && !on -> Text(
                        "The test runs until ${plan.wakeAt?.fmt(f.clock)}, but the mode is off: Android " +
                            "didn't let Shabbat Silent turn it on. Check Recent activity.",
                    )
                    plan.testing -> Text(
                        "Shabbat mode is on until ${plan.wakeAt?.fmt(f.clock)}. If it turns off by itself, " +
                            "the alarms work.",
                    )
                    unavailable != null -> Text(
                        when (unavailable.reason) {
                            WindowResult.Reason.NO_PLACE -> "Choose your location below to get Shabbat times."
                            WindowResult.Reason.NO_SUNSET ->
                                "Shabbat times can't be calculated for ${ui.placeName} right now: " +
                                    "the sun doesn't set. Shabbat Silent won't switch automatically."
                            else -> "No upcoming Shabbat found. This shouldn't happen; please report it."
                        },
                    )
                    window == null -> {}
                    ui.manuallyOff -> Text("You turned Shabbat mode off. It stays off until ${window.end.fmt(f.dayTime)}.")
                    plan.active -> TimeRow(R.drawable.ic_mode_kiddush, "Silent until", window.end.fmt(f.dayTime))
                    else -> {
                        if (ui.manuallyOn) {
                            Text("Turned on by hand. To turn it off, tap Shabbat mode in Quick Settings.")
                        }
                        if (window.earlyStart) TimeRow(R.drawable.ic_clock, "Early Shabbat", window.start.fmt(f.dayTime))
                        TimeRow(R.drawable.ic_mode_candles, "Candle lighting", window.candleLighting.fmt(f.dayTime))
                        val margin = Duration.ofMinutes(ui.settings.extraMinutesAfter.toLong())
                        TimeRow(R.drawable.ic_mode_kiddush, "Havdalah", window.end.minus(margin).fmt(f.dayTime))
                        if (!margin.isZero) TimeRow(R.drawable.ic_clock, "Silent until", window.end.fmt(f.dayTime))
                    }
                }
                if (window?.havdalahFallback == true) {
                    Note("It doesn't get fully dark here this time of year, so havdalah is 72 minutes after sunset.")
                }
                if (ui.lockedPlaceName != null) {
                    Note(
                        "These are the times for ${ui.lockedPlaceName}, where this Shabbat started. " +
                            "The times for ${ui.placeName} apply from after havdalah.",
                    )
                }
            }
        }
    }
}

/** Two candles in a soft glow, brighter while the mode is on. */
@Composable
private fun CandleGlow(lit: Boolean) {
    val brand = LocalBrand.current
    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.matchParentSize().background(
                Brush.radialGradient(listOf(if (lit) brand.glow else brand.glow.copy(alpha = brand.glow.alpha * 0.5f), Color.Transparent)),
            ),
        )
        Icon(painterResource(ShabbatMode.MODE_ICON), contentDescription = null, tint = brand.gold, modifier = Modifier.size(42.dp))
    }
}

@Composable
private fun TimeRow(@DrawableRes icon: Int, label: String, time: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, tint = LocalBrand.current.gold, modifier = Modifier.size(22.dp))
        Spacer(Modifier.size(12.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Pill(time)
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.8f))
}

/** A card for something that needs fixing: warning icon, title, text, then actions. */
@Composable
internal fun WarningCard(title: String, text: String, actions: @Composable RowScope.() -> Unit) {
    AppCard(tone = Tone.Warning) {
        IconRow(R.drawable.ic_warning, tint = MaterialTheme.colorScheme.error) {
            Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        }
        Text(text, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

@Composable
internal fun DisabledInSettingsCard() {
    val context = LocalContext.current
    WarningCard(
        "Shabbat mode is switched off in Settings",
        "\"Allow Shabbat mode\" is off in your phone's Modes settings, so Shabbat Silent can't turn it " +
            "on. Switch it back on to use Shabbat Silent.",
    ) { Button(onClick = { ShabbatMode(context).openSettings(context) }) { Text("Open mode settings") } }
}

@Composable
internal fun AccessCard() {
    val context = LocalContext.current
    // Android 15+ calls this permission "Modes access"; older versions "Do Not Disturb access".
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        "Modes access"
    } else {
        "Do Not Disturb access"
    }
    AppCard(tone = Tone.Accent) {
        IconRow(R.drawable.ic_moon) {
            Text("One permission needed", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        }
        Text(
            "To turn on a Shabbat mode at candle lighting and off at havdalah, Shabbat Silent needs " +
                "$permission. Turn on \"Allow ${permission.lowercase()}\" on the next screen.",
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

@Composable
internal fun ExactAlarmCard() {
    val context = LocalContext.current
    WarningCard(
        "Allow exact timing",
        "Without the \"Alarms & reminders\" permission, Android can delay the switch. Shabbat Silent " +
            "then turns on 10 minutes early to be safe, and may turn off late.",
    ) { Button(onClick = { AppHealth.openExactAlarms(context) }) { Text("Allow alarms & reminders") } }
}

@Composable
internal fun ModeDeletedCard(onRestore: () -> Unit, onStop: () -> Unit) {
    WarningCard(
        "Shabbat mode was deleted",
        "Shabbat Silent can't silence your phone without it. Restore it to keep going (you'll need to " +
            "choose who can reach you again), or stop silencing on Shabbat.",
    ) {
        Button(onClick = onRestore) { Text("Restore") }
        TextButton(onClick = onStop) { Text("Stop silencing") }
    }
}

/** The phone has stopped, or is stopping, the app working in the background. */
@Composable
internal fun HeldUpCard(problems: List<Problem>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val shown = problems.filter {
        it == Problem.BackgroundRestricted || it is Problem.Stalled || it is Problem.AlarmLate
    }
    if (shown.isEmpty()) return
    val notices = shown.any { it is Problem.Stalled || it is Problem.AlarmLate }
    WarningCard(
        "Your phone is holding Shabbat Silent back",
        shown.joinToString(" ") { AppHealth.describe(context, it) } +
            " To fix it, open App info, tap Battery (or App battery usage) and choose Unrestricted.",
    ) {
        Button(onClick = { AppHealth.appInfo(context) }) { Text("Open App info") }
        if (notices) TextButton(onClick = onDismiss) { Text("OK") }
    }
}

@Composable
internal fun AutomaticCard(automatic: Boolean, onChange: (Boolean) -> Unit) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Silence phone on Shabbat", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (automatic) {
                        "Shabbat mode turns on at candle lighting and off at havdalah."
                    } else {
                        "Off. Your phone won't be silenced on Shabbat until you turn this back on."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.size(12.dp))
            Switch(checked = automatic, onCheckedChange = onChange)
        }
    }
}

@Composable
internal fun TestCard(testing: Boolean, onTest: (Boolean) -> Unit) {
    AppCard {
        IconRow(R.drawable.ic_play) {
            Text("Test", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(
                "Turns the mode on now and off again after 2 minutes, using the same alarms as on " +
                    "Friday. You can leave the app; check the status bar.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(Modifier.padding(start = 42.dp)) {
            if (testing) {
                OutlinedButton(onClick = { onTest(false) }) { Text("Stop test") }
            } else {
                OutlinedButton(onClick = { onTest(true) }) { Text("Test for 2 minutes") }
            }
        }
    }
}
