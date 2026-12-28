package app.plait.forge.engine.data

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import app.plait.forge.engine.icons.Torch
import java.text.DateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/** What the phone says about itself: storage, memory, uptime, network, the next alarm, the state of the quick switches. */
internal object PhoneVitals {
    fun gb(bytes: Long): String = if (bytes >= 100L shl 30) "${bytes shr 30} GB" else String.format(Locale.US, "%.1f GB", bytes / (1L shl 30).toDouble())

    fun uptime(ms: Long): String {
        val m = ms / 60_000; val d = m / 1440; val h = m % 1440 / 60
        return if (d > 0) "${d}d ${h}h" else if (h > 0) "${h}h ${m % 60}m" else "${m}m"
    }

    fun duration(ms: Long): String { val m = ms / 60_000; return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m" }

    /** The variables [basics] can give. */
    val NAMES = setOf("storage_pct", "storage_free", "storage_total", "ram_pct", "ram_free", "uptime", "battery_temp", "net", "net_icon", "next_alarm", "alarm_in",
        "torch_icon", "torch_state", "ringer_icon", "ringer_state")

    /** Needs nothing from the person: all of this the phone tells any app. Only what [used] names is read. */
    fun basics(ctx: Context, used: Set<String> = NAMES): Map<String, String> = buildMap {
        fun want(vararg n: String) = n.any { it in used }
        if (want("storage_pct", "storage_free", "storage_total")) runCatching {
            val st = StatFs(Environment.getDataDirectory().path)
            val total = st.totalBytes; val free = st.availableBytes
            put("storage_pct", "${((total - free) * 100 / total).coerceIn(0, 100)}"); put("storage_free", gb(free)); put("storage_total", gb(total))
        }
        if (want("ram_pct", "ram_free")) runCatching {
            val mi = ActivityManager.MemoryInfo().also { ctx.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
            put("ram_pct", "${((mi.totalMem - mi.availMem) * 100 / mi.totalMem).coerceIn(0, 100)}"); put("ram_free", gb(mi.availMem))
        }
        if (want("uptime")) put("uptime", uptime(SystemClock.elapsedRealtime()))
        if (want("battery_temp")) runCatching {
            val b = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val tenths = b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
            val c = tenths / 10.0
            put("battery_temp", if (with(WeatherData) { ctx.fahrenheit }) "${Math.round(c * 9 / 5 + 32)}°F" else "${Math.round(c)}°C")
        }
        if (want("net", "net_icon")) runCatching {
            val cm = ctx.getSystemService(ConnectivityManager::class.java)
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            val (text, icon) = when {
                caps == null -> "Offline" to "wifi_off"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi" to "wifi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data" to "signal_cellular_4_bar"
                else -> "Online" to "wifi"
            }
            put("net", text); put("net_icon", icon)
        }
        if (want("next_alarm", "alarm_in")) runCatching {
            val a = ctx.getSystemService(AlarmManager::class.java).nextAlarmClock
            put("next_alarm", a?.let { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it.triggerTime)).let { t -> if (a.triggerTime - System.currentTimeMillis() > 20 * 3600_000L) java.text.SimpleDateFormat("EEE ", Locale.getDefault()).format(Date(a.triggerTime)) + t else t } } ?: "No alarm")
            put("alarm_in", a?.let { duration((it.triggerTime - System.currentTimeMillis()).coerceAtLeast(0)) } ?: "")
        }
        if (want("torch_icon", "torch_state")) { put("torch_icon", if (Torch.isOn(ctx)) "flashlight_on" else "flashlight_off"); put("torch_state", if (Torch.isOn(ctx)) "On" else "Off") }
        if (want("ringer_icon", "ringer_state")) runCatching {
            val vib = ctx.getSystemService(AudioManager::class.java).ringerMode != AudioManager.RINGER_MODE_NORMAL
            put("ringer_icon", if (vib) "volume_off" else "volume_up"); put("ringer_state", if (vib) "Quiet" else "Ringing")
        }
    }

    // ---- the ones that need the person's say-so (each has a card in the app that explains it and opens the right screen) ----

    fun dndAllowed(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
    fun dndOn(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).currentInterruptionFilter.let { it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN }
    fun dnd(ctx: Context): Map<String, String> = if (!dndAllowed(ctx)) mapOf("dnd_state" to "Allow it", "dnd_icon" to "bedtime")
        else dndOn(ctx).let { mapOf("dnd_state" to if (it) "On" else "Off", "dnd_icon" to if (it) "bedtime" else "light_mode") }

    fun brightnessAllowed(ctx: Context) = Settings.System.canWrite(ctx)
    fun brightnessPct(ctx: Context): Int = runCatching { Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS) * 100 / 255 }.getOrDefault(50)
    fun brightness(ctx: Context): Map<String, String> = brightnessPct(ctx).let { mapOf("brightness_pct" to "$it", "brightness_text" to "$it%") }

    fun usageAllowed(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED
    }

    /** Time the screen was in use today: the apps' foreground time added up since midnight. */
    // only reached once the person has granted Usage access (checked by usageAllowed in screen())
    @android.annotation.SuppressLint("MissingPermission")
    fun screenTimeMs(ctx: Context, today: LocalDate = LocalDate.now()): Long {
        val from = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val usm = ctx.getSystemService(UsageStatsManager::class.java)
        return usm.queryAndAggregateUsageStats(from, System.currentTimeMillis()).values.filter { it.packageName != ctx.packageName }.sumOf { it.totalTimeInForeground }
    }

    fun screen(ctx: Context): Map<String, String> {
        if (!usageAllowed(ctx)) return mapOf("screen_time" to "Allow it", "screen_pct" to "0", "screen_hours" to "0")
        val ms = runCatching { screenTimeMs(ctx) }.getOrDefault(0L)
        return mapOf("screen_time" to duration(ms), "screen_hours" to "${ms / 3600_000}", "screen_pct" to "${(ms * 100 / (6 * 3600_000L)).coerceIn(0, 100)}") // a ring that is full at six hours
    }

    val SAMPLE = mapOf(
        "storage_pct" to "64", "storage_free" to "46 GB", "storage_total" to "128 GB", "ram_pct" to "58", "ram_free" to "3.2 GB", "uptime" to "2d 5h", "battery_temp" to "31°C",
        "net" to "Wi-Fi", "net_icon" to "wifi", "next_alarm" to "7:00 AM", "alarm_in" to "8h 20m", "torch_icon" to "flashlight_off", "torch_state" to "Off",
        "ringer_icon" to "volume_up", "ringer_state" to "Ringing", "dnd_state" to "Off", "dnd_icon" to "light_mode", "brightness_pct" to "60", "brightness_text" to "60%",
        "screen_time" to "2h 40m", "screen_pct" to "44", "screen_hours" to "2",
    )
}
