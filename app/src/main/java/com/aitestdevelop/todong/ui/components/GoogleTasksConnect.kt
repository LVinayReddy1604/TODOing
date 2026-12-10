package com.aitestdevelop.todong.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.aitestdevelop.todong.appContainer
import com.aitestdevelop.todong.data.google.TasksAuth
import kotlinx.coroutines.launch

/**
 * Returns a function that starts the Google Tasks consent flow.
 * [onResult] gets null on success or an error message.
 */
@Composable
fun rememberGoogleTasksConnect(onResult: (String?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val client = context.appContainer.googleTasks
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        scope.launch {
            client.tokenFromConsent(res.resultCode, res.data).fold(
                onSuccess = { client.onConnected(); onResult(null) },
                onFailure = { onResult(it.message ?: "Google Tasks access wasn't granted") },
            )
        }
    }
    return {
        scope.launch {
            when (val a = client.authorize()) {
                is TasksAuth.Granted -> { client.onConnected(); onResult(null) }
                is TasksAuth.NeedsConsent ->
                    launcher.launch(IntentSenderRequest.Builder(a.intent.intentSender).build())
                is TasksAuth.Failed -> onResult(a.message)
            }
        }
    }
}
