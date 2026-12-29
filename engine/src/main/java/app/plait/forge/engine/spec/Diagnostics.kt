package app.plait.forge.engine.spec

/**
 * One thing wrong with a design, a pack or a reply. [text] is a sentence in English a person can read; [code] is a stable name for the kind of problem (`loop-not-closed`,
 * `newer-app`...), so a host that wants another language maps the code to its own sentence and falls back to [text]. [layer] is the layer it is about, when there is one.
 */
class Problem(val text: String, val code: String = Problems.codeOf(text), val layer: Int? = null) {
    override fun toString() = text
}

/**
 * What reading something gave: the [value] (null if it could not be used), the [errors] that stopped it and the [warnings] that did not (a design that opens with a note). Every way into the
 * engine that reads something from outside (a design, a `.forge` pack, an AI reply) returns this, so a host handles them all the same way.
 */
class Diagnosed<out T>(val value: T?, val errors: List<Problem> = emptyList(), val warnings: List<Problem> = emptyList()) {
    val ok: Boolean get() = value != null && errors.isEmpty()
    /** The first error as a sentence, or null. */
    val message: String? get() = errors.firstOrNull()?.text

    companion object {
        fun <T> failed(text: String) = Diagnosed<T>(null, listOf(Problem(text)))
    }
}

/** The kinds of problem the engine reports. */
object Problems {
    private val CODES = listOf(
        "needs a newer app" to "newer-app", "does not close" to "loop-not-closed", "different pictures" to "too-many-pictures", "not JSON" to "not-json", "invalid JSON" to "not-json", "Copy just the JSON" to "not-json",
        "isn't a Widget Forge pack" to "not-a-pack", "unknown type" to "unknown-layer", "unknown font" to "unknown-font", "bad color" to "bad-color", "color role" to "bad-color",
        "icons don't exist" to "unknown-icon", "Unsupported" to "unsupported", "too big" to "too-big", "too many" to "too-many",
    )

    /** Best-effort: the kind of problem a sentence from the engine describes, `other` if it is none of the known kinds. */
    fun codeOf(text: String): String = CODES.firstOrNull { text.contains(it.first, ignoreCase = true) }?.second ?: "other"
}

/** The ways in: each reads something from outside and says what happened the same way. Pure, so they are tested on the JVM; [app.plait.forge.engine.Forge] is the front door. */
object Diagnostics {
    fun design(json: String, id: String = "design"): Diagnosed<Template> = TemplateJson.parse(id, json).let { p ->
        if (p.template == null) Diagnosed(null, p.problems.map { Problem(it) }) else Diagnosed(p.template, warnings = p.problems.map { Problem(it) })
    }

    /** [iconExists] says whether this app has an icon, so a reply that names one it lacks is refused with which. */
    fun reply(text: String, iconExists: (String) -> Boolean): Diagnosed<Template> {
        val t = try { WidgetReply.parse(text) }
            catch (_: StackOverflowError) { return Diagnosed.failed("The reply is too deeply nested. Ask for a simpler widget.") }
            catch (_: org.json.JSONException) { return Diagnosed.failed("Check the reply for incomplete or invalid JSON.") }
            catch (e: IllegalArgumentException) { return Diagnosed.failed(e.message ?: "That reply can't be used.") }
        val missing = t.layers.filterIsInstance<Layer.Icon>().map { it.icon }.filter { '{' !in it && !iconExists(it) }.distinct()
        return if (missing.isEmpty()) Diagnosed(t) else Diagnosed.failed("These icons don't exist here: ${missing.joinToString()}. Ask the AI to pick others.")
    }

    fun pack(bytes: ByteArray): Diagnosed<app.plait.forge.engine.pack.Pack.Result> = try {
        app.plait.forge.engine.pack.Pack.read(bytes).let { Diagnosed(it, warnings = it.problems.map { p -> Problem(p) }) }
    } catch (e: app.plait.forge.engine.pack.Pack.Failure) { Diagnosed.failed(e.message ?: "That isn't a Widget Forge pack.") }
}
