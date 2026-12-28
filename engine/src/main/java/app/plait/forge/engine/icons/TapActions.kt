package app.plait.forge.engine.icons

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings

/** One kind of tap, named by the prefix of its spec (`tel:`). Add one with [TapActions.register]; a design then uses it like the built-in ones. */
interface TapHandler {
    /** The spec starts with this, colon included. */
    val prefix: String
    /** True for a spec this handler knows how to run (the prefix is part of [spec]). Anything else is ignored, never trusted. */
    fun valid(spec: String): Boolean
    /** What the editor says for [spec] ("Call 555-0100"). */
    fun label(spec: String): String
    /** What to fire on a tap, or null if it cannot run now. [spec] has its `{variables}` filled in. */
    fun pending(ctx: Context, spec: String): PendingIntent?
}

/** A tap that opens an Activity: subclasses give the Intent. */
abstract class ActivityTap(final override val prefix: String) : TapHandler {
    abstract fun intent(ctx: Context, spec: String): Intent?
    override fun pending(ctx: Context, spec: String): PendingIntent? =
        intent(ctx, spec)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { PendingIntent.getActivity(ctx, spec.hashCode(), it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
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



    private val handlers = java.util.concurrent.CopyOnWriteArrayList<TapHandler>()

    /** Adds [h], replacing a handler with the same prefix. */
    fun register(h: TapHandler) { handlers.removeAll { it.prefix == h.prefix }; handlers += h }
    fun unregister(prefix: String) { handlers.removeAll { it.prefix == prefix } }
    private fun handlerFor(spec: String) = handlers.firstOrNull { spec.startsWith(it.prefix) }

    fun label(spec: String): String = if (spec.isEmpty()) "Nothing" else handlerFor(spec)?.label(spec) ?: spec

    /** True for a spec we know how to run; anything else is ignored, never trusted. */
    fun valid(spec: String): Boolean = handlerFor(spec)?.valid(spec) == true

    /** Does this tap leave the app for somewhere a design chose (a web page, a phone number, a message, another app)? A pasted design's are shown to the person before it is kept. */
    fun isExternal(spec: String): Boolean = valid(spec) && listOf("url:", "tel:", "sms:", "app:").any { spec.startsWith(it) }

    fun pending(ctx: Context, spec: String): PendingIntent? = if (valid(spec)) handlerFor(spec)?.pending(ctx, spec) else null

    private val PERMISSION_FREE_NUMBER = Regex("\\{\\w+\\}")
    private val STATE = Regex("state:\\w+:([+-]\\d{1,6}|toggle|reset):(\\d+|\\{_id\\})(:day|:week)?")

    private object App : ActivityTap("app:") {
        override fun valid(spec: String) = spec.length > 4
        override fun label(spec: String) = "Open an app"
        override fun intent(ctx: Context, spec: String) = ctx.packageManager.getLaunchIntentForPackage(spec.drop(4))
    }

    // a {name} stands for a number the person types when adding the widget
    private fun numberOk(spec: String) = spec.length > 4 && spec.drop(4).replace(PERMISSION_FREE_NUMBER, "").let { r -> r.isNotEmpty() && r.all { it.isDigit() || it in "+*#-() " } || spec.drop(4).matches(PERMISSION_FREE_NUMBER) }

    private object Tel : ActivityTap("tel:") {
        override fun valid(spec: String) = numberOk(spec)
        override fun label(spec: String) = "Call " + spec.drop(4)
        override fun intent(ctx: Context, spec: String) = Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(spec.drop(4))))
    }

    private object Sms : ActivityTap("sms:") {
        override fun valid(spec: String) = numberOk(spec)
        override fun label(spec: String) = "Message " + spec.drop(4)
        override fun intent(ctx: Context, spec: String) = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(spec.drop(4))))
    }

    private object Url : ActivityTap("url:") {
        override fun valid(spec: String) = spec.drop(4).startsWith("https://") || spec.drop(4).startsWith("http://")
        override fun label(spec: String) = "Open " + spec.drop(4).removePrefix("https://").removePrefix("http://").take(28)
        override fun intent(ctx: Context, spec: String) = Intent(Intent.ACTION_VIEW, Uri.parse(spec.drop(4)))
    }

    private object Act : ActivityTap("act:") {
        override fun valid(spec: String) = ACTIONS.any { it.id == spec.drop(4) }
        override fun label(spec: String) = ACTIONS.firstOrNull { it.id == spec.drop(4) }?.label ?: spec
        override fun intent(ctx: Context, spec: String): Intent? = when (spec.drop(4)) {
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
        override val prefix = "media:"
        override fun valid(spec: String) = spec.drop(6) in MEDIA_KEYS
        override fun label(spec: String) = "Music: " + spec.drop(6).replace('_', ' ')
        override fun pending(ctx: Context, spec: String): PendingIntent =
            PendingIntent.getBroadcast(ctx, spec.hashCode(), Intent(ctx, MediaKeyReceiver::class.java).putExtra("key", spec.drop(6)), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private object Sound : TapHandler {
        override val prefix = "sound:"
        override fun valid(spec: String) = spec.length > 6 && !spec.contains("..")
        override fun label(spec: String) = "Play a sound"
        override fun pending(ctx: Context, spec: String): PendingIntent? = SoundService.pending(ctx, spec.drop(6))
    }

    /** A switch (`sys:torch`): while it is missing its permission, a tap opens the Settings screen where it is given, so it never fails quietly. */
    private object Sys : TapHandler {
        override val prefix = "sys:"
        override fun valid(spec: String) = spec.drop(4) in SysActions.NAMES
        override fun label(spec: String) = SysActions.LABELS[spec.drop(4)] ?: spec
        override fun pending(ctx: Context, spec: String): PendingIntent? {
            SysActions.settingsFor(ctx, spec.drop(4))?.let { return PendingIntent.getActivity(ctx, spec.hashCode(), it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
            return toolBroadcast(ctx, spec)
        }
    }

    /** A count kept on the widget (`state:water:+1:12:day`). */
    private object State : TapHandler {
        override val prefix = "state:"
        override fun valid(spec: String) = STATE.matches(spec)
        override fun label(spec: String) = "Count on the widget"
        override fun pending(ctx: Context, spec: String) = toolBroadcast(ctx, spec)
    }

    private fun toolBroadcast(ctx: Context, spec: String): PendingIntent {
        val i = Intent().setClassName(ctx.packageName, TOOL_RECEIVER).setData(Uri.parse("forge-tool:" + Uri.encode(spec))).putExtra("spec", spec)
        return PendingIntent.getBroadcast(ctx, spec.hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    init { listOf(App, Tel, Sms, Url, Act, Media, Sound, Sys, State).forEach { register(it) } }
}
