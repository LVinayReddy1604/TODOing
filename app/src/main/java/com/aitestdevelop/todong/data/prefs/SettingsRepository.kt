package com.aitestdevelop.todong.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aitestdevelop.todong.domain.SortMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("settings")

data class Settings(
    val onboarded: Boolean = false,
    val excludedCalendars: Set<String> = emptySet(),
    val showSkipped: Boolean = true,
    val jokesEnabled: Boolean = true,
    val memesEnabled: Boolean = false,
    val lastSync: Long = 0L,
    val googleTasksConnected: Boolean = false,
    val googleTasksPromptDismissed: Boolean = false,
    val googleTasksLastSync: Long = 0L,
    val googleTasksError: String? = null,
    val sortMode: SortMode = SortMode.SMART,
)

data class DailyContent(
    val date: String,
    val jokeSetup: String,
    val jokePunchline: String?,
    val memeTitle: String?,
    val memeUrl: String?,
)

class SettingsRepository(private val context: Context) {

    private object K {
        val onboarded = booleanPreferencesKey("onboarded")
        val excluded = stringSetPreferencesKey("excluded_calendars")
        val showSkipped = booleanPreferencesKey("show_skipped")
        val jokes = booleanPreferencesKey("jokes")
        val memes = booleanPreferencesKey("memes")
        val lastSync = longPreferencesKey("last_sync")
        val lastPull = longPreferencesKey("last_pull")
        val contentDate = stringPreferencesKey("content_date")
        val jokeSetup = stringPreferencesKey("joke_setup")
        val jokePunch = stringPreferencesKey("joke_punch")
        val memeTitle = stringPreferencesKey("meme_title")
        val memeUrl = stringPreferencesKey("meme_url")
        val gtConnected = booleanPreferencesKey("gtasks_connected")
        val gtDismissed = booleanPreferencesKey("gtasks_dismissed")
        val gtLastSync = longPreferencesKey("gtasks_last_sync")
        val gtError = stringPreferencesKey("gtasks_error")
        val sortMode = stringPreferencesKey("sort_mode")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { p ->
        Settings(
            onboarded = p[K.onboarded] ?: false,
            excludedCalendars = p[K.excluded] ?: emptySet(),
            showSkipped = p[K.showSkipped] ?: true,
            jokesEnabled = p[K.jokes] ?: true,
            memesEnabled = p[K.memes] ?: false,
            lastSync = p[K.lastSync] ?: 0L,
            googleTasksConnected = p[K.gtConnected] ?: false,
            googleTasksPromptDismissed = p[K.gtDismissed] ?: false,
            googleTasksLastSync = p[K.gtLastSync] ?: 0L,
            googleTasksError = p[K.gtError],
            sortMode = SortMode.fromName(p[K.sortMode]),
        )
    }

    val dailyContent: Flow<DailyContent?> = context.dataStore.data.map { p ->
        val setup = p[K.jokeSetup] ?: return@map null
        DailyContent(
            date = p[K.contentDate] ?: "",
            jokeSetup = setup,
            jokePunchline = p[K.jokePunch],
            memeTitle = p[K.memeTitle],
            memeUrl = p[K.memeUrl],
        )
    }

    suspend fun current(): Settings = settings.first()

    suspend fun setOnboarded() = context.dataStore.edit { it[K.onboarded] = true }
    suspend fun setShowSkipped(v: Boolean) = context.dataStore.edit { it[K.showSkipped] = v }
    suspend fun setJokes(v: Boolean) = context.dataStore.edit { it[K.jokes] = v }
    suspend fun setMemes(v: Boolean) = context.dataStore.edit { it[K.memes] = v }
    suspend fun setLastSync(v: Long) = context.dataStore.edit { it[K.lastSync] = v }

    suspend fun toggleCalendar(id: String, include: Boolean) = context.dataStore.edit {
        val cur = it[K.excluded] ?: emptySet()
        it[K.excluded] = if (include) cur - id else cur + id
    }

    suspend fun setGoogleTasksConnected(v: Boolean) = context.dataStore.edit {
        it[K.gtConnected] = v
        it.remove(K.gtError)
    }
    suspend fun setSortMode(m: SortMode) = context.dataStore.edit { it[K.sortMode] = m.name }
    suspend fun dismissGoogleTasksPrompt() = context.dataStore.edit { it[K.gtDismissed] = true }
    suspend fun setGoogleTasksSynced(at: Long, error: String?) = context.dataStore.edit {
        if (error == null) { it[K.gtLastSync] = at; it.remove(K.gtError) } else it[K.gtError] = error
    }

    suspend fun lastPull(): Long = context.dataStore.data.first()[K.lastPull] ?: 0L
    suspend fun setLastPull(v: Long) = context.dataStore.edit { it[K.lastPull] = v }

    suspend fun saveDailyContent(c: DailyContent) = context.dataStore.edit {
        it[K.contentDate] = c.date
        it[K.jokeSetup] = c.jokeSetup
        if (c.jokePunchline != null) it[K.jokePunch] = c.jokePunchline else it.remove(K.jokePunch)
        if (c.memeTitle != null) it[K.memeTitle] = c.memeTitle else it.remove(K.memeTitle)
        if (c.memeUrl != null) it[K.memeUrl] = c.memeUrl else it.remove(K.memeUrl)
    }
}
