package app.plait.forge.engine.icons

/**
 * A clean catalogue glyph for a well-known kind of app, picked from its name and package. Most apps have no themed (monochrome) icon layer, and the
 * silhouette of a coloured one is a blob; a crisp phone, camera or chat glyph reads far better at icon size.
 */
object GlyphGuess {
    private val rules: List<Pair<Regex, String>> = listOf(
        "dialer|phone|call" to "phosphor-fill:phone", "messag|sms|mms|chat|messenger|whatsapp|telegram|signal|discord|slack" to "phosphor-fill:chat-circle-dots",
        "camera" to "phosphor-fill:camera", "gallery|photos|pictures" to "phosphor-fill:images", "setting" to "phosphor-fill:gear-six", "clock|alarm|timer" to "phosphor-fill:clock",
        "calendar" to "phosphor-fill:calendar", "contact" to "phosphor-fill:address-book", "files|documents|downloads|filemanager" to "material-fill:folder",
        "chrome|browser|firefox|brave|duckduckgo|edge|opera|vanadium" to "phosphor-fill:globe", "gmail|mail|email|outlook|proton" to "phosphor-fill:envelope",
        "maps|navigation|waze|gps" to "phosphor-fill:map-pin", "vending|play ?store|app ?store|aurora|f-droid|fdroid" to "phosphor-fill:shopping-bag",
        "youtube|netflix|video|tv|twitch|vlc|player" to "phosphor-fill:play-circle", "music|spotify|podcast|radio|audio|sound" to "phosphor-fill:music-notes",
        "note|keep|memo|journal|diary" to "material-fill:sticky_note_2", "wallet|pay|bank|cash|venmo|paypal" to "phosphor-fill:wallet", "weather" to "phosphor-fill:cloud-sun",
        "health|fit|steps|workout" to "phosphor-fill:heartbeat", "search|assistant|google" to "phosphor-fill:magnifying-glass", "drive|cloud|dropbox|backup|sync" to "phosphor-fill:cloud",
        "game|play games|minecraft|roblox" to "phosphor-fill:game-controller", "book|reader|kindle|library" to "phosphor-fill:book-open", "uber|lyft|taxi|car|ride" to "phosphor-fill:car",
        "food|doordash|eats|restaurant|recipe" to "phosphor-fill:fork-knife", "instagram|facebook|snap|tiktok|twitter|reddit|social|pinterest" to "phosphor-fill:heart",
        "vpn|shield|security|authenticator|password" to "phosphor-fill:shield-check", "battery" to "phosphor-fill:battery-full", "wifi" to "phosphor-fill:wifi-high", "bluetooth" to "phosphor-fill:bluetooth",
        "mic|voice|recorder" to "phosphor-fill:microphone", "shop|amazon|ebay|etsy|cart" to "phosphor-fill:shopping-cart", "paint|draw|sketch|art" to "phosphor-fill:palette",
    ).map { (k, v) -> Regex(k, RegexOption.IGNORE_CASE) to v }

    /** The glyph id for an app, or null if nothing fits. The label is tried first (it is what a person sees), then the package name. */
    fun guess(pkg: String, label: String): String? =
        rules.firstOrNull { it.first.containsMatchIn(label) }?.second ?: rules.firstOrNull { it.first.containsMatchIn(pkg) }?.second

    private val emojis = mapOf(
        "phosphor-fill:phone" to "telephone-receiver", "phosphor-fill:chat-circle-dots" to "left-speech-bubble", "phosphor-fill:camera" to "camera", "phosphor-fill:images" to "framed-picture",
        "phosphor-fill:gear-six" to "gear", "phosphor-fill:calendar" to "tear-off-calendar", "phosphor-fill:address-book" to "notebook", "material-fill:folder" to "file-folder",
        "phosphor-fill:globe" to "globe-with-meridians", "phosphor-fill:envelope" to "envelope", "phosphor-fill:map-pin" to "round-pushpin", "phosphor-fill:shopping-bag" to "shopping-bags",
        "phosphor-fill:play-circle" to "play-button", "phosphor-fill:music-notes" to "musical-notes", "material-fill:sticky_note_2" to "memo", "phosphor-fill:wallet" to "purse",
        "phosphor-fill:cloud-sun" to "sun-behind-cloud", "phosphor-fill:heartbeat" to "beating-heart", "phosphor-fill:magnifying-glass" to "magnifying-glass-tilted-left", "phosphor-fill:cloud" to "cloud",
        "phosphor-fill:game-controller" to "video-game", "phosphor-fill:book-open" to "open-book", "phosphor-fill:car" to "automobile", "phosphor-fill:fork-knife" to "fork-and-knife-with-plate",
        "phosphor-fill:heart" to "red-heart", "phosphor-fill:shield-check" to "shield", "phosphor-fill:battery-full" to "battery", "phosphor-fill:microphone" to "studio-microphone",
        "phosphor-fill:shopping-cart" to "shopping-cart", "phosphor-fill:palette" to "artist-palette", "phosphor-fill:clock" to "bell",
    )

    /** The Fluent emoji that stands for a catalogue glyph from [guess] (a phone for the phone app, a camera for the camera), or null. */
    fun emoji(glyph: String): String? = emojis[glyph]?.let { "emoji:$it" }
}
