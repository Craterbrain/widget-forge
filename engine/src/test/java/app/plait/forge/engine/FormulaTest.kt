package app.plait.forge.engine

import app.plait.forge.engine.kwgt.Formula
import org.junit.Assert.*
import org.junit.Test

class FormulaTest {
    private val g = mapOf<String, Any>("side" to 100.0, "on" to 1.0, "name" to "clear")
    private fun n(e: String, w: Double = 200.0, h: Double = 120.0) = Formula({ g[it] }, w, h).number(e)

    @Test fun arithmeticAndPrecedence() {
        assertEquals(7.0, n("1+2*3")!!, 1e-9); assertEquals(9.0, n("(1+2)*3")!!, 1e-9)
        assertEquals(-2.0, n("-2")!!, 1e-9); assertEquals(0.5, n("1/2")!!, 1e-9); assertEquals(1.0, n("7%3")!!, 1e-9)
    }

    @Test fun theSidePatternRealPresetsUse() {
        assertEquals(100.0 / (277.0 / 6), n("\$gv(side)/(277/6)\$")!!, 1e-9)
        assertEquals(100.0 / 3.378, n("\$gv(side)/3.378\$")!!, 1e-9)
    }

    @Test fun canvasSizeAndConditions() {
        assertEquals(120.0, n("\$if(si(rwidth)>si(rheight), si(rheight), si(rwidth))\$")!!, 1e-9)
        assertEquals(60.0, n("\$mu(floor, if(si(rwidth)<si(rheight),si(rwidth),si(rheight))/2)\$")!!, 1e-9)
        assertEquals(3.0, n("if(gv(on)=1, 3, 4)")!!, 1e-9)
        assertEquals(5.0, n("if(gv(on)=0, 3, gv(on)=1, 5, 6)")!!, 1e-9) // chained conditions
    }

    @Test fun stringsAndColoursCompare() {
        val f = Formula({ g[it] }, 1.0, 1.0)
        assertEquals("#FF112233", f.value("if(gv(name)=clear, #FF112233, #FFFFFFFF)"))
        assertEquals("rain", f.text("rain"))
    }

    @Test fun whatItCannotRunIsNullNotAGuess() {
        assertNull(n("\$wi(temp)\$")); assertNull(n("\$gv(missing)*2\$")); assertNull(n("1+")); assertNull(n("lv(x)+1"))
        assertNull(n("\$mi(title)\$ and \$bi(level)\$")) // text mixed with several formulas is not one number
    }

    @Test fun nestedCallsAndIf() {
        assertEquals(10.0, n("mu(max, 3, mu(floor, 10.9))")!!, 1e-9)
        assertEquals(4.0, n("if(1=1, if(2=3, 1, 4), 9)")!!, 1e-9)
    }
}
