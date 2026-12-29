package app.plait.forge.engine.spec

/** The newest template format this build can read. */
const val SCHEMA_VERSION = 1

enum class WidgetSize(val cellsW: Int, val cellsH: Int, val defaultWidthDp: Int, val defaultHeightDp: Int) {
    SMALL(2, 2, 110, 110), MEDIUM(4, 2, 250, 110), LARGE(4, 4, 250, 250);
}

enum class Align { LEFT, CENTER, RIGHT }
enum class ShapeKind { RECT, ELLIPSE, HEART, ARCH, SCALLOP, TRIANGLE, RTRIANGLE, HEXAGON, ARC, SLICE }

/**
 * A color in a template: `#rgb`, `#rrggbb`, `#aarrggbb`, or `@role` from the template's palette.
 * Roles are what make a colorway a one-tap swap.
 */
typealias Ink = String

/** A fill: one color or a linear gradient (angle in degrees, 0 = left to right, 90 = top to bottom). */
sealed interface Fill {
    data class Solid(val color: Ink) : Fill
    data class Linear(val colors: List<Ink>, val angle: Float) : Fill
}

/** One thing drawn on the canvas. Positions and sizes are fractions of the canvas, so a design fits any widget size. */
sealed interface Layer {
    val x: Float
    val y: Float
    val rotate: Float
    val alpha: Float
    fun at(x: Float, y: Float): Layer

    /** What a tap on this layer does in a widget, see [app.plait.forge.engine.icons.TapActions]; empty for nothing. */
    val tap: String get() = ""

    /** A looping movement in an animated widget (`bob`, `sway`, `swim`, `swimr`, `rise`, `fall`, `pulse`, `twinkle`, `spin`, each as `name[:amount][@offset]`), see [app.plait.forge.engine.render.Motion]; empty for none. */
    val motion: String get() = ""

    /** The animation of this layer, built from tracks and copies (see [Anim]); null for none. Text, icons, shapes and pictures can have one. */
    val anim: AnimSpec? get() = null

    /** Does this layer move at all (a named [motion] or an [anim])? */
    val moves: Boolean get() = motion.isNotEmpty() || anim != null

    /** Text from variables (`{battery_pct}`, `{name}`); `\n` starts a new line. Drawn into the bitmap. */
    data class Text(
        val text: String, override val x: Float, override val y: Float, val size: Float, val color: Ink,
        val font: String = DEFAULT_FONT, val align: Align = Align.CENTER, val shadow: Float = 0f,
        override val rotate: Float = 0f, override val alpha: Float = 1f, val caps: Boolean = false, val spacing: Float = 0f,
        /** A second color: the text fades from [color] at the top to this at the bottom. */
        val color2: Ink? = null,
        override val tap: String = "", override val motion: String = "", override val anim: AnimSpec? = null,
    ) : Layer { override fun at(x: Float, y: Float) = copy(x = x, y = y) }

    /** A date or time pattern (`h:mm`, `EEE, MMM d`) shown by a native TextClock, so it ticks with no wakeups. Cannot rotate. */
    data class Clock(
        val format: String, val format24: String, override val x: Float, override val y: Float, val size: Float, val color: Ink,
        val font: String = DEFAULT_FONT, val align: Align = Align.CENTER, override val alpha: Float = 1f,
        val caps: Boolean = false, val spacing: Float = 0f,
        /** Show the time this many minutes from now (a clock for the next or previous minute); a native TextClock cannot, so it is drawn. */
        val shiftMin: Int = 0,
        val color2: Ink? = null,
        override val tap: String = "",
    ) : Layer {
        override val rotate: Float get() = 0f
        override fun at(x: Float, y: Float) = copy(x = x, y = y)
    }

    data class Shape(
        val kind: ShapeKind, override val x: Float, override val y: Float, val w: Float, val h: Float,
        val radius: Float, val fill: Fill, val stroke: Ink? = null, val strokeWidth: Float = 0f, val shadow: Float = 0f,
        override val rotate: Float = 0f, override val alpha: Float = 1f,
        /** Sweep of an arc or slice, degrees from the top. */
        val sweep: Float = 360f,
        /** `hour` or `minute`: turn with the clock (an analog hand), about the pivot. [rotate] is added to it. */
        val spin: String = "",
        /** Where it turns, as canvas fractions; negative means its own center. */
        val pivotX: Float = -1f, val pivotY: Float = -1f,
        override val tap: String = "", override val motion: String = "", override val anim: AnimSpec? = null,
    ) : Layer { override fun at(x: Float, y: Float) = copy(x = x, y = y) }

