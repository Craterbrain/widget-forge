package app.plait.forge

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.plait.forge.ui.ForgeRoot
import app.plait.forge.ui.ForgeApp

class MainActivity : ComponentActivity() {
    /** A .kwgt file the person opened with us. Set again by [onNewIntent] when the app is already running. */
    private var importUri by mutableStateOf<Uri?>(null)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        // Tapping a placed widget opens this with its id, to change what it shows.
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            .takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
        takeImport(intent)
        // Opening the app is a good moment to bring every placed widget up to date (wallpaper colours, light/dark, a changed design).
        Widgets.updateAll(this)
        Thread { Widgets.publishPreviews(applicationContext) }.start()
        setContent { ForgeRoot { ForgeApp(widgetId = id, configuring = false, onDone = { finish() }, importUri = importUri, onImportUsed = { importUri = null; setIntent(Intent(this, MainActivity::class.java)) }) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeImport(intent)
    }

    private fun takeImport(i: Intent) {
        if (i.action == Intent.ACTION_VIEW && i.data != null) importUri = i.data
        if (i.action == Intent.ACTION_SEND) androidx.core.content.IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)?.let { importUri = it }
    }
}
