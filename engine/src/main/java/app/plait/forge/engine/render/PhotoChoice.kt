package app.plait.forge.engine.render

/** A gallery value is its photos' paths joined with `|`; which one a widget shows depends on the time. */
internal object PhotoChoice {
    const val SEPARATOR = "|"

    fun paths(value: String?): List<String> = value.orEmpty().split(SEPARATOR).filter { it.isNotBlank() }

    /** The photo to show at [nowMs]: the first, or, when [cycleMin] > 0, the next one every that many minutes. */
    fun pick(value: String?, cycleMin: Int, nowMs: Long): String? {
        val all = paths(value)
        if (all.isEmpty()) return null
        if (cycleMin <= 0 || all.size == 1) return all.first()
        return all[((nowMs / 60_000L / cycleMin) % all.size).toInt()]
    }

    /** The frame to show [phase] of the way (0..1) through an animation whose frames are the value's paths (a GIF turned into pictures). */
    fun frame(value: String?, phase: Float): String? {
        val all = paths(value)
        if (all.isEmpty()) return null
        return all[(phase.coerceIn(0f, 0.9999f) * all.size).toInt()]
    }
}
