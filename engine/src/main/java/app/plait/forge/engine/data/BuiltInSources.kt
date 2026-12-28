package app.plait.forge.engine.data

import android.Manifest
import android.content.Context
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/** The sources that ship with the engine. Each one wraps the data class that does the reading. */
internal object BuiltInSources {
    val all: List<DataSource> get() = listOf(Calendar, Weather, Music, Steps, YouTube, Dnd, Brightness, Usage, Vitals, State)

    object Calendar : DataSource {
        override val id = "calendar"; override val label = "Calendar"
        override val why = "shows your next events. They never leave your phone."
        override val access = Access.Permission(Manifest.permission.READ_CALENDAR)
        override fun provides(name: String) = name.startsWith("event")
        override fun isReady(ctx: Context) = CalendarData.allowed(ctx)
        override fun variables(ctx: Context, used: Set<String>, known: Map<String, String>): Map<String, String> =
            System.currentTimeMillis().let { now -> CalendarData.vars(CalendarData.upcoming(ctx, now), now) }
        override val sample get() = CalendarData.SAMPLE
    }

    object Weather : DataSource {
        override val id = "weather"; override val label = "Weather"
        override val why = "shows the weather for the city you pick. Only the city's coordinates are sent, to Open-Meteo, a free service with no account."
        override val access = Access.Custom
        private val PREFIX = listOf("temp", "weather", "hi", "lo", "city", "feels")
        private val FORECAST = Regex("[hd][1-9]_(time|temp|icon|name|hi|lo|text|rain)")
        // temp* also covers temp_unit; the forecast names (h1_temp, d3_icon), rain, sunrise and sunset belong to weather too
        override fun provides(name: String) = name == "rain" || name == "sunrise" || name == "sunset" || FORECAST.matches(name) ||
            name.startsWith("temp") || PREFIX.any { p -> name == p || name.startsWith(p + "_") }
        override fun isReady(ctx: Context) = WeatherData.place(ctx) != null
        override fun variables(ctx: Context, used: Set<String>, known: Map<String, String>) =
            WeatherData.vars(WeatherData.cached(ctx), WeatherData.place(ctx)?.name.orEmpty(), with(WeatherData) { ctx.fahrenheit })
        override val sample get() = WeatherData.SAMPLE
        override fun refresh(ctx: Context, uses: List<Map<String, String>>) { if (WeatherData.isStale(ctx)) WeatherData.refresh(ctx) }
    }

    object Music : PrefixSource(listOf("music", "play_icon")) {
        override val id = "music"; override val label = "Music"
        override val why = "shows what is playing. Needs notification access so Android will tell us the song; nothing is read from your notifications."
        override val access = Access.Custom // the host app knows its own listener service
        override fun isReady(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
        override fun variables(ctx: Context, used: Set<String>, known: Map<String, String>) = MusicState.vars(ctx)
        override val sample get() = MusicState.SAMPLE
    }

    object Steps : PrefixSource(listOf("steps")) {
        override val id = "steps"; override val label = "Steps"
        override val why = "counts your steps today using the phone's step sensor. Needs permission to see your physical activity."
        override val access = Access.Permission(Manifest.permission.ACTIVITY_RECOGNITION)
        override fun isReady(ctx: Context) = StepsData.allowed(ctx) && StepsData.available(ctx)
        override fun variables(ctx: Context, used: Set<String>, known: Map<String, String>) = StepsData.vars(ctx)
        override val sample get() = StepsData.SAMPLE
        override fun refresh(ctx: Context, uses: List<Map<String, String>>) { StepsData.refresh(ctx) }
    }

    object YouTube : PrefixSource(listOf("yt")) {
        override val id = "youtube"; override val label = "YouTube"
        override val why = "asks YouTube for the title and picture of the link you paste. Only the video or channel id in that link is sent; no account, nothing about you."
        override fun variables(ctx: Context, used: Set<String>, known: Map<String, String>) = YouTubeData.vars(ctx, known["link"])
        override val sample get() = YouTubeData.SAMPLE
        override fun refresh(ctx: Context, uses: List<Map<String, String>>) {
            uses.mapNotNull { it["link"] }.distinct().filter { YouTubeData.isStale(ctx, it) }.forEach { YouTubeData.refresh(ctx, it) }
        }
    }

    object Dnd : PrefixSource(listOf("dnd", "sys_dnd")) {
        override val id = "dnd"; override val label = "Do Not Disturb"
        override val why = "switches Do Not Disturb on and off when you tap it, and shows whether it is on. Needs \"Do Not Disturb access\" in Settings; nothing about your calls or messages is read."
        override val access = Access.Settings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        override fun isReady(ctx: Context) = PhoneVitals.dndAllowed(ctx)
        override fun variables(ctx: Context, used: Set<String>, known: Map<String, String>) = PhoneVitals.dnd(ctx)
        override val sample get() = PhoneVitals.SAMPLE.filterKeys { it.startsWith("dnd") }
    }

    object Brightness : PrefixSource(listOf("brightness", "sys_brightness")) {
        override val id = "brightness"; override val label = "Screen brightness"
        override val why = "changes how bright the screen is when you tap it. Needs \"Modify system settings\" in Settings; it changes nothing else."
        override val access = Access.Settings(Settings.ACTION_MANAGE_WRITE_SETTINGS, forThisApp = true)
        override fun isReady(ctx: Context) = PhoneVitals.brightnessAllowed(ctx)
        override fun variables(ctx: Context, used: Set<String>, known: Map<String, String>) = PhoneVitals.brightness(ctx)
        override val sample get() = PhoneVitals.SAMPLE.filterKeys { it.startsWith("brightness") }
    }

    object Usage : PrefixSource(listOf("screen")) {
        override val id = "usage"; override val label = "Screen time"
        override val why = "adds up how long the screen was in use today. Needs \"Usage access\" in Settings; only the total is shown, which apps you used is never kept or shown."
        override val access = Access.Settings(Settings.ACTION_USAGE_ACCESS_SETTINGS, forThisApp = true)
        override fun isReady(ctx: Context) = PhoneVitals.usageAllowed(ctx)
        override fun variables(ctx: Context, used: Set<String>, known: Map<String, String>) = PhoneVitals.screen(ctx)
        override val sample get() = PhoneVitals.SAMPLE.filterKeys { it.startsWith("screen") }
    }

    /** Storage, memory, uptime, network, alarm and the quick switches' state: the phone tells any app these, so there is no card. */
    object Vitals : DataSource {
        override val id = "phone"; override val label = "Phone health"; override val showsCard = false
        override val why = "shows how full the phone's storage and memory are, its uptime, network and next alarm."
        override fun provides(name: String) = name in PhoneVitals.NAMES
        override fun variables(ctx: Context, used: Set<String>, known: Map<String, String>) = PhoneVitals.basics(ctx, used)
        override val sample get() = PhoneVitals.SAMPLE.filterKeys { it in PhoneVitals.NAMES }
    }

    /** The counts a widget keeps for itself (water, a tally, ticks). Per widget, so it needs `_id`. */
    object State : DataSource {
        override val id = "state"; override val label = "Counts"; override val showsCard = false
        override val why = "keeps the counts on this widget (glasses of water, ticks) on your phone."
        override fun provides(name: String) = name.startsWith("s_")
        override fun variables(ctx: Context, used: Set<String>, known: Map<String, String>) =
            WidgetState.vars(ctx, known["_id"]?.toIntOrNull() ?: 0, used, known["goal"]?.trim()?.toIntOrNull() ?: 10)
        override val sample get() = WidgetState.SAMPLE
    }
}
