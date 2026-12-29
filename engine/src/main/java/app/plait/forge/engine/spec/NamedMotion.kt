package app.plait.forge.engine.spec

/**
 * A named motion, read from a layer's `motion` string `name`, `name:amount` or `name:amount@offset`: `bob` up and down, `sway` rock side to side, `swim` and `swimr` cross the widget
 * leftwards and rightwards [amount] times per loop, `rise` and `fall` the same upwards and downwards with a little drift, `pulse` grow and shrink, `twinkle` fade in and out,
 * `spin` turn [amount] times, `frames` step through a picture's photos. [offset] (0 to 1) moves the layer along the loop. One parser for every place that reads the string.
 */
data class NamedMotion(val name: String, val amount: Float = 1f, val offset: Float = 0f) {
    /** The string a layer stores for this. */
    fun format(): String = name + (if (amount != 1f || offset != 0f) ":" + fmt(amount) else "") + (if (offset != 0f) "@" + fmt(offset) else "")
    private fun fmt(v: Float) = if (v == Math.rint(v.toDouble()).toFloat()) v.toInt().toString() else v.toString()

    /** Travelling or turning a fractional number of times in one loop leaves a jump where the loop starts over. */
    val closes: Boolean get() = name !in TRAVELLING || amount == Math.rint(amount.toDouble()).toFloat()

    companion object {
        val NAMES = setOf("bob", "sway", "swim", "swimr", "rise", "fall", "pulse", "twinkle", "spin", "frames")
        private val TRAVELLING = setOf("swim", "swimr", "rise", "fall", "spin")

        /** Null for an empty string or a name that is not a motion. */
        fun parse(s: String): NamedMotion? {
            if (s.isEmpty()) return null
            val name = s.substringBefore(':').substringBefore('@')
            if (name !in NAMES) return null
            val amount = s.substringAfter(':', "").substringBefore('@').toFloatOrNull() ?: 1f
            val offset = s.substringAfter('@', "").toFloatOrNull() ?: 0f
            return NamedMotion(name, amount, offset)
        }
    }
}
