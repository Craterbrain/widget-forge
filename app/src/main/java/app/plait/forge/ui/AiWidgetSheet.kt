package app.plait.forge.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.plait.design.*
import app.plait.forge.engine.spec.Template
import app.plait.forge.engine.spec.WidgetReply
import app.plait.forge.engine.spec.WidgetSize

@Composable
internal fun AiWidgetSheet(size: WidgetSize, dismiss: () -> Unit, edit: (Template) -> Unit) {
    val ctx = LocalContext.current
    val clipboard = ctx.getSystemService(ClipboardManager::class.java)
    val prompt = remember { ctx.assets.open("widget-prompt.txt").bufferedReader().use { it.readText() } }
    val example = remember { WidgetReply.parse(prompt.lineSequence().first { it.startsWith("{") }) }
    var description by rememberSaveable { mutableStateOf("") }
    var copied by rememberSaveable { mutableStateOf(false) }
    var draft by remember { mutableStateOf<Template?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    PlaitScrollSheet(dismiss, "Design with AI") {
        val shown = draft ?: example
        Text(if (draft == null) "Example · Night crossing" else "Your preview · ${shown.name}",
            style = MaterialTheme.typography.titleSmall)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TemplatePreview(shown, emptyMap(), Modifier.widthIn(max = 210.dp * shown.aspect()).fillMaxWidth())
        }
        if (draft == null) {
            Text("Copy the prompt into Gemini or another AI chat. Describe your widget here or add your idea at the end after pasting.",
                style = MaterialTheme.typography.bodyMedium)
            PlaitTextField(description, { description = it.take(1500); copied = false }, "Your idea (optional)",
                placeholder = "A mint flip clock with a battery ring and tiny stars", singleLine = false, minLines = 2, maxLines = 4)
            PlaitFilledButton({
                val request = "Requested size: ${size.name.lowercase()}.\n" + prompt + description.trim()
                clipboard.setPrimaryClip(ClipData.newPlainText("Widget Forge prompt", request))
                copied = true
            }, Modifier.fillMaxWidth()) { Text(if (copied) "Copied · Copy again" else "Copy prompt") }
            Text("Copy the JSON reply, then come back to preview it. Nothing is saved until you save in the editor.",
                style = MaterialTheme.typography.bodyMedium)
        } else {
            PlaitFilledButton({ edit(shown) }, Modifier.fillMaxWidth()) { Text("Open in editor") }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        PlaitTonalButton({
            val reply = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
            error = null
            try {
                require(!reply.isNullOrBlank()) { "Copy the AI’s JSON reply first." }
                draft = WidgetReply.parse(reply.toString())
            } catch (_: StackOverflowError) {
                error = "The reply is too deeply nested. Ask for a simpler widget."
            } catch (e: IllegalArgumentException) {
                error = e.message
            } catch (_: org.json.JSONException) {
                error = "Check the reply for incomplete or invalid JSON."
            }
        }, Modifier.fillMaxWidth()) { Text(if (draft == null) "Paste AI reply" else "Paste another reply") }
        if (draft != null) PlaitTextButton("Back to prompt", { draft = null; error = null }, Modifier.fillMaxWidth())
    }
}
