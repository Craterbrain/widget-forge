package app.plait.forge.engine.spec

/**
 * The numbers an animated design lives within. One place, because the renderer, the layouts, the checker and the AI prompt must all agree
 * (a test compares the intervals with the layout files).
 */
object AnimLimits {
    /** Frames in a loop. A pause is frames that look the same and share one picture, so this is well above [MAX_PICTURES]. */
    const val MAX_FRAMES = 60
    /** Different pictures in a loop: about as many as fit the launcher's picture memory at a useful size. */
    const val MAX_PICTURES = 24
    /** Above this many frames a loop plays fast (with a short cross-fade); at this many or fewer, in slow steps. */
    const val SLOW_UP_TO = 12
    const val FAST_INTERVAL_MS = 110
    const val SLOW_INTERVAL_MS = 450

    fun intervalMs(frames: Int) = if (frames > SLOW_UP_TO) FAST_INTERVAL_MS else SLOW_INTERVAL_MS
    /** How long one loop of [frames] frames takes, in seconds. */
    fun loopSeconds(frames: Int) = frames * intervalMs(frames) / 1000f
}
