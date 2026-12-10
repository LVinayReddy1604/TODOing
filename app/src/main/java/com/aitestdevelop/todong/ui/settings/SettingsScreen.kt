package com.aitestdevelop.todong.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.aitestdevelop.todong.AppContainer
import com.aitestdevelop.todong.auth.Account
import com.aitestdevelop.todong.data.calendar.CalendarInfo
import com.aitestdevelop.todong.data.prefs.Settings
import com.aitestdevelop.todong.sync.SyncWorker
import com.aitestdevelop.todong.data.google.GoogleTasksWorker
import com.aitestdevelop.todong.ui.components.rememberGoogleTasksConnect
import com.aitestdevelop.todong.ui.components.EmojiRow
import com.aitestdevelop.todong.ui.components.GradientButton
import com.aitestdevelop.todong.ui.components.SectionTitle
import com.aitestdevelop.todong.ui.components.VibeCard
import com.aitestdevelop.todong.ui.theme.HotPink
import com.aitestdevelop.todong.ui.theme.Ink
import com.aitestdevelop.todong.ui.theme.TextLo
import com.aitestdevelop.todong.widget.TodayWidgetReceiver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

class SettingsViewModel(val c: AppContainer) : ViewModel() {
    val settings: StateFlow<Settings> = c.settings.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Settings(onboarded = true))
    val account: StateFlow<Account?> = c.auth.account
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), c.auth.currentAccount)

    private val _calendars = MutableStateFlow<List<CalendarInfo>>(emptyList())
    val calendars: StateFlow<List<CalendarInfo>> = _calendars.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun loadCalendars() = viewModelScope.launch { _calendars.value = c.calendar.calendars() }

    fun setCalendar(id: Long, include: Boolean) = viewModelScope.launch {
        c.settings.toggleCalendar(id.toString(), include)
        c.refreshSurfaces()
    }

    fun setShowSkipped(v: Boolean) = viewModelScope.launch { c.settings.setShowSkipped(v); c.refreshSurfaces() }
    fun setJokes(v: Boolean) = viewModelScope.launch { c.settings.setJokes(v) }
    fun setMemes(v: Boolean) = viewModelScope.launch {
        c.settings.setMemes(v)
        runCatching { c.jokes.refresh(force = true) }
    }

    fun signIn(activity: Context) = viewModelScope.launch {
        c.auth.signIn(activity)
            .onSuccess {
                _message.value = "signed in as ${it.email} ✨ syncing…"
                SyncWorker.enqueue(activity.applicationContext, full = true)
            }
            .onFailure { _message.value = it.message ?: "sign-in failed" }
    }

    fun syncGoogleTasks(context: Context) {
        GoogleTasksWorker.enqueue(context.applicationContext)
        _message.value = "syncing Google Tasks… ☑️"
    }
    fun disconnectGoogleTasks() = viewModelScope.launch { c.googleTasks.disconnect(); c.refreshSurfaces() }
    fun showMessage(m: String?) { _message.value = m }

    fun signOut() = viewModelScope.launch { c.auth.signOut(); _message.value = "signed out" }
    fun syncNow(context: Context) { SyncWorker.enqueue(context.applicationContext, full = true); _message.value = "syncing… ☁️" }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: SettingsViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    val calendars by vm.calendars.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()

    var calGranted by remember { mutableStateOf(vm.c.calendar.hasPermission()) }
    var notifGranted by remember { mutableStateOf(hasNotif(context)) }
    var exactOk by remember { mutableStateOf(vm.c.reminders.canScheduleExact()) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        calGranted = vm.c.calendar.hasPermission()
        notifGranted = hasNotif(context)
        exactOk = vm.c.reminders.canScheduleExact()
        vm.loadCalendars()
    }
    LaunchedEffect(Unit) { vm.loadCalendars() }

    val calPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        calGranted = it; vm.loadCalendars(); vm.c.refreshSurfaces()
    }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifGranted = it }
    val connectTasks = rememberGoogleTasksConnect { err -> vm.showMessage(err ?: "Google Tasks connected ☑️ syncing…") }

    Scaffold(
        containerColor = Ink,
        topBar = {
            TopAppBar(
                title = { Text("settings ⚙️") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Ink),
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            // ---- Account / cloud sync
            item {
                VibeCard(glow = true) {
                    Text("cloud sync ☁️", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    when {
                        !vm.c.auth.isConfigured -> Text(
                            "Cloud sync isn't set up in this build yet. Your data is saved on this phone. " +
                                "(Dev: add app/google-services.json from Firebase to enable Google sign-in.)",
                            style = MaterialTheme.typography.bodySmall, color = TextLo,
                        )
                        account == null -> {
                            Text(
                                "sign in with Google to keep your tasks when you switch phones",
                                style = MaterialTheme.typography.bodySmall, color = TextLo,
                            )
                            Spacer(Modifier.height(10.dp))
                            GradientButton("continue with Google") { vm.signIn(context) }
                        }
                        else -> {
                            Text(account?.email ?: account?.name ?: "signed in", style = MaterialTheme.typography.bodyLarge)
                            val last = settings.lastSync
                            Text(
                                if (last == 0L) "not synced yet" else "last sync: " +
                                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(last)),
                                style = MaterialTheme.typography.bodySmall, color = TextLo,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { vm.syncNow(context) }) { Text("sync now") }
                                TextButton(onClick = { vm.signOut() }) { Text("sign out", color = HotPink) }
                            }
                        }
                    }
                    message?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                    }
                }
            }

            // ---- Widget
            item {
                VibeCard {
                    Text("home screen widget 📱", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "tall, scrollable, with ‹ › arrows, date picker, ✅ ⏭ ⏩ and 🔗 buttons",
                        style = MaterialTheme.typography.bodySmall, color = TextLo,
                    )
                    Spacer(Modifier.height(10.dp))
                    GradientButton("add widget to home screen") {
                        scope.launch {
                            runCatching {
                                GlanceAppWidgetManager(context)
                                    .requestPinGlanceAppWidget(TodayWidgetReceiver::class.java)
                            }
                        }
                    }
                }
            }

            // ---- Google Tasks
            item { SectionTitle("google tasks") }
            item {
                VibeCard {
                    Text(
                        "to-dos created in Google Calendar / Google Tasks, including completed ones. " +
                            "Ticking them here marks them done in Google too.",
                        style = MaterialTheme.typography.bodySmall, color = TextLo,
                    )
                    Spacer(Modifier.height(8.dp))
                    if (settings.googleTasksConnected) {
                        val last = settings.googleTasksLastSync
                        Text(
                            settings.googleTasksError ?: if (last == 0L) "connected, first sync pending" else
                                "last sync: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(last)),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (settings.googleTasksError != null) HotPink else TextLo,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { vm.syncGoogleTasks(context) }) { Text("sync now") }
                            if (settings.googleTasksError != null) {
                                TextButton(onClick = connectTasks) { Text("reconnect") }
                            }
                            TextButton(onClick = { vm.disconnectGoogleTasks() }) { Text("disconnect", color = HotPink) }
                        }
                    } else {
                        GradientButton("connect Google Tasks") { connectTasks() }
                    }
                }
            }

            // ---- Calendars
            item { SectionTitle("google calendars") }
            if (!calGranted) {
                item {
                    VibeCard {
                        Text("calendar access is off", style = MaterialTheme.typography.bodyLarge)
                        TextButton(onClick = { calPerm.launch(Manifest.permission.READ_CALENDAR) }) { Text("connect calendar") }
                    }
                }
            } else {
                item {
                    VibeCard {
                        if (calendars.isEmpty()) {
                            Text("no calendars found on this phone", color = TextLo)
                        }
                        calendars.forEach { cal ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(Color(cal.color)))
                                Spacer(Modifier.padding(start = 10.dp))
                                EmojiRowText(cal.name, cal.account, Modifier.weight(1f))
                                Checkbox(
                                    checked = cal.id.toString() !in settings.excludedCalendars,
                                    onCheckedChange = { vm.setCalendar(cal.id, it) },
                                )
                            }
                        }
                    }
                }
            }

            // ---- Display & fun
            item { SectionTitle("vibes") }
            item {
                VibeCard {
                    EmojiRow("⏭", "show skipped items", "crossed out instead of hidden") {
                        Switch(settings.showSkipped, vm::setShowSkipped)
                    }
                    EmojiRow("😂", "daily jokes", "a fresh joke every day") {
                        Switch(settings.jokesEnabled, vm::setJokes)
                    }
                    EmojiRow("🖼️", "wholesome memes", "from r/wholesomememes (internet content)") {
                        Switch(settings.memesEnabled, vm::setMemes)
                    }
                }
            }

            // ---- Reminders
            item { SectionTitle("reminders") }
            item {
                VibeCard {
                    EmojiRow("🔔", "notifications", if (notifGranted) "allowed" else "off: reminders won't show") {
                        if (!notifGranted) TextButton(onClick = { notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("allow") }
                    }
                    EmojiRow("⏰", "exact timing", if (exactOk) "reminders fire on the minute" else "may be a few minutes late") {
                        if (!exactOk) TextButton(onClick = {
                            context.startActivity(
                                Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                            )
                        }) { Text("allow") }
                    }
                }
            }

            item {
                Text(
                    "TODOing v${com.aitestdevelop.todong.BuildConfig.VERSION_NAME} · made with 💜",
                    style = MaterialTheme.typography.labelSmall, color = TextLo,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun EmojiRowText(title: String, subtitle: String, modifier: Modifier) {
    androidx.compose.foundation.layout.Column(modifier.padding(vertical = 6.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextLo)
    }
}

private fun hasNotif(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
