package app.plait.forge.ui

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.plait.design.*
import app.plait.forge.Sounds
import app.plait.forge.engine.icons.SoundService
import app.plait.forge.engine.spec.Param
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The "voice clip" field of a design: record one (up to 30 s), or pick an audio file; play it to check. The clip stays in the app. */
@Composable
fun VoiceClipCard(p: Param, values: MutableMap<String, String>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val recorder = remember { Sounds.Recorder(ctx) }
    var recording by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(0) }
    val clip = values[p.id]?.takeIf { java.io.File(it).isFile }

    fun finish() {
        if (!recording) return
        recording = false
        val path = recorder.stop()
        if (path != null) { Sounds.delete(values[p.id]); values[p.id] = path } else Toast.makeText(ctx, "Nothing was recorded", Toast.LENGTH_SHORT).show()
    }
    fun begin() {
        if (!recorder.start()) { Toast.makeText(ctx, "The microphone isn't available", Toast.LENGTH_LONG).show(); return }
        recording = true; seconds = 0
        scope.launch { while (recording && seconds < Sounds.MAX_MS / 1000) { delay(1000); if (recording) seconds++ }; finish() }
    }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) begin() else Toast.makeText(ctx, "Recording needs the microphone", Toast.LENGTH_LONG).show() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val path = withContext(Dispatchers.IO) { Sounds.import(ctx, uri) }
            if (path != null) { Sounds.delete(values[p.id]); values[p.id] = path } else Toast.makeText(ctx, "That isn't a short audio file (up to 2 minutes, 8 MB)", Toast.LENGTH_LONG).show()
        }
    }
    DisposableEffect(Unit) { onDispose { if (recording) { recording = false; recorder.stop()?.let { Sounds.delete(it) } } } }

    PlaitCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(p.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                when { recording -> "Recording… $seconds s"; clip != null -> "Clip ready · ${Sounds.durationMs(clip) / 1000 + 1} s"; else -> "No clip yet" },
                style = MaterialTheme.typography.titleMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (recording) PlaitFilledButton({ finish() }, Modifier.weight(1f)) { Text("Stop") }
                else {
                    PlaitFilledButton({
                        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin() else mic.launch(Manifest.permission.RECORD_AUDIO)
                    }, Modifier.weight(1f)) { Text(if (clip != null) "Record again" else "Record") }
                    PlaitTonalButton({ pick.launch(arrayOf("audio/*")) }, Modifier.weight(1f)) { Text("Choose a file") }
                    if (clip != null) PlaitTonalButton({ runCatching { SoundService.pending(ctx, clip).send() } }, Modifier.weight(0.7f)) { Text("Play") }
                }
            }
        }
    }
}
