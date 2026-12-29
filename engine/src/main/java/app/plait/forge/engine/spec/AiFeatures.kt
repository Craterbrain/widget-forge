package app.plait.forge.engine.spec

/**
 * What the "Design with AI" prompt can teach an assistant, one feature at a time. The base prompt only covers shapes, text, clocks and plain icons;
 * each feature a person picks adds its own few lines. The same definitions say what [WidgetReply] accepts back (which `{names}`, tap specs, ring values),
 * so the prompt can never promise something the app then rejects.
 */
object AiFeatures {
    class Feature(
        val id: String, val label: String, val group: String,
        /** A few words under the chip: what you get. */
        val hint: String,
        /** Words in a person's description that suggest this feature. */
        val keywords: List<String>,
        /** The lines this feature adds to the prompt. */
        val prompt: String,
        /** `{names}` it makes available in text. */
        val variables: Set<String> = emptySet(),
        /** `{names}` that stand for an icon name (`material-fill:{play_icon}`). */
        val iconVariables: Set<String> = emptySet(),
        /** Values a ring layer may show. */
        val rings: Set<String> = emptySet(),
        /** Tap specs it allows: a prefix ending in `:`, or a full spec. */
        val taps: Set<String> = emptySet(),
    )

    val GROUPS = listOf("Time and day", "Live info", "Phone", "Tap to do", "Look")

    private fun hours(suffix: String) = (1..6).map { "h$it$suffix" }
    private fun days(vararg s: String) = (1..5).flatMap { d -> s.map { "d${d}_$it" } }

