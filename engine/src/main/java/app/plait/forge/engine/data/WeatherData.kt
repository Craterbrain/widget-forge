package app.plait.forge.engine.data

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
    class Now(val temp: Double, val feels: Double, val code: Int, val day: Boolean, val hi: Double, val lo: Double)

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

    fun parseNow(json: String): Now? = runCatching {
        val o = JSONObject(json); val c = o.getJSONObject("current"); val d = o.getJSONObject("daily")
        Now(c.getDouble("temperature_2m"), c.optDouble("apparent_temperature", c.getDouble("temperature_2m")), c.getInt("weather_code"), c.optInt("is_day", 1) == 1,
            d.getJSONArray("temperature_2m_max").getDouble(0), d.getJSONArray("temperature_2m_min").getDouble(0))
    }.getOrNull()

    fun parsePlaces(json: String): List<Place> = runCatching {
        val r = JSONObject(json).optJSONArray("results") ?: return emptyList()
        (0 until r.length()).map { i -> r.getJSONObject(i).let { o ->
            Place(o.getString("name"), listOf(o.optString("admin1"), o.optString("country")).filter { it.isNotBlank() }.joinToString(", "), o.getDouble("latitude"), o.getDouble("longitude"))
        } }
    }.getOrDefault(emptyList())

    fun vars(w: Now?, city: String, fahrenheit: Boolean): Map<String, String> {
        if (w == null) return mapOf("temp" to "--", "temp_unit" to if (fahrenheit) "°F" else "°C", "weather_text" to "No data yet", "weather_icon" to "cloud", "hi" to "--", "lo" to "--", "city" to city, "feels" to "--")
        val (text, icon) = describe(w.code, w.day)
        fun n(d: Double) = Math.round(d).toInt().toString()
        return mapOf("temp" to n(w.temp), "temp_unit" to if (fahrenheit) "°F" else "°C", "weather_text" to text, "weather_icon" to icon, "hi" to n(w.hi), "lo" to n(w.lo), "city" to city, "feels" to n(w.feels))
    }

    val SAMPLE = mapOf("temp" to "23", "temp_unit" to "°C", "weather_text" to "Partly cloudy", "weather_icon" to "partly_cloudy_day", "hi" to "26", "lo" to "17", "city" to "Paris", "feels" to "22")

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
        try { if (c.responseCode != 200) null else c.inputStream.use { it.readNBytes(MAX_BYTES).toString(Charsets.UTF_8) } } finally { c.disconnect() }
    }.getOrNull()

    /** Cities matching [query] (Open-Meteo's geocoder). Blocking: call off the main thread. */
    fun search(query: String): List<Place> =
        if (query.trim().length < 2) emptyList() else parsePlaces(get("https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(query.trim(), "UTF-8")}&count=6&language=en&format=json").orEmpty())

    /** Fetches the weather for the chosen city and stores it. Blocking: call off the main thread. True if there is fresh data. */
    fun refresh(ctx: Context): Boolean {
        val pl = place(ctx) ?: return false
        val unit = if (ctx.fahrenheit) "fahrenheit" else "celsius"
        val json = get("https://api.open-meteo.com/v1/forecast?latitude=${pl.lat}&longitude=${pl.lon}&current=temperature_2m,apparent_temperature,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1&temperature_unit=$unit") ?: return false
        if (parseNow(json) == null) return false
        prefs(ctx).edit().putString("json", json).putLong("at", System.currentTimeMillis()).apply()
        return true
    }
}
