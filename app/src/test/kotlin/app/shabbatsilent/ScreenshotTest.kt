package app.shabbatsilent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.shabbatsilent.engine.Plan
import app.shabbatsilent.engine.Problem
import app.shabbatsilent.engine.QuietWindow
import app.shabbatsilent.engine.Settings
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.TimeZone

/**
 * Renders the screens to PNGs (app/build/screenshots) so the design can be checked without
 * a phone. Run: ./gradlew :app:testDebugUnitTest -Droborazzi.test.record=true
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h1400dp-xhdpi", application = android.app.Application::class)
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    @Before fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"))
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        android.provider.Settings.System.putString(context.contentResolver, android.provider.Settings.System.TIME_12_24, "24")
    }

    private val window = QuietWindow(
        start = Instant.parse("2026-12-11T15:33:00Z"),
        end = Instant.parse("2026-12-12T16:50:00Z"),
        days = listOf(LocalDate.of(2026, 12, 12)),
    )

    private fun ui(
        plan: Plan,
        modeOn: Boolean = false,
        problems: List<Problem> = emptyList(),
        settings: Settings = Settings(),
        offerNotifications: Boolean = true,
    ) = UiState(
        hasAccess = true, automatic = true, modeOn = modeOn, plan = plan,
        placeName = "near Golders Green", placeSource = AppPrefs.PlaceSource.CURRENT_LOCATION,
        placeUpdated = Instant.now(), lockedPlaceName = null, zoneMismatch = false,
        offerTravelReminders = offerNotifications, disabledInSettings = false,
        log = listOf(
            EventLog.Entry(Instant.parse("2026-12-10T12:02:00Z"), "Alarm went off"),
            EventLog.Entry(Instant.parse("2026-12-10T12:02:01Z"), "App turned the mode off"),
            EventLog.Entry(Instant.parse("2026-12-10T12:00:00Z"), "Test started"),
        ),
        title = "Shabbat Mikeitz (Chanukah)", settings = settings, earlyTime = LocalTime.of(19, 0),
        customs = "18 min before sunset · ends at 8.5°", problems = problems,
    )

    private val upcoming = Plan(active = false, wakeAt = window.start, window = window, unavailable = null)
    private val during = Plan(active = true, wakeAt = window.end, window = window, unavailable = null)

    /** The main screen's cards in order, as MainScreen lays them out. */
    @Composable
    private fun Main(ui: UiState, warnings: Boolean = false) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Header()
            if (warnings) {
                ModeDeletedCard({}, {})
                HeldUpCard(ui.problems) {}
            }
            AutomaticCard(ui.automatic) {}
            HeroCard(ui)
            PlaceCard(ui.placeName, ui.placeSource, ui.placeUpdated, false, null, {}, {})
            CustomsCard(ui.customs) {}
            if (Problem.InexactAlarms in ui.problems) ExactAlarmCard()
            if (ui.offerTravelReminders) TravelRemindersCard({}, {})
            AppCard(padding = false) {
                NavRow(R.drawable.ic_people, "Choose who can reach you", "People, apps and alarms that still get through") {}
            }
            TestCard(ui.plan.testing) {}
            RowGroup(
                listOf(
                    { NavRow(R.drawable.ic_shield, "Reliability", "Phone settings and common questions") {} },
                    { NavRow(R.drawable.ic_history, "Recent activity", "What the app did, and when") {} },
                    { NavRow(R.drawable.ic_info, "About", "Privacy, contact and licences") {} },
                ),
            )
            Text("Shabbat Silent 1.0.0", style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
        }
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalInlinePages provides true) {
                ShabbatTheme { Surface(color = MaterialTheme.colorScheme.background) { content() } }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    @Test fun mainUpcoming() = shot("main_upcoming") { Main(ui(upcoming)) }

    @Test @Config(qualifiers = "+night") fun mainUpcomingDark() = shot("main_upcoming_dark") { Main(ui(upcoming)) }

    @Test fun mainDuring() = shot("main_during") { Main(ui(during, modeOn = true)) }

    @Test @Config(qualifiers = "+night") fun mainDuringDark() = shot("main_during_dark") { Main(ui(during, modeOn = true)) }

    @Test fun mainEarlyWithMargin() = shot("main_early_margin") {
        val early = window.copy(start = Instant.parse("2026-12-11T15:00:00Z"), candleLighting = Instant.parse("2026-12-11T15:33:00Z"))
        Main(ui(upcoming.copy(window = early), settings = Settings(extraMinutesAfter = 10)))
    }

    @Test fun mainTesting() = shot("main_testing") {
        Main(ui(Plan(active = true, wakeAt = Instant.parse("2026-12-10T12:02:00Z"), window = window, unavailable = null, testing = true), modeOn = true))
    }

    @Test fun mainWarnings() = shot("main_warnings") {
        Main(
            ui(upcoming, problems = listOf(Problem.ModeDeleted, Problem.AlarmLate(window.start, null), Problem.InexactAlarms)),
            warnings = true,
        )
    }

    @Test fun customs() = shot("customs") { CustomsScreen(Settings(earlyShabbat = LocalTime.of(19, 0)), LocalTime.of(19, 0), {}, {}) }

    @Test @Config(qualifiers = "+night") fun customsDark() = shot("customs_dark") { CustomsScreen(Settings(), LocalTime.of(19, 0), {}, {}) }

    @Test fun reliability() = shot("reliability") { ReliabilityScreen(listOf(Problem.MayBePaused, Problem.BatteryOptimised)) {} }

    @Test fun about() = shot("about") { AboutScreen("1.0.0") {} }

    @Test @Config(qualifiers = "+night") fun aboutDark() = shot("about_dark") { AboutScreen("1.0.0") {} }

    @Test fun activity() = shot("activity") { RecentActivityScreen(ui(upcoming).log) {} }

    @Test fun cities() = shot("cities") { CityPicker({}, {}) }

    // Store screenshots: the screen alone at 3x, framed with a caption by docs/play-store/frame.js.

    @Test @Config(qualifiers = "w392dp-h1400dp-xxhdpi")
    fun storeUpcoming() = shot("store_1_upcoming") { Main(ui(upcoming, offerNotifications = false)) }

    @Test @Config(qualifiers = "w392dp-h1400dp-night-xxhdpi")
    fun storeDuringDark() = shot("store_2_during_dark") { Main(ui(during, modeOn = true, offerNotifications = false)) }

    @Test @Config(qualifiers = "w392dp-h1400dp-xxhdpi")
    fun storeCustoms() = shot("store_3_customs") { CustomsScreen(Settings(earlyShabbat = LocalTime.of(19, 15)), LocalTime.of(19, 15), {}, {}) }

    @Test @Config(qualifiers = "w392dp-h1400dp-xxhdpi")
    fun storeCities() = shot("store_4_cities") { CityPicker({}, {}) }

    @Test @Config(qualifiers = "w392dp-h1400dp-night-xxhdpi")
    fun storeAboutDark() = shot("store_5_about_dark") { AboutScreen("1.0.0") {} }
}
