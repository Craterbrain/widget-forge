package app.plait.forge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.plait.design.*
import app.plait.forge.engine.spec.Template
import app.plait.forge.engine.theme.Monet
import android.graphics.Color as RGB

@Composable
fun PaletteSheet(start: Int, dismiss: () -> Unit, template: Template? = null,
                 values: Map<String, String> = emptyMap(), saveVariant: ((Template) -> Unit)? = null,
                 apply: (Int) -> Unit = {}) {
    var hsv by remember { mutableStateOf(FloatArray(3).also { RGB.colorToHSV(start, it) }) }
    fun hex(rgb: Int) = "%06X".format(rgb and 0xffffff)
    var code by remember { mutableStateOf(hex(start)) }
    val root = RGB.HSVToColor(hsv)
    val tones = remember(root) { Monet.fromSeed(root) }
    PlaitScrollSheet(dismiss, "Root colour") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (dark in listOf(false, true)) {
                val roles = Monet.roles(tones, dark)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (dark) "Dark" else "Light", style = MaterialTheme.typography.labelMedium)
                    if (template != null) {
                        TemplatePreview(Monet.apply(template, tones, dark), values,
                            Modifier.widthIn(max = 138.dp * template.aspect()).fillMaxWidth(), 420)
                    } else {
                        Box(Modifier.fillMaxWidth().height(76.dp).clip(MaterialTheme.shapes.medium)
                            .background(Color(roles.getValue("bg1"))), contentAlignment = Alignment.Center) {
                            Text("10:08", color = Color(roles.getValue("ink")), style = MaterialTheme.typography.headlineMedium)
                        }
                    }
                    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)) {
                        roles.values.forEach { Box(Modifier.weight(1f).height(24.dp).background(Color(it))) }
                    }
                }
            }
        }
        OutlinedTextField(code, { raw ->
            val input = raw.trim().removePrefix("#")
            if (input.length <= 6 && input.all { it in "0123456789abcdefABCDEF" }) {
                code = input
                if (input.length == 6) hsv = FloatArray(3).also { RGB.colorToHSV(input.toInt(16) or -0x1000000, it) }
            }
        }, Modifier.fillMaxWidth(), label = { Text("Hex · RRGGBB") }, singleLine = true,
            leadingIcon = { Box(Modifier.size(30.dp).clip(MaterialTheme.shapes.small).background(Color(root))) })
        listOf("Hue", "Saturation", "Brightness").forEachIndexed { i, label ->
            val max = if (i == 0) 360f else 1f
            SliderRow(label, hsv[i], 0f..max, { value ->
                hsv = hsv.copyOf().also { it[i] = value }
                code = hex(RGB.HSVToColor(hsv))
            }) { if (i == 0) "${it.toInt()}°" else "${(it * 100).toInt()}%" }
        }
        if (saveVariant != null && template != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (dark in listOf(false, true)) {
                    PlaitFilledButton({
                        saveVariant(Monet.apply(template, tones, dark))
                        dismiss()
                    }, Modifier.weight(1f), enabled = code.length == 6) { Text(if (dark) "Use dark" else "Use light") }
                }
            }
        } else {
            PlaitFilledButton({ apply(root); dismiss() }, Modifier.fillMaxWidth(), enabled = code.length == 6) { Text("Use palette") }
        }
    }
}
