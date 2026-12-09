package app.shabbatsilent

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.net.toUri

/**
 * Opens the first of [intents] that exists on this phone. Some manufacturers remove system
 * screens, and opening a missing one would crash the app.
 */
fun Context.openFirst(vararg intents: Intent): Boolean {
    for (intent in intents) {
        try {
            startActivity(intent)
            return true
        } catch (_: ActivityNotFoundException) {
            // Try the next one.
        } catch (_: SecurityException) {
            // Some builds protect the screen; try the next one.
        }
    }
    return false
}

/** This app's page in system Settings: the last resort for any permission. */
fun Context.appDetailsIntent(): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())
