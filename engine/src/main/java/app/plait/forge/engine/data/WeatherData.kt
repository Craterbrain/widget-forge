package app.plait.forge.engine.data

import app.plait.forge.engine.util.readUpTo

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Weather from Open-Meteo (free, no account, no key). The person picks a city by name; only its coordinates are sent. Nothing about the
 * phone is sent, and no location permission is used. Fetched at most every half hour, and only while a widget that shows weather exists.
 */
object WeatherData {
    class Place(val name: String, val detail: String, val lat: Double, val lon: Double)
    class Hour(val label: String, val temp: Double, val code: Int, val day: Boolean)
    class Day(val name: String, val hi: Double, val lo: Double, val code: Int, val rain: Int)
    class Now(
        val temp: Double, val feels: Double, val code: Int, val day: Boolean, val hi: Double, val lo: Double,
        /** The next hours (up to 6) and the next days after today (up to 5); empty when the cached answer is from before forecasts were fetched. */
        val hours: List<Hour> = emptyList(), val days: List<Day> = emptyList(), val rain: Int = 0, val sunrise: String = "", val sunset: String = "",
    )

    const val STALE_MS = 30 * 60_000L
    private const val MAX_BYTES = 200_000

    /** WMO weather code -> (words, Material icon name). */
    fun describe(code: Int, day: Boolean): Pair<String, String> = when (code) {
        0 -> if (day) "Clear" to "sunny" else "Clear" to "nightlight"
        1 -> if (day) "Mostly clear" to "sunny" else "Mostly clear" to "nightlight"
        2 -> "Partly cloudy" to "partly_cloudy_day"
        3 -> "Cloudy" to "cloud"
        45, 48 -> "Foggy" to "foggy"
        51, 53, 55, 56, 57 -> "Drizzle" to "rainy"
        61, 63, 65, 66, 67, 80, 81, 82 -> (if (code >= 80) "Showers" else "Rain") to "rainy"
        71, 73, 75, 77, 85, 86 -> "Snow" to "snowing"
        95, 96, 99 -> "Thunderstorm" to "thunderstorm"
        else -> "Weather" to "cloud"
    }

