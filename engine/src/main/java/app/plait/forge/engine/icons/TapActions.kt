package app.plait.forge.engine.icons

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings

/**
 * What tapping an icon on a widget does. A spec is one string so it lives in the template JSON:
 * `app:<package>`, `tel:<number>`, `sms:<number>`, `url:<https link>`, `sound:<path>` (plays a clip kept in the app, see [SoundService]), or `act:<name>` for the built-in ones in [ACTIONS].
 */
object TapActions {
    class Action(val id: String, val label: String)

    /** Media buttons: sent to whatever is playing, with no permission. */
    val MEDIA_KEYS = mapOf("play_pause" to android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "next" to android.view.KeyEvent.KEYCODE_MEDIA_NEXT, "previous" to android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    val ACTIONS = listOf(
        Action("camera", "Camera"), Action("phone", "Phone"), Action("messages", "Messages"), Action("contacts", "Contacts"), Action("alarms", "Clock and alarms"),
        Action("calendar", "Calendar"), Action("music", "Music"), Action("gallery", "Photos"), Action("maps", "Maps"), Action("browser", "Browser"),
        Action("search", "Search the web"), Action("voice", "Voice search"), Action("assistant", "Assistant"),
        Action("email", "Email"), Action("settings", "Settings"), Action("wifi", "Wi-Fi settings"), Action("bluetooth", "Bluetooth settings"),
    )

    fun label(spec: String): String = when {
        spec.isEmpty() -> "Nothing"
        spec.startsWith("act:") -> ACTIONS.firstOrNull { it.id == spec.drop(4) }?.label ?: spec
        spec.startsWith("app:") -> "Open an app"
        spec.startsWith("media:") -> "Music: " + spec.drop(6).replace('_', ' ')
        spec.startsWith("tel:") -> "Call " + spec.drop(4)
        spec.startsWith("sms:") -> "Message " + spec.drop(4)
        spec.startsWith("sound:") -> "Play a sound"
        spec.startsWith("url:") -> "Open " + spec.drop(4).removePrefix("https://").removePrefix("http://").take(28)
        else -> spec
    }

    /** True for a spec we know how to run; anything else is ignored, never trusted. */
    fun valid(spec: String): Boolean = when {
        spec.startsWith("act:") -> ACTIONS.any { it.id == spec.drop(4) }
        spec.startsWith("media:") -> spec.drop(6) in MEDIA_KEYS
        spec.startsWith("app:") -> spec.length > 4
        // a {name} stands for a number the person types when adding the widget
        spec.startsWith("tel:") || spec.startsWith("sms:") -> spec.drop(4).replace(Regex("\\{\\w+\\}"), "").let { r -> r.isNotEmpty() && r.all { it.isDigit() || it in "+*#-() " } || spec.drop(4).matches(Regex("\\{\\w+\\}")) } && spec.length > 4
        spec.startsWith("sound:") -> spec.length > 6 && !spec.contains("..")
        spec.startsWith("url:") -> spec.drop(4).startsWith("https://") || spec.drop(4).startsWith("http://")
        else -> false
    }

    fun intent(ctx: Context, spec: String): Intent? {
        if (!valid(spec)) return null
        val i: Intent? = when {
            spec.startsWith("app:") -> ctx.packageManager.getLaunchIntentForPackage(spec.drop(4))
            spec.startsWith("tel:") -> Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(spec.drop(4))))
            spec.startsWith("sms:") -> Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(spec.drop(4))))
            spec.startsWith("url:") -> Intent(Intent.ACTION_VIEW, Uri.parse(spec.drop(4)))
            else -> when (spec.drop(4)) {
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
        return i?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun pending(ctx: Context, spec: String): PendingIntent? {
        if (spec.startsWith("media:") && valid(spec))
            return PendingIntent.getBroadcast(ctx, spec.hashCode(), Intent(ctx, MediaKeyReceiver::class.java).putExtra("key", spec.drop(6)), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (spec.startsWith("sound:") && valid(spec)) return SoundService.pending(ctx, spec.drop(6))
        return pendingActivity(ctx, spec)
    }

    private fun pendingActivity(ctx: Context, spec: String): PendingIntent? =
        intent(ctx, spec)?.let { PendingIntent.getActivity(ctx, spec.hashCode(), it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
}