    /** A ring of small marks (clock ticks, a battery meter): [count] marks of [w] x [h] canvas-height fractions around a circle of diameter [size]. [value] names a 0..100 variable that lights that share of them; empty lights all. */
    data class Ticks(
        override val x: Float, override val y: Float, val size: Float, val count: Int, val w: Float, val h: Float, val color: Ink,
        val round: Boolean = false, val value: String = "", override val alpha: Float = 1f, override val tap: String = "",
    ) : Layer {
        override val rotate: Float get() = 0f
        override fun at(x: Float, y: Float) = copy(x = x, y = y)
    }

    /** A progress ring; `value` names a variable holding 0..100. */
    data class Ring(
        override val x: Float, override val y: Float, val w: Float, val h: Float,
        val stroke: Float, val color: Ink, val value: String, override val alpha: Float = 1f, override val tap: String = "",
    ) : Layer {
        override val rotate: Float get() = 0f
        override fun at(x: Float, y: Float) = copy(x = x, y = y)
    }

    /**
     * An icon from the bundled catalog (`set:name`, e.g. `iconoir:heart`, `phosphor-fill:cat`, `material:alarm`), or `app:<package>` for an
     * installed app's own icon. [icon] may name a variable (`material:{battery_icon}`) so it changes with the phone. A square of [size] x the
     * canvas height. [weight] scales the line of an outline set. [style] stores the glyph and
     * background finishes using [app.plait.forge.engine.icons.JellyStyle.key].
     */
    data class Icon(
        val icon: String, override val x: Float, override val y: Float, val size: Float, val color: Ink,
        val weight: Float = 1f, override val rotate: Float = 0f, override val alpha: Float = 1f, override val tap: String = "",
        val style: String = "", override val motion: String = "", override val anim: AnimSpec? = null,
    ) : Layer { override fun at(x: Float, y: Float) = copy(x = x, y = y) }

    /** A month grid for today's month: weekday initials, the days, and today in a bubble. [w] and [h] are the grid's size. */
    data class Calendar(
        override val x: Float, override val y: Float, val w: Float, val h: Float, val font: String, val color: Ink,
        val accent: Ink, val onAccent: Ink, val weekdays: Boolean = true, override val alpha: Float = 1f, override val tap: String = "",
    ) : Layer {
        override val rotate: Float get() = 0f
        override fun at(x: Float, y: Float) = copy(x = x, y = y)
    }

    /** The user's photo for parameter [param] (type `image`), cropped to fill. */
    data class Image(
        val param: String, override val x: Float, override val y: Float, val w: Float, val h: Float,
        val kind: ShapeKind = ShapeKind.RECT, val radius: Float = 0f, val border: Ink? = null, val borderWidth: Float = 0f,
        val shadow: Float = 0f, override val rotate: Float = 0f, override val alpha: Float = 1f,
        /** A picture that ships inside the design (an imported widget's bitmap), as a path under the design's folder. Wins over [param]. */
        val src: String = "", override val tap: String = "",
        /** Paint the picture one color (an imported widget's "colorize"). */
        val tint: Ink? = null,
        /** With several photos (a gallery parameter): show the next one every this many minutes; 0 keeps the first. */
        val cycleMin: Int = 0, override val motion: String = "",
        /** `contain` shows the whole picture inside the box (a cut-out subject); empty fills the box, cropping. */
        val fit: String = "", override val anim: AnimSpec? = null,
    ) : Layer { override fun at(x: Float, y: Float) = copy(x = x, y = y) }
}

enum class ParamType { TEXT, DATE, IMAGE, GALLERY, AUDIO }

/**
 * Something the person fills in when they add the widget: a name, a date, a photo.
 * Text becomes `{id}`; a date becomes `{id_days}` (days until, negative once past), `{id_since}` and `{id_date}`.
 * A default date may be `+30` meaning thirty days from today.
 */
data class Param(val id: String, val type: ParamType, val label: String, val default: String = "")

