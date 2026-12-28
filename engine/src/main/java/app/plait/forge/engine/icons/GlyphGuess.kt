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
}
