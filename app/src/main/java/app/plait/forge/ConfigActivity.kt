package app.plait.forge

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.plait.forge.ui.ForgeRoot
import app.plait.forge.ui.ForgeApp

/** The launcher opens this when a Widget Forge widget is dropped on the home screen: pick a design for it. */
class ConfigActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        // A pin that already chose a design needs no screen at all.
        WidgetStore(this).takePending()?.let { WidgetStore(this).put(id, it); finishWith(id); return }
        setContent { ForgeRoot { ForgeApp(widgetId = id, configuring = true, onDone = { finishWith(id) }) } }
    }

    private fun finishWith(id: Int) {
        Widgets.update(this, AppWidgetManager.getInstance(this), id)
        Redraw.schedule(this)
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        finish()
    }
}
