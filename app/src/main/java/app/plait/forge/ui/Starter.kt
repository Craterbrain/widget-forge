package app.plait.forge.ui

import app.plait.forge.engine.spec.*

/** A blank design to start from; it borrows the palette and colourways of the first built-in so they match the library. */
object Starter {
    fun blank(builtIn: List<Template>): Template {
        val base = builtIn.first()
        return Template(
            id = "new", name = "My widget", category = "Mine", size = WidgetSize.SMALL,
            bg = Fill.Linear(listOf("@bg1", "@bg2"), 135f), radius = 0.2f, palette = base.palette, colorways = base.colorways,
            layers = listOf(Layer.Clock("h:mm", "HH:mm", 0.5f, 0.5f, 0.28f, "@ink", "playfair_bold")),
        )
    }
}
