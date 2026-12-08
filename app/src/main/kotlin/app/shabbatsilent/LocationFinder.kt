package app.shabbatsilent

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import app.shabbatsilent.engine.Geo
import app.shabbatsilent.engine.Place
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.coroutines.resume

/**
 * Finds the user's approximate location while the app is open. Coarse accuracy (a kilometre
 * or two) is plenty for zmanim. Uses Android's own location service, not Google Play services.
 * There is no background location: the app only looks when the user opens it.
 */
object LocationFinder {

    sealed interface Result {
        data class Found(val place: Place) : Result
        data object NoPermission : Result
        data object LocationOff : Result
        data object Failed : Result
    }

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission") // Checked at the top.
    suspend fun find(context: Context): Result {
        if (!hasPermission(context)) return Result.NoPermission
        val lm = context.getSystemService(LocationManager::class.java)
        if (!lm.isLocationEnabled) return Result.LocationOff

        val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { lm.hasProvider(it) && lm.isProviderEnabled(it) }

        val fresh = providers.firstOrNull()?.let { provider ->
            withTimeoutOrNull(20_000) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val signal = CancellationSignal()
                    lm.getCurrentLocation(provider, signal, context.mainExecutor) { cont.resume(it) }
                    cont.invokeOnCancellation { signal.cancel() }
                }
            }
        }
        // Fall back to a recent cached fix (under a day old) if a fresh one isn't available.
        val location = fresh ?: providers
            .mapNotNull { lm.getLastKnownLocation(it) }
            .filter { Duration.between(Instant.ofEpochMilli(it.time), Instant.now()) < Duration.ofDays(1) }
            .maxByOrNull { it.time }
            ?: return Result.Failed

        // The phone's time zone follows the network, so it matches where the user is.
        return Result.Found(Geo.placeFor(location.latitude, location.longitude, ZoneId.systemDefault()))
    }
}
