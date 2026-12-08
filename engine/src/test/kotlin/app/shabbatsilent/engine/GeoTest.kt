package app.shabbatsilent.engine

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GeoTest {

    @Test fun `every built-in city has a valid time zone and a unique name`() {
        Cities.all.forEach { ZoneId.of(it.zone) }
        val dupes = Cities.all.groupBy { it.name }.filterValues { it.size > 1 }.keys
        assertTrue(dupes.isEmpty(), "Duplicate names: $dupes")
    }

    @Test fun `Israeli cities are inside the Israel outline and no others are`() {
        for (c in Cities.all) {
            assertEquals(c.inIsrael, Geo.isInIsrael(c.latitude, c.longitude), "${c.name}, ${c.country}")
        }
    }

    @Test fun `neighbouring capitals are outside Israel`() {
        assertFalse(Geo.isInIsrael(31.9454, 35.9284), "Amman")
        assertFalse(Geo.isInIsrael(33.8938, 35.5018), "Beirut")
        assertFalse(Geo.isInIsrael(33.5138, 36.2765), "Damascus")
        assertFalse(Geo.isInIsrael(29.5321, 35.0063), "Aqaba")
        assertFalse(Geo.isInIsrael(30.0444, 31.2357), "Cairo")
    }

    @Test fun `each city's coordinates are plausible for its time zone`() {
        // Catches typos such as a dropped minus sign: solar noon should be within a few hours
        // of 12:00 local time.
        val date = java.time.LocalDate.of(2026, 1, 15)
        for (c in Cities.all) {
            val offsetHours = ZoneId.of(c.zone).rules.getOffset(date.atStartOfDay()).totalSeconds / 3600.0
            val solarNoonLocal = 12 - c.longitude / 15 + offsetHours
            assertTrue(solarNoonLocal in 10.0..15.0, "${c.name}: solar noon at $solarNoonLocal")
        }
    }

    @Test fun `places are named after the nearest city`() {
        val p = Geo.placeFor(51.56, -0.20, ZoneId.of("Europe/London"))
        assertEquals("Near Golders Green", p.name)
        assertFalse(p.inIsrael)
        val jlm = Geo.placeFor(31.78, 35.22, ZoneId.of("Asia/Jerusalem"))
        assertEquals("Near Jerusalem", jlm.name)
        assertTrue(jlm.inIsrael)
    }

    @Test fun `far from any city the place is named by coordinates`() {
        assertNull(Geo.nearestCity(-54.8, -68.3))
        assertEquals("54.80°S, 68.30°W", Geo.placeFor(-54.8, -68.3, ZoneId.of("America/Argentina/Ushuaia")).name)
    }

    @Test fun `search ignores accents and case, with name prefixes first`() {
        assertEquals("Bogotá", Cities.search("bogota").first().name)
        assertEquals("São Paulo", Cities.search("SAO").first().name)
        assertTrue(Cities.search("israel").all { it.inIsrael })
        assertEquals(Cities.all.size, Cities.search("").size)
        assertEquals("Manchester", Cities.search("manch").first().name)
    }
}
