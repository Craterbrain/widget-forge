package app.plait.forge.engine.spec

import org.json.JSONObject

/**
 * What the design format has gained since schema 1, and how a design says it needs it.
 *
 * The schema number changes only when an old reader would misread a design (a field changes meaning). Features are for what a design *adds*: a design that uses one lists it in `requires`,
 * and a reader that does not know it refuses the design with a sentence, instead of showing a quietly different widget (an animation that stands still, a tap that does nothing).
 */
object DesignFeatures {
    const val ANIM = "anim"
    const val PAUSE = "anim.pause"
    const val TOOLS = "tools"

    /** The features this build understands. */
    val KNOWN: Set<String> = setOf(ANIM, PAUSE, TOOLS)

    /** The features [t] uses. */
    fun required(t: Template): Set<String> = buildSet {
        t.layers.forEach { l ->
            l.anim?.let { add(ANIM); if (it.pause > 0f) add(PAUSE) }
            // the switches and the counts kept on the widget are taps an older app would ignore
            if (l.tap.startsWith("sys:") || l.tap.startsWith("state:")) add(TOOLS)
        }
    }

    /** The features a design's JSON asks for. */
    fun listed(o: JSONObject): List<String> = o.optJSONArray("requires")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
}

/**
 * Brings an older design up to the current schema, one step at a time. There are none yet (the schema is still 1); the next change that cannot be read by the old code adds a step here and
 * raises [SCHEMA_VERSION], and every design saved before it keeps opening.
 */
object DesignMigrations {
    /** `from` -> a function that turns a design of schema `from` into one of schema `from + 1`. */
    internal val STEPS: Map<Int, (JSONObject) -> JSONObject> = emptyMap()

    internal fun migrate(o: JSONObject, from: Int, to: Int = SCHEMA_VERSION, steps: Map<Int, (JSONObject) -> JSONObject> = STEPS): JSONObject {
        var cur = o
        for (v in from until to) cur = (steps[v] ?: continue)(cur).also { it.put("schema", v + 1) }
        return cur
    }
}
