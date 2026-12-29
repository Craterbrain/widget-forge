package app.plait.forge.engine.icons

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import app.plait.forge.engine.spec.TapSpec

/** One kind of tap, named by the first part of its spec (`tel` in `tel:+1555`). Add one with [TapActions.register]; a design then uses it like the built-in ones. */
interface TapHandler {
    /** The kind this handler runs: the part of a spec before the colon. */
    val kind: String
    /** True for a spec this handler knows how to run. Anything else is ignored, never trusted. */
    fun valid(spec: TapSpec): Boolean
    /** What the editor says for [spec] ("Call 555-0100"). */
    fun label(spec: TapSpec): String
    /** What to fire on a tap, or null if it cannot run now. [spec] has its `{variables}` filled in. */
    fun pending(ctx: Context, spec: TapSpec): PendingIntent?
}

/** A tap that opens an Activity: subclasses give the Intent. */
abstract class ActivityTap(final override val kind: String) : TapHandler {
    abstract fun intent(ctx: Context, spec: TapSpec): Intent?
    override fun pending(ctx: Context, spec: TapSpec): PendingIntent? =
        intent(ctx, spec)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { PendingIntent.getActivity(ctx, spec.toString().hashCode(), it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
}

/**
 * The kinds of tap one engine knows. Each [app.plait.forge.engine.Forge] has its own, starting from the built-in ones; [TapActions] is the shared default.
 */
class TapRegistry(initial: List<TapHandler> = TapActions.builtIns) {
    private val handlers = java.util.concurrent.CopyOnWriteArrayList<TapHandler>(initial)

    /** Adds [h], replacing a handler of the same kind. */
    fun register(h: TapHandler) { handlers.removeAll { it.kind == h.kind }; handlers += h }
    fun unregister(kind: String) { handlers.removeAll { it.kind == kind } }
    private fun handlerFor(spec: TapSpec) = handlers.firstOrNull { it.kind == spec.kind }

    fun label(spec: String): String = if (spec.isEmpty()) "Nothing" else TapSpec.parse(spec)?.let { s -> handlerFor(s)?.label(s) } ?: spec

    /** True for a spec we know how to run; anything else is ignored, never trusted. */
    fun valid(spec: String): Boolean = TapSpec.parse(spec)?.let { s -> handlerFor(s)?.valid(s) } == true

    /** Does this tap leave the app for somewhere a design chose (a web page, a phone number, a message, another app)? A pasted design's are shown to the person before it is kept. */
    fun isExternal(spec: String): Boolean = valid(spec) && TapSpec.parse(spec)!!.kind in EXTERNAL

    fun pending(ctx: Context, spec: String): PendingIntent? = TapSpec.parse(spec)?.let { s -> handlerFor(s)?.takeIf { it.valid(s) }?.pending(ctx, s) }

    companion object {
        private val EXTERNAL = setOf("url", "tel", "sms", "app")
        /** The registry `Forge(context)` uses unless given another. */
        val default = TapRegistry()
    }
}

/**
 * What tapping a layer on a widget does. A spec is one string so it lives in the template JSON, and the first part says which [TapHandler] runs it:
 * `app:<package>`, `tel:<number>`, `sms:<number>`, `url:<https link>`, `media:<key>`, `sound:<path>`, `sys:<switch>`, `state:<count>:<op>:<id>` and `act:<name>` (the built-in ones in [ACTIONS]).
 */
object TapActions {
    /** The app's receiver that runs `sys:` and `state:` taps (it also redraws the widgets, which the engine cannot). */
    const val TOOL_RECEIVER = "app.plait.forge.ToolReceiver"

    class Action(val id: String, val label: String)

    /** Media buttons: sent to whatever is playing, with no permission. */
    val MEDIA_KEYS = mapOf("play_pause" to android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "next" to android.view.KeyEvent.KEYCODE_MEDIA_NEXT, "previous" to android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    val ACTIONS = listOf(
        Action("camera", "Camera"), Action("phone", "Phone"), Action("messages", "Messages"), Action("contacts", "Contacts"), Action("alarms", "Clock and alarms"),
        Action("calendar", "Calendar"), Action("music", "Music"), Action("gallery", "Photos"), Action("maps", "Maps"), Action("browser", "Browser"),
        Action("search", "Search the web"), Action("voice", "Voice search"), Action("assistant", "Assistant"),
        Action("email", "Email"), Action("settings", "Settings"), Action("wifi", "Wi-Fi settings"), Action("bluetooth", "Bluetooth settings"),
    )



    // the shared default registry, for code that has no Forge to ask
    private val r get() = TapRegistry.default
    fun register(h: TapHandler) = r.register(h)
    fun unregister(kind: String) = r.unregister(kind)
    fun label(spec: String): String = r.label(spec)
    fun valid(spec: String): Boolean = r.valid(spec)
    fun isExternal(spec: String): Boolean = r.isExternal(spec)
    fun pending(ctx: Context, spec: String): PendingIntent? = r.pending(ctx, spec)

    private val PERMISSION_FREE_NUMBER = Regex("\\{\\w+\\}")
    private val STATE = Regex("state:\\w+:([+-]\\d{1,6}|toggle|reset):(\\d+|\\{_id\\})(:day|:week)?")

    private object App : ActivityTap("app") {
        override fun valid(spec: TapSpec) = spec.arg.isNotEmpty()
        override fun label(spec: TapSpec) = "Open an app"
        override fun intent(ctx: Context, spec: TapSpec) = ctx.packageManager.getLaunchIntentForPackage(spec.arg)
    }

    // a {name} stands for a number the person types when adding the widget
    private fun numberOk(spec: TapSpec) = spec.arg.isNotEmpty() && spec.arg.replace(PERMISSION_FREE_NUMBER, "").let { r -> r.isNotEmpty() && r.all { it.isDigit() || it in "+*#-() " } || spec.arg.matches(PERMISSION_FREE_NUMBER) }

    private object Tel : ActivityTap("tel") {
        override fun valid(spec: TapSpec) = numberOk(spec)
        override fun label(spec: TapSpec) = "Call " + spec.arg
        override fun intent(ctx: Context, spec: TapSpec) = Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(spec.arg)))
    }

    private object Sms : ActivityTap("sms") {
        override fun valid(spec: TapSpec) = numberOk(spec)
        override fun label(spec: TapSpec) = "Message " + spec.arg
        override fun intent(ctx: Context, spec: TapSpec) = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(spec.arg)))
    }

    private object Url : ActivityTap("url") {
        override fun valid(spec: TapSpec) = spec.arg.startsWith("https://") || spec.arg.startsWith("http://")
        override fun label(spec: TapSpec) = "Open " + spec.arg.removePrefix("https://").removePrefix("http://").take(28)
        override fun intent(ctx: Context, spec: TapSpec) = Intent(Intent.ACTION_VIEW, Uri.parse(spec.arg))
    }

    private object Act : ActivityTap("act") {
        override fun valid(spec: TapSpec) = ACTIONS.any { it.id == spec.arg }
        override fun label(spec: TapSpec) = ACTIONS.firstOrNull { it.id == spec.arg }?.label ?: spec.toString()
        override fun intent(ctx: Context, spec: TapSpec): Intent? = when (spec.arg) {
                "camera" -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                "phone" -> Intent(Intent.ACTION_DIAL)
                "messages" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING)
                "contacts" -> Intent(Intent.ACTION_VIEW, Uri.parse("content://contacts/people/"))
                "alarms" -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
                "calendar" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
                "music" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
                "gallery" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)
                "maps" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MAPS)
                "browser" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)
                // the phone's own search box; a browser's start page if nothing handles a bare search
                "search" -> Intent(Intent.ACTION_WEB_SEARCH).let { w -> if (w.resolveActivity(ctx.packageManager) != null) w else Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")) }
                "voice" -> Intent("android.speech.action.WEB_SEARCH")
                "assistant" -> Intent(Intent.ACTION_ASSIST)
                "email" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL)
                "settings" -> Intent(Settings.ACTION_SETTINGS)
                "wifi" -> Intent(Settings.ACTION_WIFI_SETTINGS)
                "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                else -> null
        }
    }

    private object Media : TapHandler {
        override val kind = "media"
        override fun valid(spec: TapSpec) = spec.arg in MEDIA_KEYS
        override fun label(spec: TapSpec) = "Music: " + spec.arg.replace('_', ' ')
        override fun pending(ctx: Context, spec: TapSpec): PendingIntent =
            PendingIntent.getBroadcast(ctx, spec.toString().hashCode(), Intent(ctx, MediaKeyReceiver::class.java).putExtra("key", spec.arg), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private object Sound : TapHandler {
        override val kind = "sound"
        override fun valid(spec: TapSpec) = spec.arg.isNotEmpty() && !spec.arg.contains("..")
        override fun label(spec: TapSpec) = "Play a sound"
        override fun pending(ctx: Context, spec: TapSpec): PendingIntent? = SoundService.pending(ctx, spec.arg)
    }

    /** A switch (`sys:torch`): while it is missing its permission, a tap opens the Settings screen where it is given, so it never fails quietly. */
    private object Sys : TapHandler {
        override val kind = "sys"
        override fun valid(spec: TapSpec) = spec.arg in SysActions.NAMES
        override fun label(spec: TapSpec) = SysActions.LABELS[spec.arg] ?: spec.toString()
        override fun pending(ctx: Context, spec: TapSpec): PendingIntent? {
            SysActions.settingsFor(ctx, spec.arg)?.let { return PendingIntent.getActivity(ctx, spec.toString().hashCode(), it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
            return toolBroadcast(ctx, spec)
        }
    }

    /** A count kept on the widget (`state:water:+1:12:day`). */
    private object State : TapHandler {
        override val kind = "state"
        override fun valid(spec: TapSpec) = STATE.matches(spec.toString())
        override fun label(spec: TapSpec) = "Count on the widget"
        override fun pending(ctx: Context, spec: TapSpec) = toolBroadcast(ctx, spec)
    }

    private fun toolBroadcast(ctx: Context, spec: TapSpec): PendingIntent {
        val i = Intent().setClassName(ctx.packageName, TOOL_RECEIVER).setData(Uri.parse("forge-tool:" + Uri.encode(spec.toString()))).putExtra("spec", spec.toString())
        return PendingIntent.getBroadcast(ctx, spec.toString().hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** The built-in kinds of tap. */
    internal val builtIns: List<TapHandler> get() = listOf(App, Tel, Sms, Url, Act, Media, Sound, Sys, State)
}

