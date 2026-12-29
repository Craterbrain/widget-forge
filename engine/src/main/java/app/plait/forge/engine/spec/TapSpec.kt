package app.plait.forge.engine.spec

/**
 * A layer's tap as a design stores it, `kind:argument` (`tel:+15551234`, `act:camera`, `state:water:+1:12:day`), split once so nothing else has to count characters.
 * [kind] says which handler runs it; what [arg] means is that handler's business.
 */
data class TapSpec(val kind: String, val arg: String) {
    /** The string a design stores. */
    override fun toString() = "$kind:$arg"

    companion object {
        /** Null for an empty string or one with no kind. */
        fun parse(s: String): TapSpec? {
            val i = s.indexOf(':')
            return if (i <= 0) null else TapSpec(s.substring(0, i), s.substring(i + 1))
        }
    }
}
