package com.aitestdevelop.todong.widget

import android.appwidget.AppWidgetManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import com.aitestdevelop.todong.notify.EXTRA_OPEN_DATE
import com.aitestdevelop.todong.ui.theme.TODOingTheme
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Translucent dialog launched by tapping the date in the widget. */
class WidgetDatePickerActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val current = LocalDate.ofEpochDay(intent.getLongExtra(EXTRA_OPEN_DATE, LocalDate.now().toEpochDay()))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }

        setContent {
            TODOingTheme {
                val state = rememberDatePickerState(
                    initialSelectedDateMillis = current.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
                )
                DatePickerDialog(
                    onDismissRequest = { finish() },
                    confirmButton = {
                        TextButton(onClick = {
                            val millis = state.selectedDateMillis
                            if (millis == null) { finish(); return@TextButton }
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            lifecycleScope.launch {
                                val glanceId = GlanceAppWidgetManager(this@WidgetDatePickerActivity).getGlanceIdBy(appWidgetId)
                                WidgetDate.set(this@WidgetDatePickerActivity, glanceId, picked)
                                finish()
                            }
                        }) { Text("Go ✨") }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            lifecycleScope.launch {
                                val glanceId = GlanceAppWidgetManager(this@WidgetDatePickerActivity).getGlanceIdBy(appWidgetId)
                                WidgetDate.set(this@WidgetDatePickerActivity, glanceId, LocalDate.now())
                                finish()
                            }
                        }) { Text("Today") }
                    },
                ) { DatePicker(state = state) }
            }
        }
    }
}
