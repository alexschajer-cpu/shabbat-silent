package app.shabbatsilent.engine

import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object Geo {

    /**
     * Rough outline of Israel (including Judea and Samaria and the Golan), as (longitude,
     * latitude) pairs. Only used to decide one day of Yom Tov versus two, so precision near
     * the borders matters little; anyone right on a border can pick a city instead.
     */
    private val ISRAEL: List<Pair<Double, Double>> = listOf(
        35.10 to 33.09, // Rosh HaNikra
        35.62 to 33.28, // Metula
        35.82 to 33.34, // Northern Golan
        35.90 to 32.70, // Eastern Golan
        35.57 to 32.64, // Jordan river, south of the Kinneret
        35.55 to 31.75, // Jordan river, north of the Dead Sea
        35.42 to 31.10, // Dead Sea, south
        35.15 to 30.40, // Arava
        34.97 to 29.54, // Eilat (Aqaba is just east)
        34.88 to 29.49, // Taba
        34.24 to 31.30, // Rafah
        34.48 to 31.60, // Coast
        34.75 to 32.05, // Tel Aviv coast
        34.95 to 32.83, // Haifa coast
    )

    fun isInIsrael(latitude: Double, longitude: Double): Boolean {
        var inside = false
        var j = ISRAEL.lastIndex
        for (i in ISRAEL.indices) {
            val (xi, yi) = ISRAEL[i]
            val (xj, yj) = ISRAEL[j]
            if ((yi > latitude) != (yj > latitude) &&
                longitude < (xj - xi) * (latitude - yi) / (yj - yi) + xi
            ) inside = !inside
            j = i
        }
        return inside
    }

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * 6371.0 * asin(sqrt(a))
    }

    /** The nearest built-in city, if within [maxKm]. */
    fun nearestCity(latitude: Double, longitude: Double, maxKm: Double = 40.0): City? =
        Cities.all
            .minByOrNull { distanceKm(latitude, longitude, it.latitude, it.longitude) }
            ?.takeIf { distanceKm(latitude, longitude, it.latitude, it.longitude) <= maxKm }

    /**
     * A place for a location fix: named after the nearest city ("near Manchester"), or by
     * its coordinates when nowhere near one.
     */
    fun placeFor(latitude: Double, longitude: Double, zoneId: ZoneId): Place {
        val name = nearestCity(latitude, longitude)?.let { "near ${it.name}" } ?: coordinates(latitude, longitude)
        return Place(name, latitude, longitude, zoneId, isInIsrael(latitude, longitude))
    }

    private fun coordinates(lat: Double, lon: Double): String =
        String.format(java.util.Locale.ROOT, "%.2f°%s, %.2f°%s", abs(lat), if (lat >= 0) "N" else "S", abs(lon), if (lon >= 0) "E" else "W")
}
