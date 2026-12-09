package app.shabbatsilent.engine

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class WindowNamesTest {
    private fun name(vararg days: String, israel: Boolean = false) =
        WindowNames.title(days.map(LocalDate::parse), israel)

    @Test fun weeklyParsha() {
        assertEquals("Shabbat Mikeitz (Chanukah)", name("2026-12-12"))
        assertEquals("Shabbat Vayigash", name("2026-12-19"))
        assertEquals("Shabbat Nitzavim-Vayeilech", name("2026-09-05"))
    }

    @Test fun yomTov() {
        assertEquals("Rosh Hashana", name("2026-09-12", "2026-09-13"))
        assertEquals("Yom Kippur", name("2026-09-21"))
        assertEquals("Shemini Atzeret & Simchat Torah", name("2026-10-03", "2026-10-04"))
        assertEquals("Shavuot", name("2027-06-11", "2027-06-12"))
    }

    @Test fun yomTovRunningIntoShabbat() {
        assertEquals("Pesach & Shabbat Chol Hamoed", name("2027-04-22", "2027-04-23", "2027-04-24"))
        assertEquals("Shavuot & Shabbat Naso", name("2027-06-11", "2027-06-12", israel = true))
    }

    @Test fun israel() {
        assertEquals("Simchat Torah", name("2026-10-03", israel = true))
        assertEquals("Shabbat Chol Hamoed Pesach", name("2027-04-24", israel = true))
        // Israel reads Naso the week after Shavuot; abroad a week later.
        assertEquals("Shabbat Naso", name("2027-06-19"))
        assertEquals("Shabbat Beha'alotcha", name("2027-06-19", israel = true))
    }
}