    val ALL: List<Feature> = listOf(
        Feature("time", "Date and time", "Time and day", "Clock, date, other time zones", listOf("clock", "date", "time", "world", "zone", "weekday", "month"),
            "Date and time. Each clock layer shows one pattern, so build a date from several. Patterns: h:mm (3:07), hh:mm (03:07), H:mm (24-hour), a (AM or PM), EEEE (Monday), EEE (Mon), MMMM (December), MMM (Dec), d (28), dd (08), yyyy (2026), EEE, MMM d (Mon, Dec 28). Up to three clocks. An optional clock field shiftMin (minutes ahead of local time, for example 540, or -300) makes a world clock; name the city in a text layer."),
        Feature("battery", "Battery and year", "Time and day", "Battery level, year progress", listOf("battery", "power", "charge", "charging", "year", "progress", "days left"),
            "Battery and year: {battery_pct} (with its % sign), {year}, {day_of_year}, {year_pct}, {days_left_in_year}. An icon may be material-fill:{battery_icon} (follows the level) or material-fill:{charge_icon} (shows charging). A ring value may be \"battery\" or \"year_pct\".",
            variables = setOf("battery_pct", "year", "day_of_year", "year_pct", "days_left_in_year"), iconVariables = setOf("battery_icon", "charge_icon"), rings = setOf("battery", "year_pct")),
        Feature("weather", "Weather now", "Live info", "Temperature, conditions, rain, sunrise", listOf("weather", "temperature", "rain", "sunny", "sunrise", "sunset", "forecast", "cloud"),
            "Weather, now: {temp} (a number; add the unit yourself or use {temp_unit}), {temp_unit}, {weather_text}, {hi}, {lo}, {feels}, {rain} (chance of rain today, a number), {city}, {sunrise}, {sunset}. For the icon write material-fill:{weather_icon}; the app picks the right sun, cloud or rain icon. The app asks for the city when the widget is added.",
            variables = setOf("temp", "temp_unit", "weather_text", "hi", "lo", "feels", "rain", "city", "sunrise", "sunset"), iconVariables = setOf("weather_icon")),
        Feature("hourly", "Hourly forecast", "Live info", "The next six hours", listOf("hourly", "hours", "next hours", "tonight", "later"),
            "Weather, the next six hours: {h1_time} (like 3 PM), {h1_temp}, material-fill:{h1_icon}, up to {h6_time}, {h6_temp}, {h6_icon}. A forecast is a row or column of repeated groups (time, icon, temperature) with h1, h2, h3... Never write sample temperatures or times.",
            variables = hours("_time").toSet() + hours("_temp"), iconVariables = hours("_icon").toSet()),
        Feature("daily", "5-day forecast", "Live info", "Tomorrow and the days after", listOf("five day", "5-day", "week", "daily", "tomorrow", "next days"),
            "Weather, the next five days (d1 is tomorrow): {d1_name} (like Tue), {d1_hi}, {d1_lo}, material-fill:{d1_icon}, {d1_text}, {d1_rain}, up to d5. A forecast is a row or column of repeated groups. Never write sample day names or temperatures.",
            variables = days("name", "hi", "lo", "text", "rain").toSet(), iconVariables = days("icon").toSet()),
        Feature("calendar", "Calendar events", "Live info", "Your next events", listOf("calendar", "event", "events", "agenda", "schedule", "meeting", "appointment", "up next"),
            "Calendar: {events_today} (how many today), {event_next} (title and time of the next event), {event1_title}, {event1_time}, {event1_day}, up to event3. The app asks for calendar access when the widget is added. Leave room for empty lines when there are fewer events.",
            variables = setOf("events_today", "event_next") + (1..3).flatMap { listOf("event${it}_title", "event${it}_time", "event${it}_day") }),
        Feature("music", "Music", "Live info", "Song, artist, play buttons", listOf("music", "song", "playing", "player", "spotify", "album", "track"),
            "Music: {music_title}, {music_artist}. Icons that act on whatever is playing: set the layer's tap field to media:play_pause, media:next or media:previous. The play button icon is material-fill:{play_icon} (switches between play and pause). Make buttons at least 0.2 of the height. The app asks for notification access when the widget is added.",
            variables = setOf("music_title", "music_artist"), iconVariables = setOf("play_icon"), taps = setOf("media:")),
        Feature("steps", "Steps", "Live info", "Today's step count", listOf("steps", "walk", "walking", "fitness", "step"),
            "Steps: {steps}, {steps_pct} (0 to 100 of the goal), {steps_goal}. A ring value may be \"steps_pct\". The app asks for activity permission when the widget is added.",
            variables = setOf("steps", "steps_pct", "steps_goal"), rings = setOf("steps_pct")),
        Feature("phone", "Phone health", "Phone", "Storage, memory, network, alarm", listOf("storage", "memory", "ram", "uptime", "wifi", "network", "alarm", "temperature of the phone", "phone health"),
            "Phone: {storage_pct} (0 to 100 used), {storage_free} (like 46 GB), {storage_total}, {ram_pct}, {ram_free}, {uptime} (like 2d 5h), {battery_temp}, {net} (Wi-Fi, Mobile data or Offline; its icon is material-fill:{net_icon}), {next_alarm} (like 7:00 AM), {alarm_in} (like 8h 20m). A ring value may be \"storage_pct\", \"ram_pct\" or \"battery\".",
            variables = setOf("storage_pct", "storage_free", "storage_total", "ram_pct", "ram_free", "uptime", "battery_temp", "net", "next_alarm", "alarm_in"),
            iconVariables = setOf("net_icon"), rings = setOf("storage_pct", "ram_pct", "battery")),
        Feature("screen", "Screen time", "Phone", "Time on the phone today", listOf("screen time", "usage", "phone time", "hours on"),
            "Screen time today: {screen_time} (like 2h 40m), {screen_hours}, {screen_pct} (0 to 100 of six hours; a ring value may be \"screen_pct\"). The app asks for usage access when the widget is added; only the total is shown.",
            variables = setOf("screen_time", "screen_hours", "screen_pct"), rings = setOf("screen_pct")),
        Feature("switches", "Quick switches", "Tap to do", "Flashlight, silent, Do Not Disturb, brightness", listOf("flashlight", "torch", "toggle", "switch", "do not disturb", "dnd", "brightness", "silent", "quiet", "mute", "sound"),
            "Quick switches: a layer's tap field may be sys:torch (flashlight), sys:ringer (sound or vibrate), sys:dnd (Do Not Disturb) or sys:brightness (cycles brightness). Show the state with material-fill:{torch_icon}, material-fill:{ringer_icon}, material-fill:{dnd_icon} and the texts {torch_state}, {ringer_state}, {dnd_state}, {brightness_text}. Put the tap on a button-sized layer (at least 0.2 of the height). The app asks for Do Not Disturb or brightness access when the widget is added.",
            variables = setOf("torch_state", "ringer_state", "dnd_state", "brightness_text", "brightness_pct"), iconVariables = setOf("torch_icon", "ringer_icon", "dnd_icon"), taps = setOf("sys:torch", "sys:ringer", "sys:dnd", "sys:brightness")),
        Feature("counters", "Counters and trackers", "Tap to do", "Water, tally, habits, checklist", listOf("water", "counter", "count", "tally", "habit", "tracker", "checklist", "to-do", "todo", "tick", "streak"),
            "Counters kept on the widget itself. A layer's tap field is state:NAME:OP:{_id} with an optional :day or :week at the end (the count starts over each day or week). NAME is letters and digits (water, d1, task2); OP is +1, -1, toggle or reset. Examples: state:water:+1:{_id}:day and state:d1:toggle:{_id}:week. Show it with {s_NAME} (the number), {s_NAME_pct} (0 to 100 of the goal; a ring value may be \"s_NAME_pct\"), {s_NAME_left} (how many to go) and material-fill:{s_NAME_icon} (a check mark once the count is above zero, nothing before). Add a top-level field \"goal\" (a whole number, default 10) for what 100% means. Put each tap on a button-sized layer (at least 0.2 of the height); a toggle suits a checklist row or a day of the week.",
            taps = setOf("state:")),
        Feature("apps", "Open apps and links", "Tap to do", "Camera, maps, websites, calls, apps", listOf("shortcut", "launch", "open", "camera", "dialer", "maps", "browser", "search", "dock", "link", "website", "url", "call", "text message", "phone number", "app"),
            "Opening things: a layer's tap field may be act:camera, act:phone, act:messages, act:contacts, act:alarms, act:calendar, act:music, act:gallery, act:maps, act:browser, act:search, act:voice, act:assistant, act:email, act:settings, act:wifi or act:bluetooth; or url:https://example.com (a web page), tel:+15551234 (opens the dialer), sms:+15551234 (opens a message), or app:com.example.app (an installed app, by its Android package name; only if you are sure of it). Put it on an icon or card at least 0.2 of the height. A search bar is a wide rounded rectangle with act:search, a search icon and the hint text. Only use links, numbers and apps I asked for.",
            taps = setOf("act:", "url:", "tel:", "sms:", "app:")),
        Feature("sound", "Play a sound", "Tap to do", "Your own recording or audio file", listOf("sound", "audio", "voice", "record", "recording", "recorded", "play a", "chime", "bell", "clip", "message from"),
            "Playing a sound: set a layer's tap field to exactly sound:{clip}. You cannot supply the audio: the person records a clip or chooses an audio file when they add the widget (one clip, shared by every layer that uses it), so never describe what the sound is, only make a button for it (a round card with a play or speaker icon, at least 0.2 of the height) and a short label such as Tap to play.",
            taps = setOf("sound:{clip}")),
        Feature("emoji", "Emoji and stickers", "Look", "Color emoji and sticker icons", listOf("emoji", "sticker", "cute", "kawaii", "cartoon", "animal", "bunny", "cat", "heart", "flower"),
            "Emoji and stickers: an icon layer may be emoji:NAME, a color 3D emoji (its color field is ignored), for example emoji:sparkles, rabbit-face, cat-face, strawberry, red-heart, rainbow, glowing-star, crescent-moon, butterfly, cherry-blossom, sun, cloud, fire, musical-note, ribbon, cherries, sunflower, teddy-bear, cupcake, seedling, four-leaf-clover. There are about 750; a name is the lowercase words joined by dashes (for example face-with-tears-of-joy). Add \"style\":\"sticker\" for a white sticker edge and an optional \"rotate\" (-45 to 45) for a tilt."),
        Feature("motion", "Motion", "Look", "Things that bob, sway, twinkle", listOf("animate", "animation", "moving", "float", "floating", "twinkle", "bounce", "swim", "falling", "snow"),
            "Motion: text, icon and shape layers may have a \"motion\" field: bob (up and down), sway (rock), pulse (grow and shrink), twinkle (fade in and out), rise or fall (drift up or down), swim (cross the widget). Use it on one to four small things; a moving widget redraws a few times a second, which costs battery."),
        Feature("anim", "Custom animation", "Look", "Looping movement built from tracks and copies", listOf("animated", "animation", "loop", "looping", "zoom", "scroll", "retro", "synthwave", "grid", "starfield", "ripple", "rain", "snow", "parallax", "endless", "forever"),
            "Custom animation (advanced). Any text, icon or shape layer may have an \"anim\" object that loops while the widget is shown. It is built from two things.\n" +
            "Tracks move one property from \"from\" to \"to\" over a cycle: p is dx or dy (added to the layer's x or y, canvas fractions), rotate (degrees added), scale (multiplies the size), sx or sy (multiply a shape's width or height), alpha (multiplies opacity, 0 to 1). Optional ease: linear (default), in (starts slow, speeds up: things coming toward you), in3 (more so), out, inout. Optional mode: bounce (goes to \"to\" and smoothly back, so it always closes) or loop, the default (jumps from \"to\" straight back to \"from\" every cycle, so use it only on a layer that cannot be seen at that moment: alpha 0, size 0 or off the widget). One track per property, at most 6.\n" +
            "Copies: \"repeat\": N makes N copies of the layer, each a share (1/N) of a cycle behind the last, and then the set loops with no seam by itself. Optional \"step\": {\"x\":0.02,\"y\":0,\"rotate\":10} moves each copy a little more than the one before; optional \"jitter\": {\"x\":0.3,\"y\":0.2,\"seed\":7} scatters the copies the same way every time. At most ${Anim.MAX_REPEAT} copies per layer and ${Anim.MAX_COPIES} in all.\n" +
            "Pause: \"pause\" in the anim object (0 to 0.9, default 0) is the share of the loop the animation rests at the end, in its starting pose, before playing again (a shine that sweeps every few seconds, a bell that rings and waits). Pauses are free, because frames that look the same cost nothing, but only ${AnimLimits.MAX_PICTURES} different pictures fit, so give a long pause a high frames count: frames 40 with pause 0.6 is about 16 moving pictures and a rest of 2.6 seconds.\n" +
            "Add a top-level \"frames\" (2 to ${AnimLimits.MAX_FRAMES}, default 16): it sets how long the loop is. On Android 16 and newer the animation then plays smoothly at the screen's frame rate; on older phones it plays as that many pictures, and above ${AnimLimits.SLOW_UP_TO} they play fast with a short cross-fade (about ${1000 / AnimLimits.FAST_INTERVAL_MS} a second: 16 frames is ${"%.1f".format(AnimLimits.loopSeconds(16))} seconds, ${AnimLimits.MAX_FRAMES} is ${"%.1f".format(AnimLimits.loopSeconds(AnimLimits.MAX_FRAMES))} seconds), at ${AnimLimits.SLOW_UP_TO} or fewer in slow steps (about ${Math.round(1000f / AnimLimits.SLOW_INTERVAL_MS)} a second). Animation is optional, but every animation repeats forever and so must close, or the picture jumps and the app refuses the design: what is showing when it stops playing must match its starting pose, and a layer may only jump back (at the end of a cycle, or anywhere in the loop) while it cannot be seen (alpha 0, size 0 or off the widget). So: use bounce for movement that stays on screen; start a looping layer at alpha 0 or scale 0 (or end it at one of those, or off the widget); and leave cycles unset when there are copies (the app then picks the setting that closes). swim, rise, fall and spin amounts must be whole numbers.\n" +
            "Example, a retro grid whose horizontal lines rush toward you (a full-width thin rectangle at the horizon, nine copies; it ends off the bottom of the widget and starts at alpha 0, so the loop closes): {\"type\":\"rect\",\"x\":0.5,\"y\":0.5,\"w\":1,\"h\":0.012,\"fill\":\"@accent\",\"anim\":{\"repeat\":9,\"tracks\":[{\"p\":\"dy\",\"from\":0,\"to\":0.56,\"ease\":\"in\"},{\"p\":\"sy\",\"from\":0.3,\"to\":2.5,\"ease\":\"in\"},{\"p\":\"alpha\",\"from\":0,\"to\":1,\"ease\":\"in\"}]}}. Example, a shine that sweeps across every few seconds (frames 40): a thin tall rectangle {\"type\":\"rect\",\"x\":0.5,\"y\":0.5,\"w\":0.07,\"h\":1.5,\"fill\":\"#ffffff\",\"rotate\":18,\"alpha\":0.25,\"anim\":{\"pause\":0.6,\"tracks\":[{\"p\":\"dx\",\"from\":-0.75,\"to\":0.75}]}} (it starts and ends off the widget, so the loop closes). Example, ripples spreading from a point: an ellipse with fill \"#00000000\" (transparent), a stroke color and strokeWidth 0.01, anim repeat 3 with tracks scale 0 to 2 (ease out) and alpha 0.9 to 0."),
        Feature("text", "Text effects", "Look", "Glow, spacing, capitals, tilt, two colors", listOf("fancy", "glow", "neon", "tilt", "capitals", "uppercase", "gradient text"),
            "Text effects, optional fields on text layers: \"caps\" (true for CAPITAL LETTERS), \"spacing\" (letter spacing, -0.05 to 0.5), \"shadow\" (glow, 0 to 0.05), \"rotate\" (-45 to 45 degrees) and \"color2\" (a second color the text fades to). Clock layers take caps, spacing and color2."),
        Feature("shapes", "Shape effects", "Look", "Outlines, shadows, gradients", listOf("outline", "shadow", "gradient", "glass", "border", "stroke", "frosted"),
            "Shape effects, optional fields on shapes: \"stroke\" (outline color) with \"strokeWidth\" (0 to 0.05), \"shadow\" (0 to 0.05) and a gradient fill written {\"colors\":[\"@accent\",\"@bg2\"],\"angle\":90} instead of one color. A glass card is a rounded rectangle with a faint white fill (alpha 0.2 to 0.35) and a white outline of alpha 0.5."),
    )

