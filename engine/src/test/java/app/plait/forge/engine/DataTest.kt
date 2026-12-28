package app.plait.forge.engine

import app.plait.forge.engine.data.*
import app.plait.forge.engine.spec.*
import org.junit.Assert.*
import org.junit.Test

class DataTest {
    private fun design(vararg text: String, params: List<Param> = emptyList()) = Template(
        "t", "t", "Mine", WidgetSize.SMALL, Fill.Solid("#fff"), 0f, text.map { Layer.Text(it, .5f, .5f, .1f, "#000") }, params = params)

    @Test fun aDesignSaysWhatPhoneDataItReads() {
        assertEquals(emptySet<String>(), cards(design("{battery_pct} {day} {year_pct}")))
        assertEquals(setOf("calendar"), cards(design("{event1_title} at {event1_time}")))
        assertEquals(setOf("weather"), cards(design("{temp}° {weather_text} in {city}")))
        assertEquals(setOf("music"), cards(design("{music_title}")))
        assertEquals(setOf("steps"), cards(design("{steps} / {steps_goal}")))
        assertEquals(setOf("calendar", "weather"), cards(design("{event_next}", "{hi} {lo}")))
    }

    @Test fun aNameThePersonTypesIsNotPhoneData() {
        // a parameter called "city" or "temp" belongs to the person, so it must not ask for weather
        assertEquals(emptySet<String>(), cards(design("{city}", params = listOf(Param("city", ParamType.TEXT, "City")))))
    }

    @Test fun iconsAndTapsCountToo() {
        val t = Template("t", "t", "Mine", WidgetSize.SMALL, Fill.Solid("#fff"), 0f,
            listOf(Layer.Icon("material-fill:{weather_icon}", .5f, .5f, .2f, "#000"), Layer.Icon("material-fill:{play_icon}", .5f, .5f, .2f, "#000", tap = "media:play_pause")))
        assertEquals(setOf("weather", "music"), cards(t))
    }

    @Test fun calendarVariablesAreEmptyNotNull() {
        val now = 1_700_000_000_000L
        val v = CalendarData.vars(listOf(CalendarData.Event("Dentist", now + 3_600_000, now + 7_200_000, false)), now)
        assertEquals("Dentist", v["event1_title"]); assertEquals("", v["event2_title"]); assertEquals("", v["event3_time"])
        assertTrue(v.getValue("event1_time").isNotEmpty()); assertEquals("Today", v["event1_day"])
        assertTrue(v.getValue("event_next").startsWith("Dentist"))
    }

    @Test fun allDayAndTomorrowAreLabelled() {
        // "tomorrow" depends on the time zone, so pin one: 2023-11-14 12:00 UTC, with an event 26 hours later (the 15th)
        val old = java.util.TimeZone.getDefault(); java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"))
        try {
            val now = 1_699_963_200_000L
            val v = CalendarData.vars(listOf(CalendarData.Event("Holiday", now + 26 * 3_600_000L, now + 50 * 3_600_000L, true)), now)
            assertEquals("All day", v["event1_time"]); assertEquals("Tomorrow", v["event1_day"]); assertEquals("0", v["events_today"])
        } finally { java.util.TimeZone.setDefault(old) }
    }

    @Test fun weatherCodesBecomeWordsAndIcons() {
        assertEquals("Clear" to "sunny", WeatherData.describe(0, true)); assertEquals("Clear" to "nightlight", WeatherData.describe(0, false))
        assertEquals("rainy", WeatherData.describe(63, true).second); assertEquals("snowing", WeatherData.describe(73, true).second)
        assertEquals("thunderstorm", WeatherData.describe(95, true).second); assertEquals("foggy", WeatherData.describe(45, true).second)
        assertEquals("cloud", WeatherData.describe(12345, true).second) // an unknown code is still something
    }

    private val sample = """{"current":{"temperature_2m":22.6,"apparent_temperature":21.9,"weather_code":2,"is_day":1},"daily":{"temperature_2m_max":[26.2],"temperature_2m_min":[16.8]}}"""

    @Test fun anOpenMeteoAnswerIsRead() {
        val w = WeatherData.parseNow(sample)!!
        assertEquals(22.6, w.temp, 1e-9); assertEquals(2, w.code); assertTrue(w.day)
        val v = WeatherData.vars(w, "Paris", false)
        assertEquals("23", v["temp"]); assertEquals("°C", v["temp_unit"]); assertEquals("Partly cloudy", v["weather_text"]); assertEquals("partly_cloudy_day", v["weather_icon"])
        assertEquals("26", v["hi"]); assertEquals("17", v["lo"]); assertEquals("Paris", v["city"])
        assertEquals("°F", WeatherData.vars(w, "x", true)["temp_unit"])
    }

    @Test fun noDataYetIsDashesNotACrash() {
        assertNull(WeatherData.parseNow("""{"nope":1}""")); assertNull(WeatherData.parseNow("not json"))
        assertEquals("--", WeatherData.vars(null, "Paris", false)["temp"])
    }

    @Test fun citySearchResultsAreRead() {
        val p = WeatherData.parsePlaces("""{"results":[{"name":"Paris","admin1":"Île-de-France","country":"France","latitude":48.85,"longitude":2.35},{"name":"Paris","admin1":"Texas","country":"United States","latitude":33.66,"longitude":-95.55}]}""")
        assertEquals(2, p.size); assertEquals("Île-de-France, France", p[0].detail); assertEquals(33.66, p[1].lat, 1e-9)
        assertTrue(WeatherData.parsePlaces("{}").isEmpty()); assertTrue(WeatherData.parsePlaces("garbage").isEmpty())
    }

    @Test fun stepsAreTheDifferenceFromTheDaysFirstReading() {
        assertEquals(1500, StepsData.today(10_000, 8_500)); assertEquals(0, StepsData.today(8_500, 8_500))
        assertEquals(300, StepsData.today(300, 50_000)) // the phone restarted: the counter began again, so all of it is today
    }

    @Test fun batteryIconFollowsTheLevel() {
        assertEquals("battery_full", app.plait.forge.engine.icons.Icons.batteryIcon(95)); assertEquals("battery_3_bar", app.plait.forge.engine.icons.Icons.batteryIcon(50))
        assertEquals("battery_alert", app.plait.forge.engine.icons.Icons.batteryIcon(5))
    }

    @Test fun mediaButtonsAreValidTapsAndOthersAreNot() {
        val v = app.plait.forge.engine.icons.TapActions
        assertTrue(v.valid("media:play_pause")); assertTrue(v.valid("media:next")); assertTrue(v.valid("media:previous"))
        assertFalse(v.valid("media:eject")); assertFalse(v.valid("media:"))
    }

    @Test fun everyDataDesignDeclaresItsNeedsSoThePermissionCardShows() {
        val dir = java.io.File("../content/src/main/assets/templates")
        val dataDesigns = dir.listFiles { f -> f.name.matches(Regex("(up_next|next_event|weather_.*|now_.*|steps_.*)\\.json")) }!!
        assertTrue(dataDesigns.size >= 8)
        for (f in dataDesigns) assertTrue(f.name, cards(TemplateJson.parse("x", f.readText()).template!!).isNotEmpty())
    }
}

/** The names of the data sources a design asks the person about (the ones with a card). */
internal fun cards(t: app.plait.forge.engine.spec.Template): Set<String> = app.plait.forge.engine.data.DataSources.needed(t).filter { it.showsCard }.map { it.id }.toSet()
