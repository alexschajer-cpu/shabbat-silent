package app.shabbatsilent

import android.content.Context
import androidx.core.content.edit
import java.time.Instant

/**
 * A short on-device record of what the app did and what Android reported, shown under
 * "Recent activity". Lets the user (and us) see why the mode is in the state it's in.
 * Never leaves the phone.
 */
class EventLog(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("log", Context.MODE_PRIVATE)

    data class Entry(val at: Instant, val text: String)

    fun add(text: String) = synchronized(LOCK) {
        val line = "${System.currentTimeMillis()}|${text.replace('\n', ' ')}"
        val lines = (listOf(line) + raw()).take(MAX)
        prefs.edit { putString(KEY, lines.joinToString("\n")) }
    }

    /** Newest first. */
    fun entries(): List<Entry> = raw().mapNotNull { line ->
        val millis = line.substringBefore('|').toLongOrNull() ?: return@mapNotNull null
        Entry(Instant.ofEpochMilli(millis), line.substringAfter('|'))
    }

    private fun raw(): List<String> = prefs.getString(KEY, null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()

    private companion object {
        const val KEY = "entries"
        const val MAX = 30
        val LOCK = Any()
    }
}
