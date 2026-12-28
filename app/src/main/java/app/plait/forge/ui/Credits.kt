package app.plait.forge.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import app.plait.design.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** One line of credit: what, whose, under which licence, and where it came from. */
private class Credit(val title: String, val by: String, val license: String, val source: String)

private class Section(val title: String, val note: String?, val credits: List<Credit>)

private fun readJson(ctx: android.content.Context, path: String): JSONObject? =
    runCatching { JSONObject(ctx.assets.open(path).bufferedReader().use { it.readText() }) }.getOrNull()

/** Built from the licence files that ship with the assets, so a new icon set or font appears here without anyone remembering to add it. */
private fun sections(ctx: android.content.Context): List<Section> {
    val out = mutableListOf<Section>()
    readJson(ctx, "icons/LICENSES.json")?.let { j ->
        val byLicense = j.keys().asSequence().map { j.getJSONObject(it) }.groupBy { it.getString("license") + "|" + it.getString("source") }
        out += Section("Icons", "Line, rounded, bubbly and solid icons for your widgets.", byLicense.values.map { sets ->
            val first = sets.first()
            val src = first.getString("source")
            Credit(when { "iconoir" in src -> "Iconoir"; "phosphor" in src -> "Phosphor Icons"; "material" in src -> "Material Symbols"; "lucide" in src -> "Lucide"; "tabler" in src -> "Tabler Icons"; "twbs/icons" in src -> "Bootstrap Icons"; "heroicons" in src -> "Heroicons"; "fluentui-system-icons" in src -> "Fluent UI System Icons"; else -> src.substringAfterLast('/') }, sets.joinToString(" and ") { it.getString("label") }.let { "$it styles, " + sets.sumOf { s -> s.getInt("icons") } + " icons" },
                first.getString("license"), first.getString("source"))
        })
    }
    readJson(ctx, "fonts/LICENSES.json")?.let { j ->
        val fams = j.keys().asSequence().map { j.getJSONObject(it) }.groupBy { it.getString("family") }
        out += Section("Fonts", "Free fonts under the SIL Open Font License, from Fontsource.", fams.map { (fam, faces) ->
            Credit(fam, faces.joinToString(", ") { f -> (if (f.getString("style") == "italic") "italic " else "") + f.getInt("weight") }, faces.first().getString("license"), faces.first().getString("source"))
        }.sortedBy { it.title })
    }
    readJson(ctx, "wallpapers/CREDITS.json")?.let { j ->
        val items = j.keys().asSequence().map { j.getJSONObject(it) }.toList()
        items.groupBy { it.optString("collection") }.toSortedMap().forEach { (collection, list) ->
            val photos = collection.startsWith("Photographs")
            out += Section(if (photos) "Photographs" else "Art", if (photos) "Backgrounds from Linux Mint's wallpaper contests, shared by their photographers. CC0 needs no credit; CC BY asks for it, so you see it here." else "Public-domain paintings and prints, free to use (CC0), from The Metropolitan Museum of Art's Open Access collection.",
                list.map { Credit(it.getString("title").take(60), listOf(it.optString("artist").ifBlank { "Unknown artist" }, it.optString("date")).filter { x -> x.isNotBlank() }.joinToString(", "), it.optString("license"), it.optString("url")) })
        }
    }
    out += Section("How it is made", "Open building blocks with no tracking and no ads.", listOf(
        Credit("Jetpack Compose and Material 3", "Google", "Apache-2.0", "https://developer.android.com/jetpack/compose"),
        Credit("OKLab colour maths", "Björn Ottosson", "Public domain / MIT", "https://bottosson.github.io/posts/oklab/"),
        Credit("Fluent Emoji (3D style)", "Microsoft", "MIT", "https://github.com/microsoft/fluentui-emoji"),
        Credit("Subject cut-out", "IS-Net (Qin et al.) run with ONNX Runtime on your phone, edges refined with a guided filter", "Apache-2.0 and MIT", "https://www.apache.org/licenses/LICENSE-2.0"),
        Credit("Photos you search for", "Unsplash and its photographers; each photo shows its photographer's name", "Unsplash License", "https://unsplash.com/license"),
        Credit("KWGT file format notes", "The unofficial KWGT docs", "MIT", "https://github.com/GAMEA9G/unofficial-kwgt-docs"),
    ))
    return out
}

