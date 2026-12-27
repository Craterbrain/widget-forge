package app.plait.forge

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import app.plait.design.PlaitTheme

class ConfigActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        fun apply(tid: String) {
            WidgetStore(this).assign(id, tid)
            Widgets.update(this, AppWidgetManager.getInstance(this), id)
            Redraw.schedule(this)
            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
            finish()
        }
        WidgetStore(this).takePending()?.let { apply(it); return }
        setContent {
            PlaitTheme {
                Gallery { apply(it) }
            }
        }
    }
}
