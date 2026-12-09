package app.shabbatsilent

import android.content.Context
import android.text.format.DateFormat
import app.shabbatsilent.engine.ModeLine
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Turns the engine's [ModeLine] into the text shown under the mode's name. */
object ModeText {
    fun line(context: Context, line: ModeLine): String {
        val time = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
        val dayTime = DateTimeFormatter.ofPattern("EEE $time").withZone(ZoneId.systemDefault())
        val clock = DateTimeFormatter.ofPattern(time).withZone(ZoneId.systemDefault())
        return when (line) {
            is ModeLine.Test ->
                "Test until ${clock.format(line.until)}" + if (line.turnedOff) ", turned off" else ""
            ModeLine.TurnedOnByHand -> context.getString(R.string.mode_manual_on_description)
            ModeLine.TurnedOffByHand -> context.getString(R.string.mode_manual_off_description)
            ModeLine.Paused -> context.getString(R.string.mode_paused_description)
            ModeLine.NoTimes -> context.getString(R.string.mode_trigger_description)
            is ModeLine.Until -> "Until ${dayTime.format(line.end)}"
            is ModeLine.Range -> "${dayTime.format(line.start)} – ${dayTime.format(line.end)}"
        }
    }
}
