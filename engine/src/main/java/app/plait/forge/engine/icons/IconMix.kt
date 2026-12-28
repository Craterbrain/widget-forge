package app.plait.forge.engine.icons

import app.plait.forge.engine.spec.ShapeKind

/** Rotate the palette each round so even equal shape and colour counts give every pairing. */
data class IconMix(val shape: ShapeKind, val look: IconMaker.Look, val color: Int) {
    companion object {
        fun combinations(shapes: Set<ShapeKind>, looks: Set<IconMaker.Look>, colors: Set<Int>): List<IconMix> {
            val palette = colors.toList()
            return buildList {
                repeat(palette.size) { offset ->
                    for (look in looks) for (shape in shapes) {
                        add(IconMix(shape, look, palette[(size % (looks.size * shapes.size) + offset) % palette.size]))
                    }
                }
            }
        }
    }
}
