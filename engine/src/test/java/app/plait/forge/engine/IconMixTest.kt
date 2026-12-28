package app.plait.forge.engine

import app.plait.forge.engine.icons.IconMaker
import app.plait.forge.engine.icons.IconMix
import org.junit.Assert.assertEquals
import org.junit.Test

class IconMixTest {
    @Test fun orderedMixVisitsEveryCombinationEvenWhenCountsShareFactors() {
        val shapes = IconMaker.SHAPES.map { it.first }
        val looks = IconMaker.Look.entries.filter { it != IconMaker.Look.ORIGINAL }
        for (s in 1..shapes.size) for (l in 1..looks.size) for (c in 1..6) {
            val cycle = IconMix.combinations(shapes.take(s).toSet(), looks.take(l).toSet(), (1..c).toSet())
            assertEquals(s * l * c, cycle.size)
            assertEquals(cycle.size, cycle.distinct().size)
        }
    }
}
