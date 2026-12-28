package app.plait.forge.engine.data

import android.content.Context
import android.os.BatteryManager
import app.plait.forge.engine.spec.Param
import app.plait.forge.engine.spec.ParamType
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** The values a template can name with `{name}`. Everything here is read from the device; nothing leaves it. */
object Vars {
    /**
     * Everything a design can name. [needs] are the phone data it uses (calendar, weather...): only those are read. With [sample] the gallery and editor
     * get pretty made-up values instead, so a design is judged before any permission is given.
     */
    fun collect(ctx: Context, params: List<Param> = emptyList(), values: Map<String, String> = emptyMap(), today: LocalDate = LocalDate.now(), needs: Set<Need> = emptySet(), sample: Boolean = false): Map<String, String> {
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        val base = builtins(pct, today, bm.isCharging) + paramVars(params, values, today)
        if (sample) return base + PhoneVitals.SAMPLE + WidgetState.SAMPLE + CalendarData.SAMPLE + WeatherData.SAMPLE + MusicState.SAMPLE + StepsData.SAMPLE + YouTubeData.SAMPLE
        val now = System.currentTimeMillis()
        var m = base + PhoneVitals.basics(ctx)
        if (Need.DND in needs) m = m + PhoneVitals.dnd(ctx)
        if (Need.BRIGHTNESS in needs) m = m + PhoneVitals.brightness(ctx)
        if (Need.USAGE in needs) m = m + PhoneVitals.screen(ctx)
        if (Need.CALENDAR in needs) m = m + CalendarData.vars(CalendarData.upcoming(ctx, now), now)
        if (Need.WEATHER in needs) m = m + WeatherData.vars(WeatherData.cached(ctx), WeatherData.place(ctx)?.name.orEmpty(), with(WeatherData) { ctx.fahrenheit })
        if (Need.MUSIC in needs) m = m + MusicState.vars(ctx)
        if (Need.STEPS in needs) m = m + StepsData.vars(ctx)
        if (Need.YOUTUBE in needs) m = m + YouTubeData.vars(ctx, values["link"])
        return m
    }

    fun builtins(batteryPct: Int, today: LocalDate, charging: Boolean = false): Map<String, String> {
        val year = today.year
        val days = if (today.isLeapYear) 366 else 365
        return mapOf(
            "battery" to "$batteryPct", "battery_pct" to "$batteryPct%",
            "battery_icon" to app.plait.forge.engine.icons.Icons.batteryIcon(batteryPct),
            "charge_icon" to if (charging) "battery_charging_full" else app.plait.forge.engine.icons.Icons.batteryIcon(batteryPct),
            "year_pct" to "${today.dayOfYear * 100 / days}", "year" to "$year",
            "day_of_year" to "${today.dayOfYear}", "days_left_in_year" to "${days - today.dayOfYear}",
        ) + Fortune.vars(today)
    }

    fun paramVars(params: List<Param>, values: Map<String, String>, today: LocalDate): Map<String, String> = buildMap {
        for (p in params) {
            val v = values[p.id] ?: p.default
            when (p.type) {
                ParamType.TEXT, ParamType.AUDIO -> put(p.id, v)
                ParamType.DATE -> {
                    val d = parseDate(v, today)
                    val until = if (d == null) 0 else ChronoUnit.DAYS.between(today, d).toInt()
                    put("${p.id}_days", "$until"); put("${p.id}_since", "${(-until).coerceAtLeast(0)}")
                    put("${p.id}_date", d?.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())) ?: "")
                    // a countdown ring that fills as the date nears: 0 a year out, 100 on the day
                    put("${p.id}_ring", "${((365 - until.coerceIn(0, 365)) * 100 / 365)}")
                }
                ParamType.IMAGE, ParamType.GALLERY -> {}
            }
        }
    }

    /** `2027-06-01`, or `+30` for thirty days from [today]. */
    fun parseDate(v: String, today: LocalDate): LocalDate? = when {
        v.startsWith("+") -> v.drop(1).toLongOrNull()?.let { today.plusDays(it) }
        v.isBlank() -> null
        else -> runCatching { LocalDate.parse(v) }.getOrNull()
    }

    /** What a native clock layer shows, for previews that cannot use a TextClock. */
    fun clockText(ctx: Context, l: app.plait.forge.engine.spec.Layer.Clock, now: Date = Date()): String =
        clockText(if (android.text.format.DateFormat.is24HourFormat(ctx)) l.format24 else l.format, if (l.shiftMin == 0) now else Date(now.time + l.shiftMin * 60_000L))

    fun clockText(format: String, now: Date = Date()): String =
        runCatching { SimpleDateFormat(format, Locale.getDefault()).format(now) }.getOrDefault(format)

    /** Is [format] a valid date pattern? The editor checks as you type. */
    fun validFormat(format: String): Boolean = format.isNotBlank() && runCatching { SimpleDateFormat(format, Locale.getDefault()) }.isSuccess
}
