package app.plait.forge

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import app.plait.forge.engine.theme.Monet
import app.plait.forge.engine.theme.ThemeSettings
import app.plait.forge.engine.theme.Theming

/** The live memo's settings (kept in the app only): the words, the look, and whether it is showing. */
object LiveMemo {
    val STYLES = listOf("island" to "Island", "monet" to "Monet", "blush" to "Blush", "lilac" to "Lilac", "butter" to "Butter")
    const val MAX = 90
    fun prefs(ctx: Context): SharedPreferences = ctx.getSharedPreferences("livememo", Context.MODE_PRIVATE)
    fun text(ctx: Context) = prefs(ctx).getString("text", "")!!
    fun style(ctx: Context) = prefs(ctx).getString("style", "island")!!
    fun on(ctx: Context) = prefs(ctx).getBoolean("on", false)
    fun save(ctx: Context, text: String, style: String) = prefs(ctx).edit().putString("text", text.take(MAX)).putString("style", style).apply()
    fun canShow(ctx: Context) = Settings.canDrawOverlays(ctx)
    fun permissionIntent(ctx: Context) = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun show(ctx: Context) {
        if (!canShow(ctx) || text(ctx).isBlank()) return
        prefs(ctx).edit().putBoolean("on", true).apply()
        ctx.startForegroundService(Intent(ctx, LiveMemoService::class.java))
    }
    fun hide(ctx: Context) { prefs(ctx).edit().putBoolean("on", false).apply(); ctx.stopService(Intent(ctx, LiveMemoService::class.java)) }
}

/**
 * Puts the memo in a small pill over the top of the screen, like a phone's island: tap it to open it out and read it all, tap Hide to put it away.
 * It uses "display over other apps" (a permission you grant in Settings) and is a plain overlay: no accessibility service, nothing read from the screen.
 */
class LiveMemoService : Service(), SharedPreferences.OnSharedPreferenceChangeListener {
    private var wm: WindowManager? = null
    private var pill: LinearLayout? = null
    private var label: TextView? = null
    private var hideBtn: TextView? = null
    private var open = false

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("memo", "Live memo", NotificationManager.IMPORTANCE_MIN))
        val stop = PendingIntent.getService(this, 1, Intent(this, LiveMemoService::class.java).setAction("hide"), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "memo").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Live memo is showing")
            .addAction(Notification.Action.Builder(null, "Hide", stop).build()).setOngoing(true).build()
        startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        if (intent?.action == "hide") { LiveMemo.hide(this); stopSelf(); return START_NOT_STICKY }
        if (!LiveMemo.canShow(this) || LiveMemo.text(this).isBlank()) { stopSelf(); return START_NOT_STICKY }
        if (pill == null) attach()
        refresh()
        LiveMemo.prefs(this).registerOnSharedPreferenceChangeListener(this)
        return START_STICKY
    }

    private fun attach() {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val t = TextView(this).apply { textSize = 14f; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; typeface = android.graphics.Typeface.DEFAULT_BOLD }
        val h = TextView(this).apply { text = "Hide"; textSize = 12f; setPadding(dp(12), dp(4), dp(4), dp(4)); visibility = View.GONE; setOnClickListener { LiveMemo.hide(this@LiveMemoService); stopSelf() } }
        val p = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(8), dp(14), dp(8)); elevation = dp(6).toFloat()
            addView(t, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)); addView(h)
            setOnClickListener { open = !open; refresh() }
            setOnLongClickListener { startActivity(Intent(this@LiveMemoService, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }
        }
        val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(10) }
        wm = getSystemService(WindowManager::class.java).also { it.addView(p, lp) }
        pill = p; label = t; hideBtn = h
    }

    private fun refresh() {
        val p = pill ?: return; val t = label ?: return; val h = hideBtn ?: return
        val d = resources.displayMetrics.density
        val (bg, fg) = colours()
        p.background = GradientDrawable().apply { cornerRadius = 999f * d; setColor(bg) }
        t.setTextColor(fg); h.setTextColor(ColorUtils.setAlphaComponent(fg, 190))
        t.text = LiveMemo.text(this)
        t.maxLines = if (open) 6 else 1
        t.maxWidth = ((if (open) 300 else 210) * d).toInt()
        h.visibility = if (open) View.VISIBLE else View.GONE
        p.background = GradientDrawable().apply { cornerRadius = (if (open) 24f else 999f) * d; setColor(bg) }
    }

    private fun colours(): Pair<Int, Int> = when (LiveMemo.style(this)) {
        "monet" -> runCatching { Theming.tones(this, Monet.WALLPAPER, ThemeSettings(this))!!.let { it.at(Monet.A1, 30f) to it.at(Monet.A1, 96f) } }.getOrDefault(0xFF3B4A7A.toInt() to Color.WHITE)
        "blush" -> 0xFFFFC2D6.toInt() to 0xFF7A1D3F.toInt()
        "lilac" -> 0xFFD9C7FF.toInt() to 0xFF3E1F7A.toInt()
        "butter" -> 0xFFFFE58F.toInt() to 0xFF5A3A00.toInt()
        else -> Color.BLACK to Color.WHITE
    }

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        if (LiveMemo.text(this).isBlank()) { LiveMemo.hide(this); stopSelf() } else refresh()
    }

    override fun onDestroy() {
        LiveMemo.prefs(this).unregisterOnSharedPreferenceChangeListener(this)
        pill?.let { runCatching { wm?.removeView(it) } }; pill = null
        super.onDestroy()
    }
}
