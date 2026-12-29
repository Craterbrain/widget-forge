package app.plait.forge.engine.data

import android.content.Context
import java.time.LocalDate
import java.time.temporal.IsoFields

/**
 * Numbers a widget keeps for itself: glasses of water, a tally, a ticked habit. They belong to one placed widget (its id) and never leave the phone.
 * A tap on the widget carries a spec `state:<name>:<op>:<widget id>[:day|week]` (see [Op]); a value that has a period starts again from zero when the day or week turns.
 * A design reads them as `{s_<name>}`, `{s_<name>_pct}` (of the goal, 0..100), `{s_<name>_left}` and `{s_<name>_icon}` (`check` once it is above zero, else nothing).
 */
object WidgetState {
    private const val FILE = "forge_state"
    private val NAME = Regex("s_(\\w+?)(_pct|_left|_icon)?")

    sealed interface Op {
        data class Add(val n: Int) : Op
        data object Toggle : Op
        data object Reset : Op
    }

    fun parseOp(s: String): Op? = when {
        s == "toggle" -> Op.Toggle
        s == "reset" -> Op.Reset
        Regex("[+-]\\d{1,6}").matches(s) -> Op.Add(s.toInt())
        else -> null
    }

    /** The key a period is stored under: the day number or the ISO week, so the value is dropped once it changes. */
    fun periodKey(period: String, today: LocalDate): String = when (period) {
        "day" -> today.toEpochDay().toString()
        "week" -> "${today.get(IsoFields.WEEK_BASED_YEAR)}-${today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}"
        else -> ""
    }

    fun next(current: Int, op: Op): Int = when (op) {
        is Op.Add -> (current + op.n).coerceIn(0, 999_999)
        Op.Toggle -> if (current > 0) 0 else 1
        Op.Reset -> 0
    }

    /** What a stored cell `value|period|key` is worth on [today]. */
    fun read(cell: String?, today: LocalDate): Int {
        val p = cell?.split('|') ?: return 0
        val v = p.getOrNull(0)?.toIntOrNull() ?: return 0
        val period = p.getOrNull(1).orEmpty()
        return if (period.isEmpty() || p.getOrNull(2) == periodKey(period, today)) v else 0
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private fun key(id: Int, name: String) = "$id/$name"

    fun get(ctx: Context, id: Int, name: String, today: LocalDate = LocalDate.now()): Int = read(prefs(ctx).getString(key(id, name), null), today)

    /** Runs the tap [spec]; false if it is not a state spec. */
    fun tap(ctx: Context, spec: String, today: LocalDate = LocalDate.now()): Boolean {
        val tap = app.plait.forge.engine.spec.TapSpec.parse(spec)?.takeIf { it.kind == "state" } ?: return false
        val p = tap.arg.split(':')
        if (p.size < 3) return false
        val op = parseOp(p[1]) ?: return false
        val id = p[2].toIntOrNull() ?: return false
        val period = p.getOrNull(3).orEmpty().takeIf { it == "day" || it == "week" }.orEmpty()
        if (!Regex("\\w+").matches(p[0])) return false
        val v = next(get(ctx, id, p[0], today), op)
        prefs(ctx).edit().putString(key(id, p[0]), "$v|$period|${periodKey(period, today)}").apply()
        return true
    }

    fun forget(ctx: Context, id: Int) {
        val e = prefs(ctx).edit()
        prefs(ctx).all.keys.filter { it.startsWith("$id/") }.forEach { e.remove(it) }
        e.apply()
    }

    /** The variables for the `s_...` names a design uses; [goal] is what 100% means. */
    fun vars(ctx: Context, id: Int, used: Set<String>, goal: Int, today: LocalDate = LocalDate.now()): Map<String, String> = buildMap {
        for (u in used) {
            val m = NAME.matchEntire(u) ?: continue
            val v = get(ctx, id, m.groupValues[1], today)
            put(u, when (m.groupValues[2]) {
                "_pct" -> if (goal > 0) "${(v * 100 / goal).coerceIn(0, 100)}" else "0"
                "_left" -> "${(goal - v).coerceAtLeast(0)}"
                "_icon" -> if (v > 0) "check" else ""
                else -> "$v"
            })
        }
    }

    /** Pretty made-up values for the gallery and the editor. */
    val SAMPLE = mapOf(
        "_id" to "0", "s_water" to "5", "s_water_pct" to "62", "s_water_left" to "3", "s_count" to "12", "s_count_pct" to "40",
    ) + (1..7).flatMap { n -> listOf("s_d$n" to "${n % 2}", "s_d${n}_icon" to if (n % 2 == 1) "check" else "") } +
        (1..6).flatMap { n -> listOf("s_c$n" to "${n % 2}", "s_c${n}_icon" to if (n % 2 == 1) "check" else "") }
}
