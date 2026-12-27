package app.plait.forge.engine.render

/** What a design shows in the gallery and editor before the person has chosen a photo, for the few designs that need a particular kind of picture. */
object SamplePhotos {
    /** The Pop-out designs (parameter `who`) are made for a subject cut out of its photo: show one, not a rectangle that hides the words. */
    fun assetFor(paramId: String): String? = if (paramId == "who") "asset:samples/cutout.png" else null
}
