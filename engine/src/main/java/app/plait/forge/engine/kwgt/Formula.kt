package app.plait.forge.engine.kwgt

import kotlin.math.*

/**
 * A small evaluator for Kustom's number formulas, enough for the sizes and positions most presets compute from a few
 * globals: `$gv(side)/(277/6)$`, `$if(si(rwidth)>si(rheight), si(rheight), si(rwidth))$`, `$mu(floor, x/3)$`.
 * Anything it does not know (weather, music, local variables...) makes the whole formula null, and the caller keeps the
 * static value stored next to it. [global] gives a global's value by name; [rwidth] and [rheight] are the canvas size in units.
 */
internal class Formula(private val global: (String) -> Any?, private val rwidth: Double, private val rheight: Double) {
    private class Unknown : Exception()

    fun number(expr: String): Double? = value(expr) as? Double
    fun text(expr: String): String? = value(expr)?.let { if (it is Double) (if (it == floor(it)) it.toLong().toString() else it.toString()) else it.toString() }

    fun value(expr: String): Any? = try {
        val s = expr.trim().let { if (it.startsWith("$") && it.endsWith("$") && it.count { c -> c == '$' } == 2) it.substring(1, it.length - 1) else it }
        if ('$' in s) null else Parser(s).run()
    } catch (e: Unknown) { null } catch (e: RuntimeException) { null }

    private inner class Parser(val s: String) {
        var i = 0
        fun run(): Any { val v = or(); ws(); if (i != s.length) throw Unknown(); return v }
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun peek(): Char = if (i < s.length) s[i] else '\u0000'
        fun eat(c: Char): Boolean { ws(); return if (peek() == c) { i++; true } else false }
        fun truthy(v: Any) = when (v) { is Double -> v != 0.0; is Boolean -> v; else -> v.toString().isNotEmpty() }
        fun num(v: Any): Double = when (v) { is Double -> v; is Boolean -> if (v) 1.0 else 0.0; else -> v.toString().toDoubleOrNull() ?: throw Unknown() }

        fun or(): Any { var l = and(); while (eat('|')) { val r = and(); l = truthy(l) || truthy(r) }; return l }
        fun and(): Any { var l = cmp(); while (eat('&')) { val r = cmp(); l = truthy(l) && truthy(r) }; return l }
        fun cmp(): Any {
            val l = add(); ws()
            val op = when { s.startsWith("<=", i) -> "<="; s.startsWith(">=", i) -> ">="; s.startsWith("!=", i) -> "!="; peek() == '<' -> "<"; peek() == '>' -> ">"; peek() == '=' -> "="; else -> return l }
            i += op.length; val r = add()
            if (op == "=" || op == "!=") { val eq = if (l is Double || r is Double) num(l) == num(r) else l.toString().equals(r.toString(), true); return if (op == "=") eq else !eq }
            val a = num(l); val b = num(r)
            return when (op) { "<" -> a < b; ">" -> a > b; "<=" -> a <= b; else -> a >= b }
        }
        fun add(): Any { var l = mul(); while (true) { ws(); l = when (peek()) { '+' -> { i++; num(l) + num(mul()) }; '-' -> { i++; num(l) - num(mul()) }; else -> return l } } }
        fun mul(): Any { var l = unary(); while (true) { ws(); l = when (peek()) { '*' -> { i++; num(l) * num(unary()) }; '/' -> { i++; num(l) / num(unary()) }; '%' -> { i++; num(l) % num(unary()) }; else -> return l } } }
        fun unary(): Any { ws(); if (peek() == '-') { i++; return -num(unary()) }; return primary() }
        fun primary(): Any {
            ws()
            if (eat('(')) { val v = or(); if (!eat(')')) throw Unknown(); return v }
            if (peek().isDigit() || peek() == '.') { val st = i; while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++; return s.substring(st, i).toDouble() }
            if (peek() == '#') { val st = i; i++; while (i < s.length && s[i].isLetterOrDigit()) i++; return s.substring(st, i) }
            if (peek() == '"') { val st = ++i; while (i < s.length && s[i] != '"') i++; return s.substring(st, i++) }
            val st = i; while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_')) i++
            if (st == i) throw Unknown()
            val name = s.substring(st, i)
            if (eat('(')) {
                val args = mutableListOf<() -> Any>()
                ws()
                if (peek() == ')') i++ else while (true) {
                    // arguments are evaluated lazily so if() only evaluates the branch it takes
                    val from = i; var depth = 0
                    while (i < s.length && !(depth == 0 && (s[i] == ',' || s[i] == ')'))) { if (s[i] == '(') depth++; if (s[i] == ')') depth--; i++ }
                    val sub = s.substring(from, i); args += { Parser(sub).run() }
                    if (eat(',')) continue
                    if (eat(')')) break
                    throw Unknown()
                }
                return call(name, args)
            }
            return name // a bare word is a string ("clear", "ALWAYS")
        }

        fun ifCall(a: List<() -> Any>): Any {
            var k = 0
            while (k + 1 < a.size) { if (truthy(a[k]())) return a[k + 1](); k += 2 }
            if (a.size % 2 == 1) return a.last()()
            throw Unknown()
        }

        fun call(name: String, a: List<() -> Any>): Any = when (name) {
            "gv" -> global(a[0]().toString()) ?: throw Unknown()
            "si" -> when (a[0]().toString()) { "rwidth" -> rwidth; "rheight" -> rheight; "darkmode" -> 1.0; else -> throw Unknown() }
            "if" -> ifCall(a)
            "ce" -> {
                // colour effect: only "alpha" (set the opacity as a percentage) is supported
                val c = a[0]().toString(); if (a[1]().toString() != "alpha") throw Unknown()
                val argb = c.removePrefix("#").toLongOrNull(16) ?: throw Unknown()
                val pct = num(a[2]()).coerceIn(0.0, 100.0)
                "#%02X%06X".format((255 * pct / 100).roundToInt(), argb and 0xFFFFFF)
            }
            "mu" -> {
                val op = a[0]().toString().lowercase(); val x = num(a[1]())
                when (op) { "floor" -> floor(x); "ceil" -> ceil(x); "round" -> x.roundToInt().toDouble(); "abs" -> abs(x); "sqrt" -> sqrt(x); "sin" -> sin(Math.toRadians(x)); "cos" -> cos(Math.toRadians(x))
                    "min" -> min(x, num(a[2]())); "max" -> max(x, num(a[2]())); "pow" -> x.pow(num(a[2]())); else -> throw Unknown() }
            }
            else -> throw Unknown()
        }
    }
}
