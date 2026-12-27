package app.plait.forge.engine

import android.content.Context
import app.plait.forge.engine.spec.Parsed
import app.plait.forge.engine.spec.Template
import app.plait.forge.engine.spec.TemplateJson

/** The templates that ship in the app. Later: user designs and imported packs behind the same calls. */
object Catalog {
    fun ids(ctx: Context): List<String> = ctx.assets.list("templates").orEmpty().map { it.removeSuffix(".json") }.sorted()

    fun parse(ctx: Context, id: String): Parsed =
        runCatching { TemplateJson.parse(id, ctx.assets.open("templates/$id.json").bufferedReader().use { it.readText() }) }
            .getOrElse { Parsed(null, listOf("cannot read $id: ${it.message}")) }

    fun load(ctx: Context, id: String): Template? = parse(ctx, id).template
}
