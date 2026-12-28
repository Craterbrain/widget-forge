package app.plait.forge.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.plait.design.*
import app.plait.forge.engine.spec.AiFeatures
import app.plait.forge.engine.spec.Template
import app.plait.forge.engine.spec.WidgetReply
import app.plait.forge.engine.spec.WidgetSize

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AiWidgetSheet(size: WidgetSize, dismiss: () -> Unit, edit: (Template) -> Unit) {
    val ctx = LocalContext.current
    val clipboard = ctx.getSystemService(ClipboardManager::class.java)
    val exampleJson = remember { ctx.assets.open("ai-example.json").bufferedReader().use { it.readText() }.trim() }
    val example = remember { WidgetReply.parse(exampleJson) }
    // what the widget should show or do: each choice adds its few lines to the prompt, so the prompt is only as long as the idea
    var picked by rememberSaveable { mutableStateOf(listOf<String>()) }
    var focus by rememberSaveable { mutableStateOf<String?>(null) }
    val chosen = AiFeatures.ALL.filter { it.id in picked }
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
            Text("Pick what your widget should show or do, describe it if you like, then copy the prompt into Gemini or another AI chat. Each choice adds a few lines, so the prompt stays short.",
                style = MaterialTheme.typography.bodyMedium)
            PlaitTextField(description, { description = it.take(1500); copied = false }, "Your idea (optional)",
                placeholder = "A mint flip clock with a battery ring and tiny stars", singleLine = false, minLines = 2, maxLines = 4)
            val suggested = remember(description, picked) { AiFeatures.suggest(description).filter { it.id !in picked } }
            if (suggested.isNotEmpty()) PlaitTonalButton({ picked = picked + suggested.map { it.id }; copied = false }, Modifier.fillMaxWidth()) {
                Text("Add what you described: " + suggested.joinToString { it.label })
            }
            AiFeatures.GROUPS.forEach { group ->
                SectionLabel(group)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiFeatures.ALL.filter { it.group == group }.forEach { f ->
                        ToggleChip(f.label, f.id in picked) {
                            picked = if (f.id in picked) picked - f.id else picked + f.id
                            focus = f.id; copied = false
                        }
                    }
                }
            }
            AiFeatures.byId(focus ?: "")?.let { Text(it.label + ": " + it.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            val request = AiFeatures.prompt(size, chosen, exampleJson, description)
            Text("Prompt: about ${AiFeatures.words(request)} words" + if (chosen.isEmpty()) " (just shapes, text and clocks)" else " (${chosen.size} ${if (chosen.size == 1) "choice" else "choices"})",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PlaitFilledButton({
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
                val parsed = WidgetReply.parse(reply.toString())
                // an icon the app does not have would draw as an empty square: say which, so the AI can be asked for another
                val missing = parsed.layers.filterIsInstance<app.plait.forge.engine.spec.Layer.Icon>().map { it.icon }
                    .filter { '{' !in it && !app.plait.forge.engine.icons.Icons.exists(ctx, it) }.distinct()
                require(missing.isEmpty()) { "These icons don't exist here: ${missing.joinToString()}. Ask the AI to pick others." }
                draft = parsed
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

/** A choice that is plainly a switch: outlined when off, filled with a check mark when on. */
@Composable
private fun ToggleChip(label: String, on: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp))
            .background(if (on) c.primaryContainer else Color.Transparent)
            .border(BorderStroke(if (on) 1.5.dp else 1.dp, if (on) c.primary else c.outline), RoundedCornerShape(12.dp))
            .clickable(role = Role.Checkbox, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (on) { Text("✓", color = c.primary, style = MaterialTheme.typography.labelLarge); Spacer(Modifier.width(6.dp)) }
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) c.onPrimaryContainer else c.onSurface)
    }
}
