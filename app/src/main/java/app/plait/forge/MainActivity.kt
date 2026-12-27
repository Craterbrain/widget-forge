package app.plait.forge

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.plait.design.*
import app.plait.forge.engine.Catalog
import app.plait.forge.engine.data.Vars
import app.plait.forge.engine.render.CanvasRenderer
import app.plait.forge.engine.spec.WidgetSize

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContent {
            PlaitTheme {
                Scaffold(topBar = { TopAppBar(title = { PlaitAppTitle("Widget Forge") }) }) { pad ->
                    Box(Modifier.padding(pad)) { Gallery { pin(it) } }
                }
            }
        }
    }

    private fun pin(tid: String) {
        val t = Catalog.load(this, tid) ?: return
        val cls = when (t.size) { WidgetSize.MEDIUM -> MediumWidget::class.java; WidgetSize.LARGE -> LargeWidget::class.java; else -> SmallWidget::class.java }
        WidgetStore(this).setPending(tid)
        AppWidgetManager.getInstance(this).requestPinAppWidget(ComponentName(this, cls), null, null)
    }
}

@Composable
fun Gallery(onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    val ids = remember { Catalog.ids(ctx) }
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(ids) { id ->
            val t = remember(id) { Catalog.load(ctx, id) } ?: return@items
            val (w, h) = when (t.size) { WidgetSize.MEDIUM -> 320 to 140; WidgetSize.LARGE -> 320 to 320; else -> 150 to 150 }
            val d = ctx.resources.displayMetrics.density
            val bmp = remember(id) {
                CanvasRenderer.render(t, Vars.collect(ctx), (w * d).toInt(), (h * d).toInt(), nativeClocks = false).asImageBitmap()
            }
            PlaitCard(Modifier.fillMaxWidth(), onClick = { onPick(id) }) {
                Column(Modifier.padding(16.dp)) {
                    Text(t.name, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Image(bmp, t.name, Modifier.size(w.dp, h.dp))
                }
            }
        }
    }
}
