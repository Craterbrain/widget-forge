package app.plait.forge.engine.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Steps today from the phone's step counter. The sensor counts since the phone started, so the first reading each day is kept as the starting
 * point and today's steps are the difference. Needs the activity-recognition permission; nothing leaves the phone.
 */
object StepsData {
    const val GOAL_DEFAULT = 8000
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("steps", 0)

    fun allowed(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
    fun available(ctx: Context) = ctx.getSystemService(SensorManager::class.java).getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
    var Context.stepGoal: Int
        get() = prefs(this).getInt("goal", GOAL_DEFAULT)
        set(v) { prefs(this).edit().putInt("goal", v.coerceIn(1000, 50_000)).apply() }

    /** The pure part: today's steps from a counter reading, the day's starting point, and whether the phone restarted. */
    fun today(counter: Long, base: Long): Long = if (counter >= base) counter - base else counter // the counter went back: the phone restarted, so everything since is today's

    /** Reads the sensor once (blocking, up to 2 s: call off the main thread) and updates the stored total. */
    fun refresh(ctx: Context): Boolean {
        if (!allowed(ctx)) return false
        val sm = ctx.getSystemService(SensorManager::class.java); val s = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return false
        var reading = -1L; val latch = CountDownLatch(1)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { reading = e.values[0].toLong(); latch.countDown() }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.registerListener(l, s, SensorManager.SENSOR_DELAY_NORMAL)
        latch.await(2, TimeUnit.SECONDS); sm.unregisterListener(l)
        if (reading < 0) return false
        val p = prefs(ctx); val day = LocalDate.now().toString()
        if (p.getString("day", "") != day) p.edit().putString("day", day).putLong("base", reading).apply()
        p.edit().putLong("steps", today(reading, p.getLong("base", reading))).apply()
        return true
    }

    fun vars(ctx: Context): Map<String, String> {
        val steps = if (prefs(ctx).getString("day", "") == LocalDate.now().toString()) prefs(ctx).getLong("steps", 0) else 0L
        val goal = ctx.stepGoal
        return mapOf("steps" to "%,d".format(steps), "steps_pct" to (steps * 100 / goal).coerceIn(0, 100).toString(), "steps_goal" to "%,d".format(goal))
    }

    val SAMPLE = mapOf("steps" to "6,420", "steps_pct" to "80", "steps_goal" to "8,000")
}
