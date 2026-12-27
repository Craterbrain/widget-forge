package app.plait.forge.engine.spec

/** The newest template format this build can read. */
const val SCHEMA_VERSION = 1

enum class WidgetSize(val cellsW: Int, val cellsH: Int, val defaultWidthDp: Int, val defaultHeightDp: Int) {
    SMALL(2, 2, 110, 110), MEDIUM(4, 2, 250, 110), LARGE(4, 4, 250, 250);
}

enum class Align { LEFT, CENTER, RIGHT }

/** One thing drawn on the canvas. Positions and sizes are fractions of the canvas, so a design scales to any widget size. */
sealed interface Layer {
    /** Text from variables: `{battery_pct}`. Drawn into the bitmap. */
    data class Text(
        val text: String, val x: Float, val y: Float, val size: Float,
        val color: Int, val align: Align, val bold: Boolean,
    ) : Layer

    /** A date or time pattern (`h:mm`, `EEE, MMM d`). Shown by a native TextClock in a widget, so it ticks with no wakeups. */
    data class Clock(
        val format: String, val format24: String, val x: Float, val y: Float, val size: Float,
        val color: Int, val align: Align, val bold: Boolean,
    ) : Layer

    data class Rect(val x: Float, val y: Float, val w: Float, val h: Float, val radius: Float, val color: Int) : Layer

    /** A progress ring; `value` names a variable holding 0..100. */
    data class Ring(
        val x: Float, val y: Float, val w: Float, val h: Float,
        val stroke: Float, val color: Int, val value: String,
    ) : Layer
}

data class Template(
    val id: String, val name: String, val size: WidgetSize,
    val bg: Int, val radius: Float, val layers: List<Layer>,
) {
    /** Layers a widget hands to native views instead of the bitmap. */
    val clocks: List<Layer.Clock> get() = layers.filterIsInstance<Layer.Clock>()

    /** True when the bitmap shows something that changes: it must be redrawn on a schedule. */
    val needsRedraw: Boolean
        get() = layers.any { it is Layer.Ring || (it is Layer.Text && VARIABLE.containsMatchIn(it.text)) }

    companion object { val VARIABLE = Regex("\\{(\\w+)\\}") }
}
