package app.plait.forge.engine.icons

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings

import app.plait.forge.engine.data.PhoneVitals
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Last known state of the flashlight, kept by whoever switched it (a widget can only ask the camera, it is not told). */
internal object Torch {
    private const val FILE = "forge_state"
    fun isOn(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean("torch", false)
    internal fun remember(ctx: Context, on: Boolean) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("torch", on).apply()
}

/**
 * The quick switches a widget can flip: `sys:torch`, `sys:ringer`, `sys:dnd`, `sys:brightness`.
 * The flashlight and the ringer need no permission. Do Not Disturb needs "Do Not Disturb access" and brightness needs "Modify system settings";
 * while those are missing, the tap opens the right Settings screen instead of failing quietly.
 */
object SysActions {
    val NAMES = listOf("torch", "ringer", "dnd", "brightness")
    val LABELS = mapOf("torch" to "Flashlight", "ringer" to "Ringer or vibrate", "dnd" to "Do Not Disturb", "brightness" to "Screen brightness")
    private val STEPS = listOf(15, 40, 70, 100)

    /** The Settings screen where the person grants what [name] needs, or null if it needs nothing or is already allowed. */
    fun settingsFor(ctx: Context, name: String): Intent? = when {
        name == "dnd" && !PhoneVitals.dndAllowed(ctx) -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        name == "brightness" && !PhoneVitals.brightnessAllowed(ctx) -> Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + ctx.packageName))
        else -> null
    }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Blocking (the torch asks the camera service for its state); call off the main thread. */
    fun run(ctx: Context, name: String) {
        runCatching {
            when (name) {
                "torch" -> torch(ctx)
                "ringer" -> ctx.getSystemService(AudioManager::class.java).let { am ->
                    am.ringerMode = if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL
                }
                "dnd" -> if (PhoneVitals.dndAllowed(ctx)) ctx.getSystemService(NotificationManager::class.java).setInterruptionFilter(
                    if (PhoneVitals.dndOn(ctx)) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                "brightness" -> if (PhoneVitals.brightnessAllowed(ctx)) {
                    val now = PhoneVitals.brightnessPct(ctx)
                    val next = STEPS.firstOrNull { it > now + 2 } ?: STEPS.first()
                    Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                    Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, next * 255 / 100)
                }
            }
        }
    }

    private fun torch(ctx: Context) {
        val cm = ctx.getSystemService(CameraManager::class.java)
        val cam = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } ?: return
        // ask the camera service whether it is on now: another app may have switched it
        var on = Torch.isOn(ctx)
        val got = CountDownLatch(1)
        val cb = object : CameraManager.TorchCallback() { override fun onTorchModeChanged(id: String, enabled: Boolean) { if (id == cam) { on = enabled; got.countDown() } } }
        cm.registerTorchCallback(cb, Handler(Looper.getMainLooper()))
        got.await(500, TimeUnit.MILLISECONDS)
        cm.unregisterTorchCallback(cb)
        cm.setTorchMode(cam, !on)
        Torch.remember(ctx, !on)
    }
}
