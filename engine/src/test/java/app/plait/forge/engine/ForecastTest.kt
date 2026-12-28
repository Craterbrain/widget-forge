package app.plait.forge.engine

import app.plait.forge.engine.data.Need
import app.plait.forge.engine.data.WeatherData
import app.plait.forge.engine.spec.WidgetReply
import org.junit.Assert.*
import org.junit.Test

class ForecastTest {
    private val answer = """{"current":{"time":"2026-12-28T10:15","temperature_2m":21.4,"apparent_temperature":20.0,"weather_code":2,"is_day":1},
      "hourly":{"time":["2026-12-28T10:00","2026-12-28T11:00","2026-12-28T12:00","2026-12-28T13:00","2026-12-28T14:00","2026-12-28T15:00","2026-12-28T16:00","2026-12-28T17:00"],
        "temperature_2m":[20.0,21.6,23.2,24.4,24.9,24.1,22.0,20.4],"weather_code":[2,2,1,0,0,3,61,61],"is_day":[1,1,1,1,1,1,1,0]},
      "daily":{"time":["2026-12-28","2026-12-29","2026-12-30","2026-12-31","2027-01-01","2027-01-02"],"temperature_2m_max":[25.0,23.0,22.0,21.0,24.0,26.0],"temperature_2m_min":[16.0,15.0,14.0,13.0,15.0,17.0],
        "weather_code":[2,61,3,0,0,1],"precipitation_probability_max":[20,70,30,5,0,10],"sunrise":["2026-12-28T07:12","","","","",""],"sunset":["2026-12-28T17:12","","","","",""]}}"""

    @Test fun theForecastIsRead() {
        val w = WeatherData.parseNow(answer)!!
        assertEquals(6, w.hours.size); assertEquals(5, w.days.size)
        val v = WeatherData.vars(w, "Paris", false)
        assertEquals("21", v["temp"]); assertEquals("20", v["rain"]); assertEquals("24", v["h3_temp"]) // the hours after 10:15: 11, 12, 13...
        assertEquals("25", v["h4_temp"]); assertEquals("23", v["d1_hi"]); assertEquals("rainy", v["d1_icon"]); assertEquals("70", v["d1_rain"])
        assertTrue(v["sunrise"]!!.contains("7")); assertEquals("cloud", WeatherData.vars(null, "x", false)["h1_icon"])
    }

    @Test fun anOlderCachedAnswerStillReads() {
        val w = WeatherData.parseNow("""{"current":{"temperature_2m":22.6,"weather_code":2,"is_day":1},"daily":{"temperature_2m_max":[26.2],"temperature_2m_min":[16.8]}}""")!!
        assertTrue(w.hours.isEmpty() && w.days.isEmpty()); assertEquals("--", WeatherData.vars(w, "x", false)["d1_hi"])
    }

    @Test fun aForecastDesignIsAcceptedAndAsksForWeather() {
        val layers = (1..3).joinToString(",") { i ->
            """{"type":"text","text":"{h${i}_time}","x":${i * 0.3 - 0.1},"y":0.3,"size":0.1,"color":"@ink","font":"quicksand_bold"},
               {"type":"icon","icon":"material-fill:{h${i}_icon}","x":${i * 0.3 - 0.1},"y":0.5,"size":0.2,"color":"@accent"},
               {"type":"text","text":"{h${i}_temp}°","x":${i * 0.3 - 0.1},"y":0.75,"size":0.12,"color":"@ink","font":"fredoka"}"""
        }
        val t = WidgetReply.parse("""{"schema":1,"name":"Today","size":"medium","radius":0.2,"bg":"@bg1","palette":{"bg1":"#ffe3ec","bg2":"#ffc2d6","ink":"#7a1d3f","accent":"#dc286a","card":"#fff7fa","oncard":"#7a1d3f"},"layers":[$layers]}""")
        assertEquals(9, t.layers.size); assertTrue(Need.WEATHER in Need.of(t))
    }

    @Test fun badIconsAreRefused() {
        fun reply(icon: String) = """{"schema":1,"name":"x","size":"small","bg":"@bg1","palette":{"bg1":"#ffffff","bg2":"#eeeeee","ink":"#000000","accent":"#ff0000","card":"#ffffff","oncard":"#000000"},"layers":[{"type":"icon","icon":"$icon","x":0.5,"y":0.5,"size":0.3,"color":"@ink"}]}"""
        WidgetReply.parse(reply("material-fill:favorite"))
        assertThrows(IllegalArgumentException::class.java) { WidgetReply.parse(reply("https://evil/x.png")) }
        assertThrows(IllegalArgumentException::class.java) { WidgetReply.parse(reply("material-fill:{secret}")) }
    }
}
