package app.plait.forge.engine.data

import app.plait.forge.engine.spec.Layer
import app.plait.forge.engine.spec.Template

/**
 * What a design reads from the phone beyond the clock and battery. Each is opt-in: nothing is read, and no permission asked,
 * until a widget that uses it is added, and the person is told in plain words what it uses.
 */
enum class Need(val label: String, val why: String, val prefixes: List<String>) {
    CALENDAR("Calendar", "shows your next events. They never leave your phone.", listOf("event")),
    WEATHER("Weather", "shows the weather for the city you pick. Only the city's coordinates are sent, to Open-Meteo, a free service with no account.", listOf("temp", "weather", "hi", "lo", "city", "feels")),
    MUSIC("Music", "shows what is playing. Needs notification access so Android will tell us the song; nothing is read from your notifications.", listOf("music", "play_icon")),
    STEPS("Steps", "counts your steps today using the phone's step sensor. Needs permission to see your physical activity.", listOf("steps")),
    YOUTUBE("YouTube", "asks YouTube for the title and picture of the link you paste. Only the video or channel id in that link is sent; no account, nothing about you.", listOf("yt")),
    DND("Do Not Disturb", "switches Do Not Disturb on and off when you tap it, and shows whether it is on. Needs \"Do Not Disturb access\" in Settings; nothing about your calls or messages is read.", listOf("dnd", "sys_dnd")),
    BRIGHTNESS("Screen brightness", "changes how bright the screen is when you tap it. Needs \"Modify system settings\" in Settings; it changes nothing else.", listOf("brightness", "sys_brightness")),
    USAGE("Screen time", "adds up how long the screen was in use today. Needs \"Usage access\" in Settings; only the total is shown, which apps you used is never kept or shown.", listOf("screen"));

    companion object {
        private val NAME = Regex("\\{(\\w+)\\}")

        /** The variable names used anywhere in a design's text, icons and tap targets. */
        fun variablesUsed(t: Template): Set<String> {
            val out = HashSet<String>()
            fun scan(s: String) { NAME.findAll(s).forEach { out += it.groupValues[1] } }
            // a tap that flips a switch (`sys:dnd`) needs the same say-so as showing its state
            t.layers.forEach { l -> if (l.tap.startsWith("sys:")) out += "sys_" + l.tap.drop(4).substringBefore('{') }
            t.layers.forEach { l -> when (l) { is Layer.Text -> scan(l.text); is Layer.Icon -> { scan(l.icon); scan(l.tap) }; is Layer.Image -> scan(l.tap); is Layer.Shape -> scan(l.tap); is Layer.Ring -> out += l.value; else -> {} } }
            return out
        }

        /** The forecast names (`h1_temp`, `d3_icon`, `rain`, `sunset`) belong to weather too. */
        private fun weatherName(v: String) = v == "rain" || v == "sunrise" || v == "sunset" || Regex("[hd][1-9]_(time|temp|icon|name|hi|lo|text|rain)").matches(v)

        fun of(t: Template): Set<Need> {
            val vars = variablesUsed(t)
            val params = t.params.map { it.id }.toSet() // a name the person fills in is not data from the phone
            return entries.filter { n -> vars.any { v -> v !in params && ((n == WEATHER && weatherName(v)) || n.prefixes.any { p -> v == p || v.startsWith(p + "_") || (p == "event" && v.startsWith("event")) || (p == "temp" && v.startsWith("temp")) }) } }.toSet()
        }
    }
}