data class Template(
    val id: String, val name: String, val category: String, val size: WidgetSize,
    val bg: Fill, val radius: Float, val layers: List<Layer>,
    val palette: Map<String, Int> = emptyMap(),
    val colorways: Map<String, Map<String, Int>> = emptyMap(),
    val params: List<Param> = emptyList(),
    val font: String = DEFAULT_FONT,
    /** Width / height the design was made for. When set, a widget shows the design at this shape, centered, whatever its size. */
    val designAspect: Float? = null,
    /** The design's own folder (imported fonts and pictures). Set by [app.plait.forge.engine.Library]; not part of the JSON. */
    val dir: String? = null,
    /** `auto` for a design of arbitrary colors (an import): its palette holds the original colors and Monet recolors them by lightness and hue. */
    val recolor: String? = null,
    /** An animated widget: the picture is drawn as [animFrames] frames that loop (see the layers' `motion`). 0 for a still. */
    val animFrames: Int = 0,
    /** Animate only while this variable is `1` (a record that spins only while music plays); empty to always animate. */
    val animateWhen: String = "",
) {
    /** The shape the design is drawn in: its own, or its size class's (a medium is wider than tall). A widget of another shape shows it centered at this shape, never stretched. */
    val shapeAspect: Float get() = designAspect ?: (size.defaultWidthDp.toFloat() / size.defaultHeightDp)

    /** Clock layers a widget hands to native TextClocks: only in a system face, see [Fonts]. */
    val clocks: List<Layer.Clock> get() = layers.filterIsInstance<Layer.Clock>().filter { it.isNative(this) }

    private val bitmapClocks: List<Layer.Clock> get() = layers.filterIsInstance<Layer.Clock>().filter { !it.isNative(this) }

    /** True when a clock is drawn into the picture and shows minutes or seconds: the widget must be redrawn every minute. */
    val animated: Boolean get() = animFrames > 1 && layers.any { it.moves }

    /**
     * In an animated design: the clocks drawn into the picture at the very top of the stack. They change by the minute while the frames loop unchanged, so they are drawn
     * as a separate transparent picture over the frames, and a new minute sends that one picture, not every frame again.
     */
    val animOverlay: List<Layer.Clock> get() = if (animated) layers.takeLastWhile { it is Layer.Clock && !it.isNative(this) }.filterIsInstance<Layer.Clock>() else emptyList()

    /** The design as the looping frames show it: without [animOverlay]. */
    fun withoutOverlay(): Template = animOverlay.let { o -> if (o.isEmpty()) this else copy(layers = layers.dropLast(o.size)) }

    /** Only [animOverlay], on a see-through background. */
    fun overlayOnly(): Template = copy(bg = Fill.Solid("#00000000"), layers = animOverlay)

    /** Whether the widget should be moving right now, given the current variable values. */
    fun animatingNow(vars: Map<String, String>): Boolean = animated && (animateWhen.isEmpty() || vars[animateWhen] == "1")

    val ticksEveryMinute: Boolean get() = bitmapClocks.any { MINUTE_FIELDS.containsMatchIn(it.format) } || layers.any { it is Layer.Shape && it.spin.isNotEmpty() }

    /** True when the bitmap shows something that changes: it must be redrawn on a schedule. */
    val needsRedraw: Boolean
        get() = bitmapClocks.isNotEmpty() || layers.any { it is Layer.Shape && it.spin.isNotEmpty() } || layers.any { it is Layer.Image && it.cycleMin > 0 } || layers.any { it is Layer.Ring || it is Layer.Calendar || (it is Layer.Icon && it.icon.contains('{')) || (it is Layer.Text && VARIABLE.containsMatchIn(it.text)) }

    /** Resolve an [Ink] to ARGB. An unknown role is hot magenta so a typo is visible, never invisible. */
    fun color(ink: Ink): Int = if (ink.startsWith("@")) palette[ink.drop(1)] ?: 0xFFFF00FF.toInt() else TemplateJson.parseColor(ink) ?: 0xFFFF00FF.toInt()

    fun withColorway(name: String?): Template {
        val c = colorways[name] ?: return this
        return copy(palette = palette + c)
    }

        companion object {
        val VARIABLE = Regex("\\{(\\w+)\\}")
        /** Pattern letters that change within the hour or the day: hour, minute, second, am/pm. */
        val MINUTE_FIELDS = Regex("[hHkKmsa]")
    }
}

/** Native only when a TextClock can do everything the layer asks: a system face, plain case and spacing, and a design that fills the widget. */
internal fun Layer.Clock.isNative(t: Template) = Fonts.isSystem(font) && !caps && spacing == 0f && shiftMin == 0 && color2 == null && t.designAspect == null

const val DEFAULT_FONT = "quicksand"
