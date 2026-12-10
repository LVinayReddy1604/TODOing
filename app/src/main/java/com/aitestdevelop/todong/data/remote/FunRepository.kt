package com.aitestdevelop.todong.data.remote

import com.aitestdevelop.todong.data.prefs.DailyContent
import com.aitestdevelop.todong.data.prefs.SettingsRepository
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Url
import java.time.LocalDate
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class JokeDto(
    val type: String? = null,
    val joke: String? = null,
    val setup: String? = null,
    val delivery: String? = null,
    val error: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class MemeDto(
    val title: String? = null,
    val url: String? = null,
    val nsfw: Boolean? = null,
    val spoiler: Boolean? = null,
)

interface FunApi {
    @GET suspend fun joke(@Url url: String): JokeDto
    @GET suspend fun meme(@Url url: String): MemeDto
}

/** Fetches the daily joke (and optional wholesome meme) once per day and caches it. */
class FunRepository(private val settings: SettingsRepository) {

    private val api: FunApi = Retrofit.Builder()
        .baseUrl("https://v2.jokeapi.dev/")
        .client(
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build(),
        )
        .addConverterFactory(MoshiConverterFactory.create(Moshi.Builder().build()))
        .build()
        .create(FunApi::class.java)

    suspend fun refresh(force: Boolean = false) {
        val today = LocalDate.now().toString()
        val cached = settings.dailyContent.first()
        if (!force && cached?.date == today) return
        val prefs = settings.current()

        val (setup, punch) = runCatching {
            val j = api.joke(JOKE_URL)
            when {
                j.error == true -> null
                j.type == "twopart" && j.setup != null -> j.setup to j.delivery
                j.joke != null -> j.joke to null
                else -> null
            }
        }.getOrNull() ?: OfflineJokes.random()

        val meme = if (prefs.memesEnabled) runCatching {
            api.meme(MEME_URL).takeIf { it.nsfw != true && it.spoiler != true && it.url != null }
        }.getOrNull() else null

        settings.saveDailyContent(
            DailyContent(today, setup, punch, meme?.title, meme?.url),
        )
    }

    private companion object {
        const val JOKE_URL =
            "https://v2.jokeapi.dev/joke/Programming,Misc,Pun?safe-mode&blacklistFlags=nsfw,religious,political,racist,sexist,explicit"
        const val MEME_URL = "https://meme-api.com/gimme/wholesomememes"
    }
}

object OfflineJokes {
    private val jokes = listOf(
        "Why don't skeletons fight each other?" to "They don't have the guts. 💀",
        "I told my to-do list a joke." to "It didn't laugh. It just got longer. 📝",
        "Why did the calendar get promoted?" to "Its days were always well planned. 📅",
        "What do you call a lazy kangaroo?" to "A pouch potato. 🦘",
        "Why did the scarecrow win an award?" to "He was outstanding in his field. 🌾",
        "My productivity has two modes:" to "'not now' and 'why didn't I do this earlier' 😩",
        "Why do programmers prefer dark mode?" to "Because light attracts bugs. 🐛",
        "What's a tree's favourite drink?" to "Root beer. 🌳",
        "I'm on a seafood diet." to "I see food and I eat it. 🍕",
        "Why don't eggs tell jokes?" to "They'd crack each other up. 🥚",
        "Parallel lines have so much in common." to "It's a shame they'll never meet. 📐",
        "Why was the math book sad?" to "Too many problems. Same tbh. 📚",
        "What did the ocean say to the beach?" to "Nothing, it just waved. 🌊",
        "Plan: wake up early." to "Reality: snooze button speedrun any% ⏰",
        "Why did the bicycle fall over?" to "It was two-tired. 🚲",
        "What do you call fake spaghetti?" to "An impasta. 🍝",
        "How does a penguin build its house?" to "Igloos it together. 🐧",
        "Why can't you trust atoms?" to "They make up everything. ⚛️",
        "I would tell you a UDP joke…" to "but you might not get it. 📡",
        "What did one wall say to the other?" to "Meet you at the corner. 🧱",
    )

    fun random(): Pair<String, String?> {
        val idx = (LocalDate.now().toEpochDay() % jokes.size).toInt()
        return jokes[idx]
    }
}
