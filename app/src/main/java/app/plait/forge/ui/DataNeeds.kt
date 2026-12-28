package app.plait.forge.ui

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.plait.design.*
import app.plait.forge.DataRefresh
import app.plait.forge.MusicListener
import app.plait.forge.engine.data.*
import app.plait.forge.engine.spec.Template
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** For a design that reads phone data: what it uses, in plain words, and the one tap that allows it. Nothing is asked until the person is here. */
@Composable
fun DataNeedsCards(t: Template) = DataNeedsCards(remember(t) { Need.of(t) }, "This widget uses")

/** The same cards for several designs at once (a theme kit): what any of them reads, once each. */
@Composable
fun DataNeedsCards(needs: Set<Need>, title: String) {
    val ctx = LocalContext.current
    if (needs.isEmpty()) return
    var tick by remember { mutableIntStateOf(0) }
    // coming back from a Settings screen: redraw, so a switch that was asking for permission now does its job
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++; if (needs.any { it == Need.DND || it == Need.BRIGHTNESS || it == Need.USAGE }) DataRefresh.async(ctx) }
    var weather by remember { mutableStateOf(false) }
    val cal = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++; DataRefresh.async(ctx) }
    val steps = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++; DataRefresh.async(ctx) }
    SectionLabel(title)
    needs.forEach { n ->
        val on = tick >= 0 && when (n) {
            Need.CALENDAR -> CalendarData.allowed(ctx)
            Need.STEPS -> StepsData.allowed(ctx) && StepsData.available(ctx)
            Need.WEATHER -> WeatherData.place(ctx) != null
            Need.MUSIC -> NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
            Need.YOUTUBE -> true
            Need.DND -> PhoneVitals.dndAllowed(ctx)
            Need.BRIGHTNESS -> PhoneVitals.brightnessAllowed(ctx)
            Need.USAGE -> PhoneVitals.usageAllowed(ctx)
        }
        PlaitCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(n.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    StateChip(if (on) "On" else "Off", if (on) Tone.Success else Tone.Neutral)
                }
                Text("This " + n.why, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (n == Need.STEPS && !StepsData.available(ctx)) Text("This phone has no step sensor, so the count will stay at zero.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                if (n == Need.WEATHER && on) Text("City: " + WeatherData.place(ctx)?.name, style = MaterialTheme.typography.bodyMedium)
                if (n != Need.YOUTUBE) PlaitTonalButton({
                    when (n) {
                        Need.CALENDAR -> cal.launch(Manifest.permission.READ_CALENDAR)
                        Need.STEPS -> steps.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                        Need.WEATHER -> weather = true
                        Need.YOUTUBE -> {}
                        Need.DND -> ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        Need.BRIGHTNESS -> ctx.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        Need.USAGE -> ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        Need.MUSIC -> ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, android.content.ComponentName(ctx, MusicListener::class.java).flattenToString()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }, Modifier.fillMaxWidth()) { Text(if (n == Need.WEATHER) (if (on) "Change city" else "Choose your city") else if (on) "Change in settings" else "Allow") }
            }
        }
    }
    if (weather) WeatherSheet(onDismiss = { weather = false; tick++ })
}

/** Pick the city for weather widgets by name (no location permission), and °C or °F. */
@Composable
fun WeatherSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    var f by remember { mutableStateOf(with(WeatherData) { ctx.fahrenheit }) }
    val found by produceState(emptyList<WeatherData.Place>(), q) {
        delay(350) // wait for the typing to pause before asking the network
        value = withContext(Dispatchers.IO) { WeatherData.search(q) }
    }
    PlaitSheet(onDismiss, "Weather for which city?") {
        PlaitTextField(q, { q = it }, null, placeholder = "Type a city: Paris, Osaka, Austin…")
        PlaitSegmented(listOf("°C", "°F"), if (f) 1 else 0, { i -> f = i == 1; with(WeatherData) { ctx.fahrenheit = f }; DataRefresh.async(ctx) })
        found.forEach { p ->
            Column(Modifier.fillMaxWidth().clickable { WeatherData.choose(ctx, p); DataRefresh.async(ctx); onDismiss() }.padding(vertical = 10.dp)) {
                Text(p.name, style = MaterialTheme.typography.titleSmall)
                if (p.detail.isNotBlank()) Text(p.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (q.length >= 2 && found.isEmpty()) Text("Searching… (needs an internet connection)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
