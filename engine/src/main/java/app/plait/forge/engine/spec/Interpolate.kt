package app.plait.forge.engine.spec

/** Fills `{name}` in [text] from [vars]; an unknown name becomes empty. */
internal fun interpolate(text: String, vars: Map<String, String>): String =
    Template.VARIABLE.replace(text) { vars[it.groupValues[1]] ?: "" }