@Composable
fun CreditsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
    val data = remember { sections(ctx) }
    Scaffold(topBar = { PlaitAppBar("About and credits", onBack = onBack) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                PlaitTextCard("Widget Forge") {
                    Text("Version $version. Made for you to design widgets, colours and icons that feel like yours. Everything stays on your phone: no account, no ads, no tracking.",
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
            item { UpdateCard(version) }
            data.forEach { sec ->
                item { SectionLabel(sec.title) }
                if (sec.note != null) item { Text(sec.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(sec.credits) { c ->
                    PlaitCard(Modifier.fillMaxWidth(), onClick = if (c.source.startsWith("https://")) ({ uri.openUri(c.source) }) else null) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(c.title, style = MaterialTheme.typography.titleSmall)
                            Text(c.by, style = MaterialTheme.typography.bodyMedium)
                            Text(c.license, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            item { SectionLabel("Licence notices") }
            item { LicenseText("MIT licence (Iconoir, Phosphor)", MIT) }
            item { LicenseText("Apache licence 2.0 (Material Symbols, Compose)", "Licensed under the Apache License, Version 2.0. You may obtain a copy of the License at https://www.apache.org/licenses/LICENSE-2.0 . Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on an \"AS IS\" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND.") }
            item { LicenseText("SIL Open Font License 1.1 (fonts)", "The fonts may be used, studied, copied, merged, embedded, modified, redistributed and sold, as long as the fonts are not sold by themselves and their copyright and licence notices stay with them. Full text: https://openfontlicense.org") }
        }
    }
}

@Composable
private fun LicenseText(title: String, text: String) {
    var open by remember { mutableStateOf(false) }
    PlaitCard(Modifier.fillMaxWidth(), onClick = { open = !open }) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (open) Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else Text("Tap to read", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

private const val MIT = "Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the \"Software\"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions: The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software. THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY.\\n\\nCopyright (c) 2021 Luca Burgio (Iconoir). Copyright (c) 2023 Phosphor Icons."

/** "Check for updates" (one request to GitHub, only when tapped) and a button to the latest release page. */
@Composable
private fun UpdateCard(version: String) {
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<String>("idle") } // idle, checking, current, newer, failed
    var found by remember { mutableStateOf<app.plait.forge.engine.data.Updates.Release?>(null) }
    PlaitTextCard("Updates") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(when (state) {
                "checking" -> "Looking on GitHub…"
                "current" -> "You have the latest version ($version)."
                "newer" -> "Version ${found?.version} is available. You have $version."
                "failed" -> "Couldn't reach GitHub. Check your connection and try again."
                else -> "New versions are published on GitHub. A check sends one request to GitHub and nothing about you or your phone."
            }, style = MaterialTheme.typography.bodyMedium)
            if (state == "newer") found?.notes?.takeIf { it.isNotBlank() }?.let { Text(it.take(400), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            val ctx = LocalContext.current
            var auto by remember { mutableStateOf(UpdateCheck.auto(ctx)) }
            PlaitSwitchRow("Check automatically when the app opens", auto) { auto = it; UpdateCheck.setAuto(ctx, it) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                PlaitTonalButton({
                    state = "checking"
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { app.plait.forge.engine.data.Updates.latest() }
                        found = r
                        state = if (r == null) "failed" else if (app.plait.forge.engine.data.Updates.isNewer(r.version, version)) "newer" else "current"
                    }
                }, Modifier.weight(1f), enabled = state != "checking") { Text("Check for updates") }
                PlaitFilledButton({ uri.openUri(if (state == "newer") found?.page ?: app.plait.forge.engine.data.Updates.RELEASES_PAGE else app.plait.forge.engine.data.Updates.RELEASES_PAGE) }, Modifier.weight(1f)) {
                    Text(if (state == "newer") "Get ${found?.version}" else "Latest release")
                }
            }
        }
    }
}
