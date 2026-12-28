package app.plait.forge.engine.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/** The next few events from the phone's calendar. Read only, only with permission, only while a widget that shows them exists. */
internal object CalendarData {
    class Event(val title: String, val begin: Long, val end: Long, val allDay: Boolean)

    fun allowed(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Events that have not ended yet, in the next two days, soonest first. */
    fun upcoming(ctx: Context, now: Long = System.currentTimeMillis(), limit: Int = 3): List<Event> {
        if (!allowed(ctx)) return emptyList()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            android.content.ContentUris.appendId(it, now); android.content.ContentUris.appendId(it, now + 2 * 86_400_000L)
        }.build()
        return runCatching {
            ctx.contentResolver.query(uri, arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY),
                null, null, CalendarContract.Instances.BEGIN + " ASC")?.use { c ->
                val out = mutableListOf<Event>()
                while (c.moveToNext() && out.size < limit * 3) out += Event(c.getString(0).orEmpty().ifBlank { "(no title)" }, c.getLong(1), c.getLong(2), c.getInt(3) == 1)
                out.filter { it.end > now }.take(limit)
            }.orEmpty()
        }.getOrDefault(emptyList())
    }

    /** `{event1_title}`, `{event1_time}`, `{event1_day}` ... up to three, and `{events_today}`. Missing ones are empty so a layout shows nothing, not "null". */
    fun vars(events: List<Event>, now: Long, ctx: Context? = null): Map<String, String> {
        val time = DateFormat.getTimeInstance(DateFormat.SHORT)
        val today = Calendar.getInstance().apply { timeInMillis = now }
        fun dayLabel(ms: Long): String {
            val c = Calendar.getInstance().apply { timeInMillis = ms }
            val d = c.get(Calendar.DAY_OF_YEAR) - today.get(Calendar.DAY_OF_YEAR) + 365 * (c.get(Calendar.YEAR) - today.get(Calendar.YEAR))
            return when (d) { 0 -> "Today"; 1 -> "Tomorrow"; else -> java.text.SimpleDateFormat("EEE d MMM", java.util.Locale.getDefault()).format(Date(ms)) }
        }
        val m = HashMap<String, String>()
        for (i in 1..3) {
            val e = events.getOrNull(i - 1)
            m["event${i}_title"] = e?.title.orEmpty()
            m["event${i}_time"] = e?.let { if (it.allDay) "All day" else time.format(Date(it.begin)) }.orEmpty()
            m["event${i}_day"] = e?.let { dayLabel(it.begin) }.orEmpty()
        }
        m["events_today"] = events.count { dayLabel(it.begin) == "Today" }.toString()
        m["event_next"] = events.firstOrNull()?.let { "${it.title}, " + (if (it.allDay) "all day" else time.format(Date(it.begin))) }.orEmpty()
        return m
    }

    val SAMPLE = mapOf(
        "event1_title" to "Study group", "event1_time" to "4:30 PM", "event1_day" to "Today", "event2_title" to "Movie night", "event2_time" to "8:00 PM", "event2_day" to "Today",
        "event3_title" to "Dentist", "event3_time" to "9:15 AM", "event3_day" to "Tomorrow", "events_today" to "2", "event_next" to "Study group, 4:30 PM",
    )
}