    fun byId(id: String): Feature? = ALL.firstOrNull { it.id == id }

    // ---- what a reply may use: everything any feature offers, so a reply is judged on its own, not on which chips were ticked ----
    val variables: Set<String> = ALL.flatMapTo(HashSet()) { it.variables }
    val iconVariables: Set<String> = ALL.flatMapTo(HashSet()) { it.iconVariables }
    val rings: Set<String> = ALL.flatMapTo(HashSet()) { it.rings }
    /** `{s_water}`, `{s_d1_icon}`...: names a counter makes up. */
    val counterVariable = Regex("s_[a-z0-9]{1,12}(_pct|_left|_icon)?")

    /**
     * Is [spec] a tap a reply may carry? Any tap the app can run, so a person who likes a design gets the links, calls and apps in it.
     * A sound is only `sound:{clip}`, with the clip supplied by the person (a pasted design cannot bring audio). Not a spec that names a parameter the reply cannot have.
     * What the ones that leave the app do is the person's to judge: the preview lists where each goes (see `TapActions.isExternal`).
     */
    fun tapAllowed(spec: String): Boolean = spec == SOUND_TAP ||
        (TapSpec.parse(spec)?.kind != "sound" && '{' !in spec.replace("{_id}", "") && app.plait.forge.engine.icons.TapActions.valid(spec))

