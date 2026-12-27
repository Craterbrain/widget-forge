package app.plait.forge.engine.data

import android.content.Context
import android.os.BatteryManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** The values a template can name with `{name}`. Everything here is read from the device; nothing leaves it. */
object Vars {
    fun collect(ctx: Context, now: Date = Date()): Map<String, String> {
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        val cal = Calendar.getInstance().apply { time = now }
        val days = cal.getActualMaximum(Calendar.DAY_OF_YEAR)
        return mapOf(
            "battery" to "$pct", "battery_pct" to "$pct%",
            "year_pct" to "${cal.get(Calendar.DAY_OF_YEAR) * 100 / days}",
            "day_of_year" to "${cal.get(Calendar.DAY_OF_YEAR)}",
        )
    }

    /** What a native clock layer shows, for previews that cannot use a TextClock. */
    fun clockText(format: String, now: Date = Date()): String = SimpleDateFormat(format, Locale.getDefault()).format(now)
}
