package app.plait.forge.engine.data

import android.content.Context
import app.plait.forge.engine.spec.Layer
import app.plait.forge.engine.spec.TapSpec
import app.plait.forge.engine.spec.Template
import java.util.concurrent.CopyOnWriteArrayList

/** What a person must do before a [DataSource] can read anything. The app turns this into a card with one button. */
sealed interface Access {
    /** Nothing to grant. */
    data object None : Access
    /** A runtime permission, asked with the system dialog. */
    data class Permission(val name: String) : Access
    /** A Settings screen the person visits: an Intent action; with [forThisApp] the screen is pointed at this app (`package:` data). */
    data class Settings(val action: String, val forThisApp: Boolean = false) : Access
    /** The host app has its own way (the weather source asks for a city). It looks the source up by [DataSource.id]. */
    data object Custom : Access
}

/**
 * A kind of data a design can show: `{temp}`, `{steps}`, `{event_next}`... Add one with [DataSources.register] and every design that names
 * one of its variables gets it: the permission card, the sample values in the gallery, the refresh, the AI prompt's list of what exists.
 *
 * A source reads from the phone on [variables] (fast: use what [refresh] cached) and is only asked when a placed design uses one of its names.
 */
interface DataSource {
    /** Short stable name (`weather`); the host app uses it to find its own setup screen for [Access.Custom]. */
    val id: String
    /** What the card is called ("Weather"). */
    val label: String
    /** One sentence after "This ": what is read and where it goes, in plain words. */
    val why: String
    val access: Access get() = Access.None
    /** Whether the card is shown. A source that reads nothing private (the phone's own storage and memory) has no need of one. */
    val showsCard: Boolean get() = true
    /** Does this source provide the variable [name] (without braces)? */
    fun provides(name: String): Boolean
    /** True once the person has given what [access] asks for. */
    fun isReady(ctx: Context): Boolean = true
    /**
     * The values now. [used] is every variable the design names (so work can be skipped); [known] holds what is already decided:
     * the design's own parameters, the built-ins, and `_id`, the id of the widget being drawn (0 in a preview).
     */
    fun variables(ctx: Context, used: Set<String>, known: Map<String, String>): Map<String, String>
    /** Pretty made-up values for the gallery and the editor, so a design is judged before any permission is given. */
    val sample: Map<String, String>
    /** Bring what [variables] reads up to date. Blocking: runs off the main thread, only while a placed widget needs this source. [uses] is the values of each such widget. */
    fun refresh(ctx: Context, uses: List<Map<String, String>>) {}
}

/**
 * The data sources one engine knows. Each [app.plait.forge.engine.Forge] has its own, starting from the built-in ones, so two engines in a process do not see each other's additions.
 * [DataSources] is the shared default that `Forge(context)` uses when none is given.
 */
class DataSourceRegistry(initial: List<DataSource> = BuiltInSources.all) {
    private val all = CopyOnWriteArrayList<DataSource>(initial)

    val list: List<DataSource> get() = all.toList()

    /** Adds [s], replacing a source with the same id (so a host can swap a built-in for its own). */
    fun register(s: DataSource) { all.removeAll { it.id == s.id }; all += s }

    fun unregister(id: String) { all.removeAll { it.id == id } }

    fun byId(id: String): DataSource? = all.firstOrNull { it.id == id }

    /** The sources a design draws on. A name the person fills in (a parameter called `city`) is theirs, not data from the phone. */
    fun needed(t: Template): Set<DataSource> {
        val vars = variablesUsed(t)
        val params = t.params.map { it.id }.toSet()
        return list.filter { s -> vars.any { v -> v !in params && s.provides(v) } }.toSet()
    }

    companion object {
        private val NAME = Regex("\\{(\\w+)\\}")

        /** The registry `Forge(context)` uses unless given another. */
        val default = DataSourceRegistry()

        /** The variable names used anywhere in a design's text, icons, rings and tap targets. */
        fun variablesUsed(t: Template): Set<String> {
            val out = HashSet<String>()
            // a design that moves only while something is true (a record while music plays) uses that value, though no layer shows it
            if (t.animateWhen.isNotEmpty()) out += t.animateWhen
            fun scan(s: String) { NAME.findAll(s).forEach { out += it.groupValues[1] } }
            // a tap that flips a switch (`sys:dnd`) needs the same say-so as showing its state
            t.layers.forEach { l -> TapSpec.parse(l.tap)?.takeIf { it.kind == "sys" }?.let { out += "sys_" + it.arg.substringBefore('{') } }
            t.layers.forEach { l ->
                when (l) {
                    is Layer.Text -> scan(l.text)
                    is Layer.Icon -> { scan(l.icon); scan(l.tap) }
                    is Layer.Image -> scan(l.tap)
                    is Layer.Shape -> scan(l.tap)
                    is Layer.Ring -> out += l.value
                    else -> {}
                }
            }
            return out
        }
    }
}

/** The shared default registry, for code that has no [app.plait.forge.engine.Forge] to ask. */
object DataSources {
    private val r get() = DataSourceRegistry.default
    val list: List<DataSource> get() = r.list
    fun register(s: DataSource) = r.register(s)
    fun unregister(id: String) = r.unregister(id)
    fun byId(id: String): DataSource? = r.byId(id)
    fun variablesUsed(t: Template): Set<String> = DataSourceRegistry.variablesUsed(t)
    fun needed(t: Template): Set<DataSource> = r.needed(t)
}

/** A source whose names are a few prefixes: `temp` stands for `temp`, `temp_unit`... The common case. */
abstract class PrefixSource(private val prefixes: List<String>) : DataSource {
    override fun provides(name: String) = prefixes.any { p -> name == p || name.startsWith(p + "_") }
}