    /** The one sound tap a reply may use: the clip is a parameter the person fills in (record or choose a file) when adding the widget. */
    const val SOUND_TAP = "sound:{clip}"

    // ---- the prompt ----

    /** The sentence about the size: only the one that was asked for, or all three when the person left it open. */
    private fun sizeLine(size: WidgetSize?): String = when (size) {
        WidgetSize.SMALL -> "Size: \"small\" (a square 2x2 widget). Set \"size\" to \"small\"."
        WidgetSize.MEDIUM -> "Size: \"medium\" (a wide 4x2 widget: its width is 2.27 times its height, so a circle needs w = h / 2.27). Set \"size\" to \"medium\"."
        WidgetSize.LARGE -> "Size: \"large\" (a square 4x4 widget). Set \"size\" to \"large\"."
        null -> "Size is \"small\" (square 2x2), \"medium\" (wide 4x2: width is 2.27 times height, so a circle needs w = h / 2.27) or \"large\" (square 4x4); default to medium."
    }

    /** The part every request gets: the JSON rules, shapes, text, clocks and plain icons. */
    fun core(size: WidgetSize?): String = """Design one original Android widget for Widget Forge from my description at the end. If the description is empty or only gives a size, ask what I want and wait. Otherwise reply with ONE valid JSON object only: no Markdown, images, code or explanation; double quotes, leading zeroes on decimals, no comments or trailing commas.

${sizeLine(size)} Use schema 1 and only the fields below. Choose a short name. Give it a clear focal point, strong contrast and breathing room; check the widest text, avoid collisions and keep important content inside the rounded edges.

Always include palette with six #RRGGBB colors: bg1, bg2, ink, accent, card, oncard. Use @ink on @bg1 or @bg2 and @oncard on @card, and role references everywhere so the design can be recolored. bg is a role or a gradient like the example. radius is 0 to 0.5. Fonts: quicksand, quicksand_bold, dmserif, fredoka, playfair_bold, pacifico, sys_sans, sys_mono.

layers is 1 to 40 objects, back to front. Each has type and center x,y in 0..1 from the top left. w is a fraction of the widget's width; h and text size are fractions of its height. Optional alpha 0..1. Types:
- rect, ellipse, triangle, rtriangle, arch, scallop, hexagon or heart: w, h, fill. Optional radius and rotate in degrees. rtriangle has its right angle at bottom left.
- text: text, size, color, font. Short labels.
- clock: format, size, color, font. "h:mm" is the live time, "EEE, MMM d" the live date. Up to three clocks. Never hardcode a time or date.
- icon: icon, size, color. Write material-fill:name (for example favorite, star, bolt, water_drop, air, thermostat, location_on, schedule, directions_walk, music_note, cake, coffee, spa, wb_sunny, nightlight).
- ring: w, h, color, stroke (0.02 to 0.3), value (a live number, see below).
Use align "center" for text and clocks, size at least 0.08 on small or medium, 0.04 on large. No other fields, external image files or formulas; approximate anything unsupported with shapes."""