    private fun clock12(iso: String): String = runCatching { java.time.LocalDateTime.parse(iso).format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.getDefault())) }.getOrDefault("")

    fun parseNow(json: String): Now? = runCatching {
        val o = JSONObject(json); val c = o.getJSONObject("current"); val d = o.getJSONObject("daily")
        // the forecast parts are optional: an answer cached by an older version still reads
        val hours = runCatching {
            val h = o.getJSONObject("hourly"); val times = h.getJSONArray("time"); val temps = h.getJSONArray("temperature_2m"); val codes = h.getJSONArray("weather_code"); val isDay = h.optJSONArray("is_day")
            val nowT = c.optString("time")
            val first = (0 until times.length()).firstOrNull { times.getString(it) > nowT } ?: times.length()
            (first until minOf(times.length(), first + 6)).map { i ->
                Hour(java.time.LocalDateTime.parse(times.getString(i)).format(java.time.format.DateTimeFormatter.ofPattern("h a", java.util.Locale.getDefault())), temps.getDouble(i), codes.getInt(i), (isDay?.optInt(i, 1) ?: 1) == 1)
            }
        }.getOrDefault(emptyList())
        val days = runCatching {
            val dates = d.getJSONArray("time"); val hi = d.getJSONArray("temperature_2m_max"); val lo = d.getJSONArray("temperature_2m_min"); val codes = d.getJSONArray("weather_code"); val rain = d.optJSONArray("precipitation_probability_max")
            (1 until minOf(dates.length(), 6)).map { i ->
                Day(java.time.LocalDate.parse(dates.getString(i)).format(java.time.format.DateTimeFormatter.ofPattern("EEE", java.util.Locale.getDefault())), hi.getDouble(i), lo.getDouble(i), codes.getInt(i), rain?.optInt(i, 0) ?: 0)
            }
        }.getOrDefault(emptyList())
        Now(c.getDouble("temperature_2m"), c.optDouble("apparent_temperature", c.getDouble("temperature_2m")), c.getInt("weather_code"), c.optInt("is_day", 1) == 1,
            d.getJSONArray("temperature_2m_max").getDouble(0), d.getJSONArray("temperature_2m_min").getDouble(0),
            hours, days, d.optJSONArray("precipitation_probability_max")?.optInt(0, 0) ?: 0,
            d.optJSONArray("sunrise")?.optString(0)?.let { clock12(it) }.orEmpty(), d.optJSONArray("sunset")?.optString(0)?.let { clock12(it) }.orEmpty())
    }.getOrNull()

    fun parsePlaces(json: String): List<Place> = runCatching {
        val r = JSONObject(json).optJSONArray("results") ?: return emptyList()
        (0 until r.length()).map { i -> r.getJSONObject(i).let { o ->
            Place(o.getString("name"), listOf(o.optString("admin1"), o.optString("country")).filter { it.isNotBlank() }.joinToString(", "), o.getDouble("latitude"), o.getDouble("longitude"))
        } }
    }.getOrDefault(emptyList())

    /** The names a design can use: `{temp}` `{temp_unit}` `{weather_text}` `{weather_icon}` `{hi}` `{lo}` `{feels}` `{city}` `{rain}` `{sunrise}` `{sunset}`,
     *  the next hours `{h1_time}` `{h1_temp}` `{h1_icon}` ... `{h6_*}`, and the next days `{d1_name}` `{d1_hi}` `{d1_lo}` `{d1_icon}` `{d1_text}` `{d1_rain}` ... `{d5_*}` (`d1` is tomorrow). */
    fun vars(w: Now?, city: String, fahrenheit: Boolean): Map<String, String> {
        val unit = if (fahrenheit) "°F" else "°C"
        fun n(d: Double) = Math.round(d).toInt().toString()
        val m = HashMap<String, String>()
        for (i in 1..6) { m["h${i}_time"] = "--"; m["h${i}_temp"] = "--"; m["h${i}_icon"] = "cloud" }
        for (i in 1..5) { m["d${i}_name"] = "--"; m["d${i}_hi"] = "--"; m["d${i}_lo"] = "--"; m["d${i}_icon"] = "cloud"; m["d${i}_text"] = ""; m["d${i}_rain"] = "0" }
        if (w == null) return m + mapOf("temp" to "--", "temp_unit" to unit, "weather_text" to "No data yet", "weather_icon" to "cloud", "hi" to "--", "lo" to "--", "city" to city, "feels" to "--", "rain" to "--", "sunrise" to "--", "sunset" to "--")
        val (text, icon) = describe(w.code, w.day)
        w.hours.forEachIndexed { i, h -> m["h${i + 1}_time"] = h.label; m["h${i + 1}_temp"] = n(h.temp); m["h${i + 1}_icon"] = describe(h.code, h.day).second }
        w.days.forEachIndexed { i, d -> m["d${i + 1}_name"] = d.name; m["d${i + 1}_hi"] = n(d.hi); m["d${i + 1}_lo"] = n(d.lo); m["d${i + 1}_icon"] = describe(d.code, true).second; m["d${i + 1}_text"] = describe(d.code, true).first; m["d${i + 1}_rain"] = d.rain.toString() }
        return m + mapOf("temp" to n(w.temp), "temp_unit" to unit, "weather_text" to text, "weather_icon" to icon, "hi" to n(w.hi), "lo" to n(w.lo), "city" to city, "feels" to n(w.feels),
            "rain" to w.rain.toString(), "sunrise" to w.sunrise.ifEmpty { "--" }, "sunset" to w.sunset.ifEmpty { "--" })
    }

    val SAMPLE: Map<String, String> = buildMap {
        putAll(mapOf("temp" to "23", "temp_unit" to "°C", "weather_text" to "Partly cloudy", "weather_icon" to "partly_cloudy_day", "hi" to "26", "lo" to "17", "city" to "Paris", "feels" to "22", "rain" to "20", "sunrise" to "7:42 AM", "sunset" to "5:12 PM"))
        val hi = listOf("3 PM" to ("24" to "partly_cloudy_day"), "4 PM" to ("23" to "partly_cloudy_day"), "5 PM" to ("21" to "cloud"), "6 PM" to ("19" to "nightlight"), "7 PM" to ("18" to "nightlight"), "8 PM" to ("17" to "nightlight"))
        hi.forEachIndexed { i, (t, v) -> put("h${i + 1}_time", t); put("h${i + 1}_temp", v.first); put("h${i + 1}_icon", v.second) }
        val dy = listOf(Triple("Tue", "25" to "16", "sunny"), Triple("Wed", "22" to "15" , "rainy"), Triple("Thu", "20" to "13", "cloud"), Triple("Fri", "24" to "14", "sunny"), Triple("Sat", "26" to "17", "partly_cloudy_day"))
        dy.forEachIndexed { i, (n, hl, ic) -> put("d${i + 1}_name", n); put("d${i + 1}_hi", hl.first); put("d${i + 1}_lo", hl.second); put("d${i + 1}_icon", ic); put("d${i + 1}_text", if (ic == "rainy") "Rain" else "Clear"); put("d${i + 1}_rain", if (ic == "rainy") "70" else "10") }
    }

    // ---- stored choice and last answer ----
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("weather", 0)
    fun place(ctx: Context): Place? = prefs(ctx).let { p -> if (!p.contains("lat")) null else Place(p.getString("name", "")!!, p.getString("detail", "")!!, p.getFloat("lat", 0f).toDouble(), p.getFloat("lon", 0f).toDouble()) }
    fun choose(ctx: Context, pl: Place) = prefs(ctx).edit().putString("name", pl.name).putString("detail", pl.detail).putFloat("lat", pl.lat.toFloat()).putFloat("lon", pl.lon.toFloat()).remove("json").remove("at").apply()
    var Context.fahrenheit: Boolean
        get() = prefs(this).getBoolean("f", false)
        set(v) { prefs(this).edit().putBoolean("f", v).remove("json").remove("at").apply() }
    fun cached(ctx: Context): Now? = prefs(ctx).getString("json", null)?.let { parseNow(it) }
    fun isStale(ctx: Context, now: Long = System.currentTimeMillis()) = now - prefs(ctx).getLong("at", 0) > STALE_MS

    private fun get(url: String): String? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000; c.setRequestProperty("User-Agent", "WidgetForge")
        try { if (c.responseCode != 200) null else c.inputStream.use { it.readUpTo(MAX_BYTES).toString(Charsets.UTF_8) } } finally { c.disconnect() }
    }.getOrNull()

    /** Cities matching [query] (Open-Meteo's geocoder). Blocking: call off the main thread. */
    fun search(query: String): List<Place> =
        if (query.trim().length < 2) emptyList() else parsePlaces(get("https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(query.trim(), "UTF-8")}&count=6&language=en&format=json").orEmpty())

    /** Fetches the weather for the chosen city and stores it. Blocking: call off the main thread. True if there is fresh data. */
    fun refresh(ctx: Context): Boolean {
        val pl = place(ctx) ?: return false
        val unit = if (ctx.fahrenheit) "fahrenheit" else "celsius"
        val json = get("https://api.open-meteo.com/v1/forecast?latitude=${pl.lat}&longitude=${pl.lon}&current=temperature_2m,apparent_temperature,weather_code,is_day&hourly=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min,weather_code,precipitation_probability_max,sunrise,sunset&timezone=auto&forecast_days=6&temperature_unit=$unit") ?: return false
        if (parseNow(json) == null) return false
        prefs(ctx).edit().putString("json", json).putLong("at", System.currentTimeMillis()).apply()
        return true
    }
}
