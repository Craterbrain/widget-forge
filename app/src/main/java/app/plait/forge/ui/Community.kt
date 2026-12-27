package app.plait.forge.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.plait.design.*
import app.plait.forge.engine.Library
import app.plait.forge.engine.catalog.Catalog
import app.plait.forge.engine.pack.Pack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun prefs(ctx: Context) = ctx.getSharedPreferences("catalog", 0)

/**
 * Designs from a catalog anyone can host (see [Catalog]): type its address once, browse, and add what you like to Mine. Nothing is sent but the requests for the
 * index and the packs themselves; each pack is checked against the checksum the catalog gave before it is opened.
 */
@Composable
fun CommunityScreen(lib: Library, onAdded: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(prefs(ctx).getString("url", "").orEmpty()) }
    var draft by remember { mutableStateOf(url) }
    var reload by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    val index by produceState<Catalog.Index?>(null, url, reload) {
        message = null; value = null
        if (url.isNotBlank()) withContext(Dispatchers.IO) { runCatching { Catalog.fetchIndex(url) } }
            .onSuccess { value = it }.onFailure { message = (it as? Catalog.Failure)?.message ?: "Couldn't load that catalog." }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PlaitTextField(draft, { draft = it }, "Catalog address", placeholder = "https://example.org/forge/index.json",
            help = "A catalog is a folder someone hosts. Ask a friend for their link.", singleLine = true)
        PlaitFilledButton({ prefs(ctx).edit().putString("url", draft.trim()).apply(); url = draft.trim(); reload++ }, Modifier.fillMaxWidth(), enabled = draft.isNotBlank()) { Text(if (url.isBlank()) "Open catalog" else "Reload") }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        index?.let { ix ->
            SectionLabel(ix.name + " (" + ix.designs.size + ")")
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(ix.designs, key = { it.id }) { e ->
                    PlaitCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(e.name, style = MaterialTheme.typography.titleSmall)
                                Text(listOf(e.author, e.category, e.size).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            PlaitTonalButton({
                                busy = e.id
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) { runCatching { Catalog.fetchPack(url, e) } }
                                    busy = null
                                    r.onSuccess { lib.saveImported(it); onAdded(); Toast.makeText(ctx, "“${e.name}” is in Mine", Toast.LENGTH_SHORT).show() }
                                        .onFailure { Toast.makeText(ctx, (it as? Catalog.Failure)?.message ?: (it as? Pack.Failure)?.message ?: "Couldn't add that design", Toast.LENGTH_LONG).show() }
                                }
                            }, enabled = busy == null) { Text(if (busy == e.id) "…" else "Add") }
                        }
                    }
                }
            }
        }
        if (url.isBlank()) PlaitEmptyState(PlaitIcon.Share, "No catalog yet", text = "Designs people share can live in a folder on the web. Paste its address above and they show up here.")
    }
}