    /** The base prompt with the size left open (for tests and for a host that has no size yet). */
    val CORE: String get() = core(null)

    private const val LIVE = "Live values are written in braces inside text and update by themselves. Use them instead of typing numbers or words that change (a widget that types a forecast, a count or an event is static and wrong the next day). Only the names listed here exist."

    /** The whole prompt for [features], with [example] (a design as JSON) for structure, and the person's [description] at the end. */
    fun prompt(size: WidgetSize?, features: Collection<Feature>, example: String, description: String = ""): String = buildString {
        append(core(size)).append('\n')
        val chosen = ALL.filter { it in features }
        if (chosen.isNotEmpty()) {
            append("\nFeatures to use in this widget:\n")
            if (chosen.any { it.variables.isNotEmpty() || it.rings.isNotEmpty() }) append(LIVE).append('\n')
            chosen.forEach { append("- ").append(it.prompt).append('\n') }
        }
        // the example is for structure only, but it must not contradict the size that was asked for
        append("\nWorking example for structure only. Invent a fresh layout for my request:\n").append(if (size != null) example.trim().replace("\"size\":\"medium\"", "\"size\":\"${size.name.lowercase()}\"") else example.trim())
        append("\n\nMy widget description (size, purpose, colors, mood, layout and details):\n").append(description.trim())
    }

    /** About how many words a prompt is, for a size hint in the picker. */
    fun words(text: String): Int = text.split(Regex("\\s+")).count { it.isNotEmpty() }

    /** Features a description seems to ask for (by its words), in menu order. */
    fun suggest(description: String): List<Feature> {
        val d = description.lowercase()
        if (d.isBlank()) return emptyList()
        return ALL.filter { f -> f.keywords.any { k -> Regex("\\b" + Regex.escape(k) + "(s|es)?\\b").containsMatchIn(d) } }
    }
}
