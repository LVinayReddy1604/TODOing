package com.aitestdevelop.todong.widget

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.aitestdevelop.todong.appContainer
import com.aitestdevelop.todong.domain.TaskDraft
import com.aitestdevelop.todong.notify.EXTRA_OPEN_DATE
import com.aitestdevelop.todong.ui.edit.EditTaskSheet
import com.aitestdevelop.todong.ui.theme.TODOingTheme
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Transparent activity launched by the widget's ＋ button: shows the add-task sheet
 * over the home screen and closes again, without opening the full app.
 */
class QuickAddActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val date = LocalDate.ofEpochDay(intent.getLongExtra(EXTRA_OPEN_DATE, LocalDate.now().toEpochDay()))
        val repo = appContainer.repo

        setContent {
            TODOingTheme {
                EditTaskSheet(
                    initial = TaskDraft(startDate = date, endDate = date),
                    onDismiss = { finish() },
                    onSave = { draft ->
                        lifecycleScope.launch {
                            repo.save(draft)
                            Toast.makeText(this@QuickAddActivity, "added ✨ ${draft.title}", Toast.LENGTH_SHORT).show()
                            finish()
                        }
                    },
                    onDelete = null,
                )
            }
        }
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, android.R.anim.fade_out)
    }
}
